package com.czechpath.curriculum;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.text.Normalizer;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.czechpath.gamification.GamificationService;
import com.czechpath.language.LanguageService;
import com.czechpath.language.LearningLanguage;
import com.czechpath.language.TextRules;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import java.sql.PreparedStatement;
import java.sql.Statement;

@Service
public class CurriculumService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final GamificationService gamificationService;

    private final LanguageService languages;

    /** Set while the site is free: every signed-in learner can open every lesson. */
    @org.springframework.beans.factory.annotation.Value("${czechpath.all-lessons-free:false}")
    private boolean allLessonsFree;

    public CurriculumService(JdbcTemplate jdbc, ObjectMapper objectMapper,
                             GamificationService gamificationService, LanguageService languages) {
        this.languages = languages;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.gamificationService = gamificationService;
    }

    private static final String COURSE_SELECT = """
            SELECT c.id,c.slug,c.cefr_code,c.sort_order,t.title,t.description,g.code language_code
            FROM courses c
            JOIN languages g ON g.id=c.language_id
            JOIN course_translations t ON t.course_id=c.id AND t.language_code=?
            WHERE c.published=TRUE
            """;

    private static CourseSummary courseRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new CourseSummary(rs.getLong("id"), rs.getString("slug"), rs.getString("cefr_code"),
                rs.getInt("sort_order"), fixUtf8(rs.getString("title")),
                fixUtf8(rs.getString("description")), rs.getString("language_code"));
    }

    /** Courses of one learning language, explained in {@code language}. */
    public List<CourseSummary> courses(String language, String target, Authentication authentication) {
        LearningLanguage learning = languages.resolve(authentication, target);
        return jdbc.query(COURSE_SELECT + " AND c.language_id=? ORDER BY c.sort_order",
                (rs, row) -> courseRow(rs), language, learning.id());
    }

    public CourseDetail course(String slug, String language, Authentication authentication) {
        CourseSummary course = jdbc.query(COURSE_SELECT + " AND c.slug=? AND (g.published=TRUE OR ?)",
                (rs, row) -> courseRow(rs), language, slug, LanguageService.isAdmin(authentication))
                .stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "This learning path was not found."));

        List<UnitSummary> units = jdbc.query("""
                SELECT u.id,u.slug,u.sort_order,t.title,t.description
                FROM units u JOIN unit_translations t
                  ON t.unit_id=u.id AND t.language_code=?
                WHERE u.course_id=? AND u.published=TRUE
                ORDER BY u.sort_order
                """, (rs, row) -> new UnitSummary(
                rs.getLong("id"), rs.getString("slug"), rs.getInt("sort_order"),
                fixUtf8(rs.getString("title")), fixUtf8(rs.getString("description")), List.of()),
                language, course.id());
        List<UnitSummary> result = new ArrayList<>();
        for (UnitSummary unit : units) {
            List<LessonSummary> lessons = jdbc.query("""
                    SELECT l.id,l.slug,l.sort_order,l.is_preview,l.estimated_minutes,
                           lt.title,lt.objective
                    FROM lessons l JOIN lesson_translations lt
                      ON lt.lesson_id=l.id AND lt.language_code=?
                    WHERE l.unit_id=? AND l.published=TRUE
                    ORDER BY l.sort_order
                    """, (rs, row) -> new LessonSummary(
                    rs.getLong("id"), rs.getString("slug"), rs.getInt("sort_order"),
                    fixUtf8(rs.getString("title")), fixUtf8(rs.getString("objective")),
                    rs.getBoolean("is_preview"), rs.getInt("estimated_minutes"), "NOT_STARTED"),
                    language, unit.id());
            result.add(new UnitSummary(unit.id(), unit.slug(), unit.sortOrder(),
                    unit.title(), unit.description(), lessons));
        }
        return new CourseDetail(course.id(), course.slug(), course.cefrCode(), course.sortOrder(),
                course.title(), course.description(), course.languageCode(), result);
    }

    public LessonDetail lesson(String slug, String language, Authentication authentication) {
        List<LessonDetail> list = jdbc.query("""
                SELECT l.id,l.slug,l.is_preview,l.estimated_minutes,
                       lt.title,lt.objective,lt.summary
                FROM lessons l JOIN lesson_translations lt
                  ON lt.lesson_id=l.id AND lt.language_code=?
                JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                JOIN languages g ON g.id=c.language_id
                WHERE l.slug=? AND ((l.published=TRUE AND c.published=TRUE AND g.published=TRUE) OR ?)
                """, (rs, row) -> new LessonDetail(
                rs.getLong("id"), rs.getString("slug"), fixUtf8(rs.getString("title")),
                fixUtf8(rs.getString("objective")), fixUtf8(rs.getString("summary")),
                rs.getBoolean("is_preview"), false, rs.getInt("estimated_minutes"),
                List.of(), List.of(), List.of(), null), language, slug, isAdmin(authentication));
        if (list.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This lesson was not found.");
        }
        LessonDetail base = list.get(0);
        boolean hasAccess = base.preview() || hasPremiumAccess(authentication);
        if (!hasAccess) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This lesson requires lifetime access.");
        }
        List<SectionDto> sections = jdbc.query("""
                SELECT s.id,s.section_type,s.sort_order,st.title,st.body
                FROM lesson_sections s JOIN lesson_section_translations st
                  ON st.section_id=s.id AND st.language_code=?
                WHERE s.lesson_id=? ORDER BY s.sort_order
                """, (rs, row) -> new SectionDto(rs.getLong("id"), rs.getString("section_type"),
                rs.getInt("sort_order"), fixUtf8(rs.getString("title")),
                fixUtf8(rs.getString("body"))),
                language, base.id());
        List<VocabularyDto> vocabulary = jdbc.query("""
                SELECT v.id,v.czech_text,v.pronunciation,v.czech_example,
                       vt.primary_text,vt.secondary_text,
                       EXISTS(SELECT 1 FROM vocabulary_audio va WHERE va.vocabulary_id=v.id) has_audio
                FROM vocabulary v JOIN vocabulary_translations vt
                  ON vt.vocabulary_id=v.id AND vt.language_code=?
                WHERE v.lesson_id=? ORDER BY v.sort_order
                """, (rs, row) -> new VocabularyDto(rs.getLong("id"), fixUtf8(rs.getString("czech_text")),
                rs.getString("pronunciation"), fixUtf8(rs.getString("czech_example")),
                fixUtf8(rs.getString("primary_text")), fixUtf8(rs.getString("secondary_text")),
                rs.getBoolean("has_audio") ? "/api/curriculum/audio/" + rs.getLong("id") : null),
                language, base.id());
        List<ExerciseDto> exercises = jdbc.query("""
                SELECT e.id,e.exercise_type,e.sort_order,e.prompt_czech,e.options_json,e.config_json,
                       et.prompt_text,et.options_json localized_options
                FROM lesson_exercises e JOIN lesson_exercise_translations et
                  ON et.exercise_id=e.id AND et.language_code=?
                WHERE e.lesson_id=? ORDER BY e.sort_order
                """, (rs, row) -> {
            String type = rs.getString("exercise_type");
            String localized = fixUtf8(rs.getString("localized_options"));
            String config = fixUtf8(rs.getString("config_json"));
            List<String> options = List.of();
            List<String> matchOptions = List.of();
            if ("WORD_MATCHING".equals(type)) {
                Map<String, String> pairs = matchingPairs(localized, config,
                        fixUtf8(rs.getString("options_json")));
                options = List.copyOf(pairs.keySet());
                matchOptions = pairs.values().stream().sorted().toList();
            } else {
                options = parseOptions(localized != null ? localized
                        : fixUtf8(rs.getString("options_json")));
                if ("SENTENCE_ORDERING".equals(type) || "SENTENCE_CONSTRUCTION".equals(type)) {
                    options = scrambled(options);
                }
            }
            return new ExerciseDto(rs.getLong("id"), type, rs.getInt("sort_order"),
                    fixUtf8(rs.getString("prompt_czech")), fixUtf8(rs.getString("prompt_text")),
                    options, matchOptions, passage(config));
        }, language, base.id());
        return new LessonDetail(base.id(), base.slug(), base.title(), base.objective(),
                base.summary(), base.preview(), !hasAccess, base.estimatedMinutes(),
                sections, vocabulary, exercises, TargetLanguageDto.of(languages.ofLesson(base.id())));
    }

    @Transactional
    public ProgressResponse complete(String slug, Authentication authentication,
                                      List<CurriculumController.ExerciseAnswer> answers) {
        requireAuthenticated(authentication);
        Long userId = userId(authentication.getName());
        Long lessonId = jdbc.query("""
                SELECT l.id FROM lessons l JOIN units u ON u.id=l.unit_id
                JOIN courses c ON c.id=u.course_id JOIN languages g ON g.id=c.language_id
                WHERE l.slug=? AND l.published=TRUE AND c.published=TRUE AND g.published=TRUE
                """, rs -> rs.next() ? rs.getLong(1) : null, slug);
        if (lessonId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This lesson was not found.");
        }
        Boolean preview = jdbc.queryForObject(
                "SELECT is_preview FROM lessons WHERE id=?", Boolean.class, lessonId);
        if (!preview && !hasPremiumAccess(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This lesson requires lifetime access.");
        }
        List<Long> exerciseIds = jdbc.queryForList(
                "SELECT id FROM lesson_exercises WHERE lesson_id=? ORDER BY sort_order",
                Long.class, lessonId);
        if (exerciseIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "This lesson has no exercises yet, so it cannot be completed.");
        }
        for (Long exerciseId : exerciseIds) {
            Integer correctCount = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM exercise_attempts
                    WHERE user_id=? AND exercise_id=? AND is_correct=TRUE
                    """, Integer.class, userId, exerciseId);
            if (correctCount == null || correctCount == 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Complete every exercise with a correct answer before finishing the lesson.");
            }
        }
        LocalDateTime now = LocalDateTime.now();
        Integer existingXp = jdbc.query("""
                SELECT xp_earned FROM lesson_progress WHERE user_id=? AND lesson_id=?
                """, rs -> rs.next() ? rs.getInt("xp_earned") : null, userId, lessonId);
        boolean alreadyCompleted = existingXp != null && existingXp > 0;
        if (alreadyCompleted) {
            return jdbc.query("""
                    SELECT l.slug,p.status,p.attempts,p.xp_earned
                    FROM lesson_progress p JOIN lessons l ON l.id=p.lesson_id
                    WHERE p.user_id=? AND p.lesson_id=?
                    """, rs -> rs.next() ? new ProgressResponse(lessonId, rs.getString("slug"),
                            rs.getString("status"), rs.getInt("attempts"),
                            rs.getInt("xp_earned"), true) : null, userId, lessonId);
        }
        jdbc.update("""
                INSERT INTO lesson_progress
                  (user_id,lesson_id,status,completed_at,last_activity_at,attempts,xp_earned)
                VALUES (?,?, 'COMPLETED',?,?,1,50)
                ON DUPLICATE KEY UPDATE status='COMPLETED',completed_at=VALUES(completed_at),
                  last_activity_at=VALUES(last_activity_at),attempts=attempts+1,xp_earned=50
                """, userId, lessonId, Timestamp.valueOf(now), Timestamp.valueOf(now));
        gamificationService.awardLessonComplete(userId, lessonId);
        return new ProgressResponse(lessonId, slug, "COMPLETED", 1, 50, false);
    }

    @Transactional
    public ExerciseSubmissionResponse submitExercise(long exerciseId, String submittedAnswer,
                                                      String requestedLanguage,
                                                      Authentication authentication) {
        requireAuthenticated(authentication);
        Long userId = userId(authentication.getName());
        Map<String, Object> exercise = jdbc.queryForMap("""
                SELECT e.id,e.exercise_type,e.prompt_czech,e.answer_czech,e.options_json,
                       e.expected_answers_json,e.config_json,e.ignore_diacritics,e.pass_threshold,
                       l.is_preview,l.id lesson_id
                FROM lesson_exercises e
                JOIN lessons l ON l.id=e.lesson_id
                JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                JOIN languages g ON g.id=c.language_id
                WHERE e.id=? AND l.published=TRUE AND c.published=TRUE AND g.published=TRUE
                """, exerciseId);
        if (!((Boolean) exercise.get("is_preview")) && !hasPremiumAccess(authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This exercise requires lifetime access.");
        }
        long lessonId = ((Number) exercise.get("lesson_id")).longValue();
        LearningLanguage learning = languages.ofLesson(lessonId);
        // Remembered per language so each one can be resumed on its own.
        languages.enrol(userId, learning.id());
        jdbc.update("UPDATE user_languages SET last_lesson_id=? WHERE user_id=? AND language_id=?",
                lessonId, userId, learning.id());
        String type = fixUtf8((String) exercise.get("exercise_type"));
        String expected = fixUtf8((String) exercise.get("answer_czech"));
        String optionsJson = fixUtf8((String) exercise.get("options_json"));
        String expectedJson = fixUtf8((String) exercise.get("expected_answers_json"));
        String configJson = fixUtf8((String) exercise.get("config_json"));
        boolean ignoreDiacritics = ((Boolean) exercise.get("ignore_diacritics"));
        int passThreshold = ((Number) exercise.get("pass_threshold")).intValue();

        String language = "en".equals(requestedLanguage) || "hi".equals(requestedLanguage)
                ? requestedLanguage : jdbc.query("""
                        SELECT teaching_language FROM user_preferences WHERE user_id=?
                        """, rs -> rs.next() ? rs.getString("teaching_language") : "en", userId);
        Map<String, Object> localized = jdbc.query("""
                SELECT options_json,expected_answers_json FROM lesson_exercise_translations
                WHERE exercise_id=? AND language_code=?
                """, rs -> {
            Map<String, Object> row = new HashMap<>();
            if (rs.next()) {
                row.put("options", rs.getString("options_json"));
                row.put("expected", rs.getString("expected_answers_json"));
            }
            return row;
        }, exerciseId, language);
        String localizedOptions = fixUtf8((String) localized.get("options"));
        String localizedExpected = fixUtf8((String) localized.get("expected"));
        String feedback = jdbc.query("""
                SELECT feedback_text FROM lesson_exercise_translations
                WHERE exercise_id=? AND language_code=?
                """, rs -> rs.next() ? rs.getString("feedback_text") : null,
                exerciseId, language);
        if (feedback == null) {
            feedback = jdbc.query("""
                    SELECT feedback_text FROM lesson_exercise_translations
                    WHERE exercise_id=? AND language_code='en'
                    """, rs -> rs.next() ? rs.getString("feedback_text") : null, exerciseId);
        }
        feedback = fixUtf8(feedback);

        Map<String, String> pairs = "WORD_MATCHING".equals(type)
                ? matchingPairs(localizedOptions, configJson, optionsJson) : Map.of();
        if (localizedExpected != null) {
            expectedJson = localizedExpected;
            expected = parseOptions(localizedExpected).stream().findFirst().orElse(expected);
        }
        ValidationResult result = validateExercise(type, submittedAnswer, expected,
                pairs, expectedJson, ignoreDiacritics, passThreshold, learning);
        String shownAnswer = "WORD_MATCHING".equals(type)
                ? pairs.entrySet().stream().map(e -> e.getKey() + " → " + e.getValue())
                        .collect(java.util.stream.Collectors.joining(", "))
                : expected == null ? "" : expected;
        int mistakeCount = result.correct() ? 0 : 1;
        if (type.equals("WORD_MATCHING") && result.details() != null) {
            mistakeCount = ((Number) result.details().getOrDefault("mistakes", 1)).intValue();
        }
        final int finalMistakeCount = mistakeCount;
        final ValidationResult finalResult = result;

        KeyHolder keyHolder = new GeneratedKeyHolder();
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO exercise_attempts
                      (user_id,exercise_id,submitted_answer,is_correct,score_percent,
                       mistake_count,attempted_at)
                    VALUES (?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, userId);
            ps.setLong(2, exerciseId);
            ps.setString(3, submittedAnswer);
            ps.setBoolean(4, finalResult.correct());
            ps.setInt(5, finalResult.score());
            ps.setInt(6, finalMistakeCount);
            ps.setTimestamp(7, now);
            return ps;
        }, keyHolder);
        Number attemptId = keyHolder.getKey();

        jdbc.update("""
                INSERT INTO exercise_answer_attempts
                  (attempt_id,exercise_id,answer_index,submitted_answer,correct_answer,
                   is_correct,score_percent)
                VALUES (?,?,?,?,?,?,?)
                """, attemptId == null ? 0 : attemptId.longValue(), exerciseId, 0,
                submittedAnswer, shownAnswer,
                result.correct(), result.score());

        if (!result.correct()) {
            jdbc.update("""
                    INSERT INTO exercise_mistakes
                      (attempt_id,submitted_value,expected_value,mistake_type,explanation)
                    VALUES (?,?,?,?,?)
                    """, attemptId == null ? 0 : attemptId.longValue(),
                    submittedAnswer, shownAnswer,
                    type, feedback);
        }
        if (result.correct()) {
            gamificationService.awardExerciseCorrect(userId, exerciseId);
        }
        return new ExerciseSubmissionResponse(
                attemptId == null ? 0 : attemptId.longValue(), exerciseId,
                result.correct(), result.score(), mistakeCount,
                result.correct() ? feedback : (feedback == null
                        ? "Try again. Check the explanation and diacritics." : feedback),
                shownAnswer);
    }

    private ValidationResult validateExercise(String type, String submitted, String expected,
                                               Map<String, String> expectedMap, String expectedJson,
                                               boolean ignoreDiacritics, int passThreshold,
                                               LearningLanguage learning) {
        java.util.function.BiFunction<String, Boolean, String> clean = (value, ignoreMarks) ->
                TextRules.normalize(value, learning.locale(), learning.joinsWithoutSpaces(), ignoreMarks);
        if (submitted == null) {
            return new ValidationResult(false, 0, null);
        }
        try {
            switch (type) {
                case "WORD_MATCHING" -> {
                    Map<String, Object> submittedMap;
                    try {
                        submittedMap = objectMapper.readValue(
                                submitted, new TypeReference<Map<String, Object>>() {});
                    } catch (Exception exception) {
                        submittedMap = Map.of();
                    }
                    int mistakes = 0;
                    for (Map.Entry<String, String> entry : expectedMap.entrySet()) {
                        Object actual = submittedMap.get(entry.getKey());
                        if (actual == null || !normalize(String.valueOf(actual))
                                .equals(normalize(entry.getValue()))) {
                            mistakes++;
                        }
                    }
                    int score = expectedMap.isEmpty() ? 0
                            : (int) Math.round(100.0 * (expectedMap.size() - mistakes)
                            / expectedMap.size());
                    Map<String, Object> details = new HashMap<>();
                    details.put("mistakes", mistakes);
                    return new ValidationResult(!expectedMap.isEmpty() && mistakes == 0,
                            score, details);
                }
                case "SENTENCE_ORDERING", "SENTENCE_CONSTRUCTION" -> {
                    List<String> submittedParts;
                    try {
                        submittedParts = objectMapper.readValue(
                                submitted, new TypeReference<List<String>>() {});
                    } catch (Exception exception) {
                        submittedParts = List.of(submitted.trim());
                    }
                    String submittedText = String.join(learning.joinsWithoutSpaces() ? "" : " ", submittedParts);
                    if (clean.apply(submittedText, false).equals(clean.apply(expected, false))) {
                        return new ValidationResult(true, 100, null);
                    }
                    int score = orderScore(expected, submittedParts, learning);
                    return new ValidationResult(false, score, null);
                }
                default -> {
                    List<String> accepted = new ArrayList<>();
                    if (expectedJson != null) {
                        try {
                            accepted = objectMapper.readValue(
                                    expectedJson, new TypeReference<List<String>>() {});
                        } catch (Exception ignored) {
                            accepted = List.of();
                        }
                    }
                    if (accepted.isEmpty() && expected != null) {
                        accepted.add(expected);
                    }
                    boolean correct = accepted.stream().anyMatch(answer ->
                            clean.apply(submitted, ignoreDiacritics)
                                    .equals(clean.apply(answer, ignoreDiacritics)));
                    if (!correct && ("WRITING".equals(type))) {
                        String trimmed = submitted.trim();
                        // Two characters already make a sentence in scripts such as Chinese.
                        boolean reasonableLength = trimmed.length() >= (learning.joinsWithoutSpaces() ? 2 : 6)
                                && accepted.stream().anyMatch(answer ->
                                clean.apply(trimmed, ignoreDiacritics)
                                        .contains(clean.apply(answer, ignoreDiacritics)));
                        if (reasonableLength) {
                            correct = true;
                        }
                    }
                    int score = correct ? 100 : 0;
                    if (passThreshold > 0 && score < passThreshold) {
                        correct = false;
                    }
                    return new ValidationResult(correct, score, null);
                }
            }
        } catch (Exception exception) {
            return new ValidationResult(false, 0, null);
        }
    }

    /** Share of positions filled correctly: by word, or by character position for unspaced scripts. */
    private static int orderScore(String expected, List<String> submitted, LearningLanguage learning) {
        boolean unspaced = learning.joinsWithoutSpaces();
        int total;
        int matches = 0;
        if (unspaced) {
            String wanted = TextRules.normalize(expected, learning.locale(), true, false);
            String built = TextRules.normalize(String.join("", submitted), learning.locale(), true, false);
            total = wanted.length();
            for (int i = 0; i < Math.min(total, built.length()); i++) {
                if (wanted.charAt(i) == built.charAt(i)) {
                    matches++;
                }
            }
        } else {
            String[] parts = expected.split("\\s+");
            total = parts.length;
            for (int i = 0; i < Math.min(total, submitted.size()); i++) {
                if (TextRules.normalize(parts[i], learning.locale(), false, false)
                        .equals(TextRules.normalize(submitted.get(i), learning.locale(), false, false))) {
                    matches++;
                }
            }
        }
        return total == 0 ? 0 : (int) Math.round(100.0 * matches / total);
    }

    private Map<String, String> matchingPairs(String localizedJson, String configJson,
                                              String optionsJson) {
        try {
            com.fasterxml.jackson.databind.JsonNode node = null;
            if (localizedJson != null) {
                node = objectMapper.readTree(localizedJson);
            }
            if ((node == null || !node.isObject()) && configJson != null) {
                node = objectMapper.readTree(configJson).get("pairs");
            }
            if ((node == null || !node.isObject()) && optionsJson != null) {
                node = objectMapper.readTree(optionsJson);
            }
            Map<String, String> pairs = new java.util.TreeMap<>();
            if (node != null && node.isObject()) {
                node.fields().forEachRemaining(e -> pairs.put(e.getKey(), e.getValue().asText()));
            }
            return pairs;
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return Map.of();
        }
    }

    /** Alphabetical, so the stored (correct) word order never reaches the browser. */
    static List<String> scrambled(List<String> words) {
        List<String> result = new ArrayList<>(words);
        java.util.Collections.sort(result);
        if (result.size() > 1 && result.equals(words)) {
            java.util.Collections.reverse(result);
        }
        return result;
    }

    private String passage(String configJson) {
        if (configJson == null) {
            return null;
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node = objectMapper.readTree(configJson).get("passage");
            return node == null ? null : node.asText();
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return null;
        }
    }

    public DashboardResponse dashboard(String target, Authentication authentication) {
        requireAuthenticated(authentication);
        Long userId = userId(authentication.getName());
        LearningLanguage learning = languages.resolve(authentication, target);
        String progress = """
                 FROM lesson_progress p JOIN lessons l ON l.id=p.lesson_id
                 JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                WHERE p.user_id=? AND c.language_id=?
                """;
        Integer completed = jdbc.queryForObject("SELECT COUNT(*)" + progress + " AND p.status='COMPLETED'",
                Integer.class, userId, learning.id());
        Integer inProgress = jdbc.queryForObject("SELECT COUNT(*)" + progress + " AND p.status='IN_PROGRESS'",
                Integer.class, userId, learning.id());
        Integer xp = jdbc.queryForObject("SELECT COALESCE(SUM(p.xp_earned),0)" + progress,
                Integer.class, userId, learning.id());
        CourseSummary current = courses("en", learning.code(), authentication).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                        "No published curriculum is available."));
        List<LessonSummary> continueLessons = jdbc.query("""
                SELECT l.id,l.slug,l.sort_order,l.is_preview,l.estimated_minutes,
                       lt.title,lt.objective,p.status
                FROM lessons l
                JOIN lesson_translations lt ON lt.lesson_id=l.id AND lt.language_code='en'
                LEFT JOIN lesson_progress p ON p.lesson_id=l.id AND p.user_id=?
                JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                LEFT JOIN user_languages ul ON ul.user_id=? AND ul.language_id=c.language_id
                WHERE l.published=TRUE AND c.published=TRUE AND c.language_id=?
                  AND (p.status IS NULL OR p.status='IN_PROGRESS')
                  AND (l.is_preview=TRUE OR EXISTS (
                      SELECT 1 FROM access_entitlements ae
                      WHERE ae.user_id=? AND ae.revoked_at IS NULL
                  ))
                ORDER BY (l.id <=> ul.last_lesson_id) DESC,c.sort_order,u.sort_order,l.sort_order,l.id
                LIMIT 3
                """, (rs, row) -> new LessonSummary(rs.getLong("id"), rs.getString("slug"),
                rs.getInt("sort_order"), rs.getString("title"), rs.getString("objective"),
                rs.getBoolean("is_preview"), rs.getInt("estimated_minutes"),
                rs.getString("status") == null ? "NOT_STARTED" : rs.getString("status")),
                userId, userId, learning.id(), userId);
        return new DashboardResponse(completed == null ? 0 : completed,
                inProgress == null ? 0 : inProgress, xp == null ? 0 : xp, current, continueLessons);
    }

    /** Admins may preview drafts; learners only ever see published lessons. */
    public record AudioFile(String fileName, String contentType) {
    }

    /** A recording is as private as the lesson its word belongs to. */
    public AudioFile audio(long vocabularyId, Authentication authentication) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT a.file_name,a.content_type,l.is_preview,
                       IF(l.published AND c.published AND g.published,1,0) visible
                FROM vocabulary_audio a JOIN vocabulary v ON v.id=a.vocabulary_id
                JOIN lessons l ON l.id=v.lesson_id JOIN units u ON u.id=l.unit_id
                JOIN courses c ON c.id=u.course_id JOIN languages g ON g.id=c.language_id
                WHERE a.vocabulary_id=?
                """, vocabularyId);
        boolean allowed = !rows.isEmpty() && (isAdmin(authentication)
                || ((Number) rows.getFirst().get("visible")).intValue() == 1
                && (Boolean.TRUE.equals(rows.getFirst().get("is_preview")) || hasPremiumAccess(authentication)));
        if (!allowed) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Recording not found.");
        }
        return new AudioFile((String) rows.getFirst().get("file_name"), (String) rows.getFirst().get("content_type"));
    }

    private static boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"));
    }

    private boolean hasPremiumAccess(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        if (isAdmin(authentication)) {
            return true;
        }
        Long userId = jdbc.query("""
                SELECT id FROM users WHERE email=?
                """, rs -> rs.next() ? rs.getLong("id") : null,
                authentication.getName().toLowerCase(Locale.ROOT));
        if (userId == null) {
            return false;
        }
        if (allLessonsFree) {
            return true;
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM access_entitlements
                WHERE user_id=? AND revoked_at IS NULL
                """, Integer.class, userId);
        return count != null && count > 0;
    }

    private Long userId(String email) {
        Long id = jdbc.query("""
                SELECT id FROM users WHERE email=?
                """, rs -> rs.next() ? rs.getLong("id") : null,
                email.toLowerCase(Locale.ROOT));
        if (id == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authentication required.");
        }
        return id;
    }

    private static void requireAuthenticated(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authentication required.");
        }
    }

    private static String fixUtf8(String value) {
        if (value == null || (!value.contains("Ã") && !value.contains("Ä")
                && !value.contains("Â") && !value.contains("â"))) {
            return value;
        }
        try {
            String repaired = new String(value.getBytes(StandardCharsets.ISO_8859_1),
                    StandardCharsets.UTF_8);
            return repaired.indexOf('\uFFFD') >= 0 ? value : repaired;
        } catch (Exception exception) {
            return value;
        }
    }

    private static String normalize(String value) {
        return normalizeAnswer(value, false);
    }

    static String normalizeAnswer(String value, boolean ignoreDiacritics) {
        return TextRules.normalize(value, Locale.ROOT, false, ignoreDiacritics);
    }

    public List<ExerciseAttemptHistory> exerciseHistory(Authentication authentication) {
        requireAuthenticated(authentication);
        Long userId = userId(authentication.getName());
        return jdbc.query("""
                SELECT ea.id attempt_id,ea.exercise_id,e.exercise_type,ea.is_correct,
                       ea.score_percent,ea.mistake_count,
                       DATE_FORMAT(ea.attempted_at,'%Y-%m-%dT%H:%i:%s') attempted_at
                FROM exercise_attempts ea
                JOIN lesson_exercises e ON e.id=ea.exercise_id
                WHERE ea.user_id=?
                ORDER BY ea.attempted_at DESC
                LIMIT 100
                """, (rs, row) -> new ExerciseAttemptHistory(
                rs.getLong("attempt_id"), rs.getLong("exercise_id"),
                rs.getString("exercise_type"), rs.getBoolean("is_correct"),
                rs.getInt("score_percent"), rs.getInt("mistake_count"),
                rs.getString("attempted_at")), userId);
    }

    private List<String> parseOptions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return List.of();
        }
    }
}
