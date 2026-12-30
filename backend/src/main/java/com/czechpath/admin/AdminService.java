package com.czechpath.admin;

import com.czechpath.admin.AdminDtos.ExerciseInput;
import com.czechpath.curriculum.AudioStorage;
import com.czechpath.admin.AdminDtos.LessonUpdate;
import com.czechpath.admin.AdminDtos.NewLesson;
import com.czechpath.admin.AdminDtos.PriceInput;
import com.czechpath.admin.AdminDtos.SectionInput;
import com.czechpath.admin.AdminDtos.WordInput;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminService {
    /** Types whose answer is edited as text. The others keep their structured answers. */
    private static final Set<String> CHOICE_TYPES =
            Set.of("MULTIPLE_CHOICE", "LISTENING_COMPREHENSION", "VOCABULARY_RECALL", "READING_COMPREHENSION");
    private static final Set<String> TEXT_TYPES =
            Set.of("TRANSLATION", "FILL_IN_THE_BLANKS", "WRITING", "SPEAKING", "CORRECT_SPELLING", "GRAMMAR_CORRECTION");
    private static final Set<String> ORDER_TYPES = Set.of("SENTENCE_ORDERING", "SENTENCE_CONSTRUCTION");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    private final AudioStorage audio;

    public AdminService(JdbcTemplate jdbc, ObjectMapper json, AudioStorage audio) {
        this.audio = audio;
        this.jdbc = jdbc;
        this.json = json;
    }

    public Map<String, Object> overview() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("stats", jdbc.queryForMap("""
                SELECT (SELECT COUNT(*) FROM users) users,
                       (SELECT COUNT(DISTINCT user_id) FROM access_entitlements WHERE revoked_at IS NULL) premium,
                       (SELECT COUNT(*) FROM lessons WHERE published=TRUE) publishedLessons,
                       (SELECT COUNT(*) FROM exercise_attempts) exerciseAttempts,
                       (SELECT COUNT(*) FROM lesson_progress WHERE status='COMPLETED') lessonsCompleted
                """));
        result.put("courses", jdbc.queryForList("""
                SELECT c.id,c.slug,c.cefr_code level,g.code language,g.native_name nativeName,g.text_direction direction
                FROM courses c JOIN languages g ON g.id=c.language_id ORDER BY g.sort_order,c.sort_order
                """));
        result.put("lessons", jdbc.queryForList("""
                SELECT l.id,l.slug,c.cefr_code level,g.code language,t.title,l.published,l.is_preview preview
                FROM lessons l JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                JOIN languages g ON g.id=c.language_id
                LEFT JOIN lesson_translations t ON t.lesson_id=l.id AND t.language_code='en'
                ORDER BY g.sort_order,c.sort_order,u.sort_order,l.sort_order
                """));
        result.put("pricing", jdbc.queryForList("""
                SELECT region_code region,currency,amount_minor amountMinor,display_amount displayAmount,active
                FROM regional_pricing ORDER BY region_code
                """));
        result.put("users", jdbc.queryForList("""
                SELECT u.id,u.email,u.display_name name,u.email_verified verified,
                  EXISTS(SELECT 1 FROM access_entitlements a WHERE a.user_id=u.id AND a.revoked_at IS NULL) lifetime
                FROM users u ORDER BY u.id DESC LIMIT 100
                """));
        result.put("payments", jdbc.queryForList("""
                SELECT o.id,u.email,o.provider,o.currency,o.amount_minor amountMinor,o.status,o.created_at at
                FROM payment_orders o JOIN users u ON u.id=o.user_id ORDER BY o.id DESC LIMIT 100
                """));
        result.put("audit", jdbc.queryForList("""
                SELECT admin_email admin,action,target,created_at at FROM admin_audit_log ORDER BY id DESC LIMIT 50
                """));
        return result;
    }

    public Map<String, Object> lesson(long id) {
        Map<String, Object> lesson = new LinkedHashMap<>(one("""
                SELECT l.id,l.slug,l.published,l.is_preview preview,l.estimated_minutes estimatedMinutes,
                       g.code language,g.name languageName,g.native_name nativeName,g.text_direction direction
                FROM lessons l JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                JOIN languages g ON g.id=c.language_id WHERE l.id=?
                """, id));
        for (String language : List.of("en", "hi")) {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT title,objective FROM lesson_translations WHERE lesson_id=? AND language_code=?", id, language);
            lesson.put(language, rows.isEmpty() ? Map.of("title", "", "objective", "") : rows.getFirst());
        }
        lesson.put("sections", jdbc.queryForList("""
                SELECT s.id,e.title titleEn,e.body bodyEn,h.title titleHi,h.body bodyHi
                FROM lesson_sections s
                LEFT JOIN lesson_section_translations e ON e.section_id=s.id AND e.language_code='en'
                LEFT JOIN lesson_section_translations h ON h.section_id=s.id AND h.language_code='hi'
                WHERE s.lesson_id=? ORDER BY s.sort_order
                """, id));
        lesson.put("vocabulary", jdbc.queryForList("""
                SELECT v.id,v.czech_text czech,v.pronunciation,v.czech_example example,e.primary_text en,h.primary_text hi,
                       EXISTS(SELECT 1 FROM vocabulary_audio a WHERE a.vocabulary_id=v.id) audio
                FROM vocabulary v
                LEFT JOIN vocabulary_translations e ON e.vocabulary_id=v.id AND e.language_code='en'
                LEFT JOIN vocabulary_translations h ON h.vocabulary_id=v.id AND h.language_code='hi'
                WHERE v.lesson_id=? ORDER BY v.sort_order
                """, id));
        List<Map<String, Object>> exercises = jdbc.queryForList("""
                SELECT x.id,x.exercise_type type,x.prompt_czech promptCzech,x.answer_czech answer,
                       x.expected_answers_json answers,x.options_json choices,
                       e.prompt_text promptEn,e.feedback_text feedbackEn,h.prompt_text promptHi,h.feedback_text feedbackHi,
                       e.options_json choicesEn,e.expected_answers_json answersEn,
                       h.options_json choicesHi,h.expected_answers_json answersHi,x.config_json config
                FROM lesson_exercises x
                LEFT JOIN lesson_exercise_translations e ON e.exercise_id=x.id AND e.language_code='en'
                LEFT JOIN lesson_exercise_translations h ON h.exercise_id=x.id AND h.language_code='hi'
                WHERE x.lesson_id=? ORDER BY x.sort_order
                """, id);
        for (Map<String, Object> exercise : exercises) {
            List<String> answers = strings(exercise.get("answers"));
            exercise.put("answers", answers.isEmpty() ? List.of(String.valueOf(exercise.get("answer"))) : answers);
            for (String key : List.of("choices", "choicesEn", "answersEn", "choicesHi", "answersHi")) {
                exercise.put(key, strings(exercise.get(key)));
            }
        }
        for (Map<String, Object> exercise : exercises) {
            Object config = exercise.remove("config");
            exercise.put("passage", node(config).path("passage").asText(""));
            if ("WORD_MATCHING".equals(exercise.get("type"))) {
                var pairs = node(config).path("pairs");
                Object stored = jdbc.queryForObject("SELECT options_json FROM lesson_exercises WHERE id=?",
                        Object.class, exercise.get("id"));
                exercise.put("pairs", pairLines(pairs.isObject() ? pairs : node(stored)));
                Object hindi = jdbc.query("SELECT options_json FROM lesson_exercise_translations "
                        + "WHERE exercise_id=? AND language_code='hi'",
                        rs -> rs.next() ? rs.getString(1) : null, exercise.get("id"));
                exercise.put("pairsHi", pairLines(node(hindi)));
            }
        }
        lesson.put("exercises", exercises);
        return lesson;
    }

    @Transactional
    public long createLesson(NewLesson input) {
        if (count("SELECT COUNT(*) FROM lessons WHERE slug=?", input.slug()) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A lesson with this address already exists.");
        }
        List<Long> units = input.unitId() != null
                ? jdbc.queryForList("SELECT id FROM units WHERE id=? AND course_id=?", Long.class,
                        input.unitId(), input.courseId())
                : jdbc.queryForList("SELECT id FROM units WHERE course_id=? ORDER BY sort_order LIMIT 1",
                        Long.class, input.courseId());
        if (units.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That course has no unit.");
        }
        long unit = units.getFirst();
        int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM lessons WHERE unit_id=?", unit);
        long id = insert("INSERT INTO lessons (unit_id,slug,sort_order,published) VALUES (?,?,?,FALSE)",
                unit, input.slug(), order);
        saveText(id, "en", input.en());
        saveText(id, "hi", input.hi());
        audit("CREATE_LESSON", input.slug());
        return id;
    }

    @Transactional
    public void updateLesson(long id, LessonUpdate input) {
        one("SELECT id FROM lessons WHERE id=?", id);
        if (input.published() && count("SELECT COUNT(*) FROM lesson_exercises WHERE lesson_id=?", id) == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add at least one exercise before publishing.");
        }
        jdbc.update("UPDATE lessons SET published=?,is_preview=?,estimated_minutes=? WHERE id=?",
                input.published(), input.preview(), input.estimatedMinutes(), id);
        saveText(id, "en", input.en());
        saveText(id, "hi", input.hi());
        audit("UPDATE_LESSON", "lesson " + id + (input.published() ? " (published)" : " (draft)"));
    }

    @Transactional
    public void saveSection(long lessonId, Long sectionId, SectionInput input) {
        long id;
        if (sectionId == null) {
            one("SELECT id FROM lessons WHERE id=?", lessonId);
            int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM lesson_sections WHERE lesson_id=?", lessonId);
            id = insert("INSERT INTO lesson_sections (lesson_id,section_type,sort_order) VALUES (?,'GRAMMAR',?)",
                    lessonId, order);
        } else {
            child("lesson_sections", lessonId, sectionId);
            id = sectionId;
        }
        String sql = """
                INSERT INTO lesson_section_translations (section_id,language_code,title,body) VALUES (?,?,?,?)
                ON DUPLICATE KEY UPDATE title=VALUES(title),body=VALUES(body)
                """;
        jdbc.update(sql, id, "en", input.titleEn(), input.bodyEn());
        jdbc.update(sql, id, "hi", input.titleHi(), input.bodyHi());
        audit("SAVE_SECTION", "section " + id);
    }

    @Transactional
    public void saveWord(long lessonId, Long wordId, WordInput input) {
        long id;
        if (wordId == null) {
            one("SELECT id FROM lessons WHERE id=?", lessonId);
            int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM vocabulary WHERE lesson_id=?", lessonId);
            id = insert("INSERT INTO vocabulary (lesson_id,czech_text,pronunciation,czech_example,sort_order) "
                    + "VALUES (?,?,?,?,?)", lessonId, input.czech(), input.pronunciation(), input.example(), order);
        } else {
            child("vocabulary", lessonId, wordId);
            id = wordId;
            jdbc.update("UPDATE vocabulary SET czech_text=?,pronunciation=?,czech_example=? WHERE id=?",
                    input.czech(), input.pronunciation(), input.example(), id);
        }
        String sql = """
                INSERT INTO vocabulary_translations (vocabulary_id,language_code,primary_text) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE primary_text=VALUES(primary_text)
                """;
        jdbc.update(sql, id, "en", input.en());
        jdbc.update(sql, id, "hi", input.hi());
        audit("SAVE_WORD", input.czech());
    }

    @Transactional
    public void saveExercise(long lessonId, Long exerciseId, ExerciseInput input) {
        String type = input.type();
        boolean editable = CHOICE_TYPES.contains(type) || TEXT_TYPES.contains(type) || ORDER_TYPES.contains(type);
        if ("WORD_MATCHING".equals(exerciseId == null ? type : exerciseType(lessonId, exerciseId))) {
            saveMatching(lessonId, exerciseId, input);
            return;
        }
        if (exerciseId != null) {
            child("lesson_exercises", lessonId, exerciseId);
            type = jdbc.queryForObject("SELECT exercise_type FROM lesson_exercises WHERE id=?", String.class, exerciseId);
            editable = CHOICE_TYPES.contains(type) || TEXT_TYPES.contains(type) || ORDER_TYPES.contains(type);
        } else if (!editable) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This exercise type cannot be created here.");
        }
        if (editable) {
            if (input.answers().isEmpty()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter at least one correct answer.");
            }
            if (CHOICE_TYPES.contains(type) && !input.choices().contains(input.answers().getFirst())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The choices must include the correct answer.");
            }
        }
        List<String> choices = ORDER_TYPES.contains(type) && input.choices().isEmpty() && !input.answers().isEmpty()
                ? tiles(lessonId, input.answers().getFirst()) : input.choices();
        long id;
        if (exerciseId == null) {
            one("SELECT id FROM lessons WHERE id=?", lessonId);
            int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM lesson_exercises WHERE lesson_id=?", lessonId);
            id = insert("INSERT INTO lesson_exercises (lesson_id,exercise_type,sort_order,prompt_czech,answer_czech,"
                            + "expected_answers_json,options_json,ignore_diacritics) VALUES (?,?,?,?,?,?,?,?)",
                    lessonId, type, order, input.promptCzech(), input.answers().getFirst(), write(input.answers()),
                    write(choices), "SPEAKING".equals(type));
        } else {
            id = exerciseId;
            if (editable) {
                jdbc.update("UPDATE lesson_exercises SET prompt_czech=?,answer_czech=?,expected_answers_json=?,"
                                + "options_json=? WHERE id=?", input.promptCzech(), input.answers().getFirst(),
                        write(input.answers()), write(choices), id);
            } else {
                jdbc.update("UPDATE lesson_exercises SET prompt_czech=? WHERE id=?", input.promptCzech(), id);
            }
        }
        String sql = """
                INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text)
                VALUES (?,?,?,?)
                ON DUPLICATE KEY UPDATE prompt_text=VALUES(prompt_text),feedback_text=VALUES(feedback_text)
                """;
        jdbc.update(sql, id, "en", input.promptEn(), input.feedbackEn());
        jdbc.update(sql, id, "hi", input.promptHi(), input.feedbackHi());
        if ("READING_COMPREHENSION".equals(type)) {
            if (input.passage() == null || input.passage().isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter the text to read.");
            }
            jdbc.update("UPDATE lesson_exercises SET config_json=? WHERE id=?",
                    writeObject(Map.of("passage", input.passage())), id);
        }
        // Per-language choices override the shared ones for learners, so they must be editable too.
        if (editable) {
            saveOverrides(id, type, "en", input.choicesEn(), input.answersEn(), choices, input.answers());
            saveOverrides(id, type, "hi", input.choicesHi(), input.answersHi(), choices, input.answers());
        }
        audit("SAVE_EXERCISE", type + " " + id);
    }

    @Transactional
    public void delete(String table, long lessonId, long id) {
        child(table, lessonId, id);
        if ("lesson_exercises".equals(table)
                && count("SELECT COUNT(*) FROM exercise_answer_attempts WHERE exercise_id=?", id) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Learners already have progress on this item, so it cannot be deleted. Edit it instead.");
        }
        try {
            jdbc.update("DELETE FROM " + table + " WHERE id=?", id);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Learners already have progress on this item, so it cannot be deleted. Edit it instead.");
        }
        if ("lesson_exercises".equals(table)
                && count("SELECT COUNT(*) FROM lesson_exercises WHERE lesson_id=?", lessonId) == 0) {
            jdbc.update("UPDATE lessons SET published=FALSE WHERE id=?", lessonId);
        }
        audit("DELETE", table + " " + id);
    }

    @Transactional
    public void updatePrice(String region, PriceInput input) {
        one("SELECT region_code FROM regional_pricing WHERE region_code=?", region);
        jdbc.update("UPDATE regional_pricing SET amount_minor=?,display_amount=?,active=? WHERE region_code=?",
                input.amountMinor(), input.displayAmount(), input.active(), region);
        audit("UPDATE_PRICE", region + " " + input.amountMinor());
    }

    /** Manual grants are separate from purchases; removing access revokes every source. */
    @Transactional
    public void setAccess(long userId, boolean lifetime) {
        one("SELECT id FROM users WHERE id=?", userId);
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        if (lifetime) {
            jdbc.update("""
                    INSERT INTO access_entitlements (user_id,entitlement_type,granted_at,source)
                    VALUES (?,'LIFETIME',?,'ADMIN')
                    ON DUPLICATE KEY UPDATE revoked_at=NULL,granted_at=VALUES(granted_at)
                    """, userId, now);
        } else {
            jdbc.update("UPDATE access_entitlements SET revoked_at=? WHERE user_id=? AND revoked_at IS NULL", now, userId);
        }
        audit(lifetime ? "GRANT_ACCESS" : "REVOKE_ACCESS", "user " + userId);
    }

    /** Words for spaced languages; single characters for scripts written without spaces. */
    private List<String> tiles(long lessonId, String answer) {
        String separation = jdbc.queryForObject("""
                SELECT g.word_separation FROM lessons l JOIN units u ON u.id=l.unit_id
                JOIN courses c ON c.id=u.course_id JOIN languages g ON g.id=c.language_id WHERE l.id=?
                """, String.class, lessonId);
        if ("CHARACTERS".equals(separation)) {
            return answer.codePoints().filter(point -> !Character.isWhitespace(point))
                    .mapToObj(Character::toString).toList();
        }
        return List.of(answer.trim().split("\\s+"));
    }

    private String exerciseType(long lessonId, long exerciseId) {
        child("lesson_exercises", lessonId, exerciseId);
        return jdbc.queryForObject("SELECT exercise_type FROM lesson_exercises WHERE id=?", String.class, exerciseId);
    }

    /** Pairs are entered as "word = meaning" lines, once for English and once for Hindi. */
    private void saveMatching(long lessonId, Long exerciseId, ExerciseInput input) {
        Map<String, String> english = pairs(input.pairs());
        Map<String, String> hindi = pairs(input.pairsHi());
        if (!english.keySet().equals(hindi.keySet())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Use the same words in the English and Hindi pairs.");
        }
        String config = writeObject(Map.of("pairs", english));
        long id;
        if (exerciseId == null) {
            one("SELECT id FROM lessons WHERE id=?", lessonId);
            int order = count("SELECT COALESCE(MAX(sort_order),-1)+1 FROM lesson_exercises WHERE lesson_id=?", lessonId);
            id = insert("INSERT INTO lesson_exercises (lesson_id,exercise_type,sort_order,prompt_czech,answer_czech,"
                    + "options_json,config_json) VALUES (?,'WORD_MATCHING',?,?,'',?,?)",
                    lessonId, order, input.promptCzech(), writeObject(english), config);
        } else {
            id = exerciseId;
            jdbc.update("UPDATE lesson_exercises SET prompt_czech=?,options_json=?,config_json=? WHERE id=?",
                    input.promptCzech(), writeObject(english), config, id);
        }
        String sql = """
                INSERT INTO lesson_exercise_translations (exercise_id,language_code,prompt_text,feedback_text,options_json)
                VALUES (?,?,?,?,?)
                ON DUPLICATE KEY UPDATE prompt_text=VALUES(prompt_text),feedback_text=VALUES(feedback_text),
                    options_json=VALUES(options_json)
                """;
        jdbc.update(sql, id, "en", input.promptEn(), input.feedbackEn(), null);
        jdbc.update(sql, id, "hi", input.promptHi(), input.feedbackHi(), writeObject(hindi));
        audit("SAVE_EXERCISE", "WORD_MATCHING " + id);
    }

    private static Map<String, String> pairs(List<String> lines) {
        Map<String, String> result = new LinkedHashMap<>();
        for (String line : lines == null ? List.<String>of() : lines) {
            String[] parts = line.split("=", 2);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()
                    || result.put(parts[0].trim(), parts[1].trim()) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Write one pair per line as: word = meaning, with no repeats.");
            }
        }
        if (result.size() < 2 || Set.copyOf(result.values()).size() != result.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Matching needs at least two pairs with different meanings.");
        }
        return result;
    }

    private static List<String> pairLines(com.fasterxml.jackson.databind.JsonNode pairs) {
        List<String> lines = new java.util.ArrayList<>();
        pairs.fields().forEachRemaining(entry -> lines.add(entry.getKey() + " = " + entry.getValue().asText()));
        return lines;
    }

    private com.fasterxml.jackson.databind.JsonNode node(Object stored) {
        try {
            return stored == null ? json.createObjectNode() : json.readTree(stored.toString());
        } catch (JsonProcessingException exception) {
            return json.createObjectNode();
        }
    }

    private String writeObject(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    @Transactional
    public void saveAudio(long wordId, byte[] data) {
        one("SELECT id FROM vocabulary WHERE id=?", wordId);
        removeAudioFile(wordId);
        AudioStorage.Stored stored = audio.save(data);
        jdbc.update("""
                INSERT INTO vocabulary_audio (vocabulary_id,file_name,content_type) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE file_name=VALUES(file_name),content_type=VALUES(content_type)
                """, wordId, stored.fileName(), stored.contentType());
        audit("SAVE_AUDIO", "word " + wordId);
    }

    @Transactional
    public void deleteAudio(long wordId) {
        removeAudioFile(wordId);
        jdbc.update("DELETE FROM vocabulary_audio WHERE vocabulary_id=?", wordId);
        audit("DELETE_AUDIO", "word " + wordId);
    }

    private void removeAudioFile(long wordId) {
        jdbc.queryForList("SELECT file_name FROM vocabulary_audio WHERE vocabulary_id=?", String.class, wordId)
                .forEach(audio::delete);
    }

    private void saveOverrides(long exerciseId, String type, String language, List<String> choices,
                               List<String> answers, List<String> sharedChoices, List<String> sharedAnswers) {
        boolean noChoices = choices == null || choices.isEmpty();
        boolean noAnswers = answers == null || answers.isEmpty();
        List<String> shownChoices = noChoices ? sharedChoices : choices;
        String accepted = (noAnswers ? sharedAnswers : answers).getFirst();
        if (CHOICE_TYPES.contains(type) && !shownChoices.contains(accepted)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The " + language + " choices must include its correct answer.");
        }
        jdbc.update("UPDATE lesson_exercise_translations SET options_json=?,expected_answers_json=? "
                        + "WHERE exercise_id=? AND language_code=?",
                noChoices ? null : write(choices), noAnswers ? null : write(answers), exerciseId, language);
    }

    private void saveText(long lessonId, String language, AdminDtos.LessonText text) {
        jdbc.update("""
                INSERT INTO lesson_translations (lesson_id,language_code,title,objective) VALUES (?,?,?,?)
                ON DUPLICATE KEY UPDATE title=VALUES(title),objective=VALUES(objective)
                """, lessonId, language, text.title(), text.objective());
    }

    private void audit(String action, String target) {
        jdbc.update("INSERT INTO admin_audit_log (admin_email,action,target,created_at) VALUES (?,?,?,?)",
                SecurityContextHolder.getContext().getAuthentication().getName(), action,
                target.length() > 160 ? target.substring(0, 160) : target,
                Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    }

    private void child(String table, long lessonId, long id) {
        one("SELECT id FROM " + table + " WHERE id=? AND lesson_id=?", id, lessonId);
    }

    private Map<String, Object> one(String sql, Object... args) {
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found.");
        }
        return rows.getFirst();
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private long insert(String sql, Object... args) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                statement.setObject(i + 1, args[i]);
            }
            return statement;
        }, keys);
        return keys.getKey().longValue();
    }

    private String write(List<String> values) {
        try {
            return json.writeValueAsString(values);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    /** Stored lists only; word-matching objects are left to the lesson author tools. */
    private List<String> strings(Object stored) {
        if (stored == null) {
            return List.of();
        }
        try {
            var node = json.readTree(stored.toString());
            if (!node.isArray()) {
                return List.of();
            }
            return java.util.stream.StreamSupport.stream(node.spliterator(), false).map(n -> n.asText()).toList();
        } catch (JsonProcessingException exception) {
            return List.of();
        }
    }
}
