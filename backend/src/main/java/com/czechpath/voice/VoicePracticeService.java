package com.czechpath.voice;

import com.czechpath.voice.VoicePracticeDtos.AttemptRequest;
import com.czechpath.voice.VoicePracticeDtos.AttemptResponse;
import com.czechpath.voice.VoicePracticeDtos.Prompt;
import com.czechpath.voice.VoicePracticeDtos.Stats;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import com.czechpath.language.LanguageService;
import com.czechpath.language.LearningLanguage;
import com.czechpath.language.TextRules;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class VoicePracticeService {
    private final JdbcTemplate jdbc;

    private final LanguageService languages;

    /** Set while the site is free: every signed-in learner can open every lesson. */
    @org.springframework.beans.factory.annotation.Value("${czechpath.all-lessons-free:false}")
    private boolean allLessonsFree;

    public VoicePracticeService(JdbcTemplate jdbc, LanguageService languages) {
        this.jdbc = jdbc;
        this.languages = languages;
    }

    public List<Prompt> prompts(Authentication authentication, String language, int limit,
                                String level, String target) {
        String cefr = level == null ? "" : level;
        if (!cefr.isEmpty() && !cefr.matches("A0|A1|A2|B1|B2|C1|C2")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown level.");
        }
        long userId = requireUser(authentication);
        if (limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Limit must be between 1 and 50.");
        }
        String teachingLanguage = language == null || language.isBlank()
                ? preferredLanguage(userId) : language;
        if (!"en".equals(teachingLanguage) && !"hi".equals(teachingLanguage)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Language must be en or hi.");
        }
        boolean premiumAccess = hasPremiumAccess(userId, authentication);
        long learning = languages.resolve(authentication, target).id();
        return jdbc.query("""
                SELECT v.id,v.czech_text,v.pronunciation,v.czech_example,
                       vt.primary_text,lt.title
                FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE AND c.language_id=?
                JOIN vocabulary_translations vt
                  ON vt.vocabulary_id=v.id AND vt.language_code=?
                JOIN lesson_translations lt
                  ON lt.lesson_id=l.id AND lt.language_code=?
                WHERE (l.is_preview=TRUE OR ?=TRUE OR EXISTS (
                    SELECT 1 FROM access_entitlements ae
                    WHERE ae.user_id=? AND ae.revoked_at IS NULL
                )) AND (?='' OR c.cefr_code=?)
                ORDER BY c.sort_order,u.sort_order,l.sort_order,v.sort_order
                LIMIT ?
                """, (rs, row) -> new Prompt(
                rs.getLong("id"), fixUtf8(rs.getString("czech_text")),
                rs.getString("pronunciation"), fixUtf8(rs.getString("czech_example")),
                fixUtf8(rs.getString("primary_text")), fixUtf8(rs.getString("title"))),
                learning, teachingLanguage, teachingLanguage, premiumAccess, userId, cefr, cefr, limit);
    }

    public Stats stats(Authentication authentication, String target) {
        long userId = requireUser(authentication);
        long learning = languages.resolve(authentication, target).id();
        boolean premiumAccess = hasPremiumAccess(userId, authentication);
        return jdbc.query("""
                SELECT COUNT(*) total_attempts,
                       COALESCE(SUM(a.text_match),0) matching_attempts,
                       COUNT(DISTINCT a.vocabulary_id) practiced_words
                FROM voice_practice_attempts a
                JOIN vocabulary v ON v.id=a.vocabulary_id
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE AND c.language_id=?
                WHERE a.user_id=? AND
                  (l.is_preview=TRUE OR ?=TRUE OR EXISTS (
                    SELECT 1 FROM access_entitlements ae
                    WHERE ae.user_id=? AND ae.revoked_at IS NULL
                  ))
                """, rs -> {
            if (!rs.next()) {
                return new Stats(0, 0, 0);
            }
            return new Stats(rs.getInt("total_attempts"), rs.getInt("matching_attempts"),
                    rs.getInt("practiced_words"));
        }, learning, userId, premiumAccess, userId);
    }

    @Transactional
    public AttemptResponse practice(Authentication authentication, long vocabularyId,
                                    AttemptRequest request) {
        long userId = requireUser(authentication);
        PromptTarget target = jdbc.query("""
                SELECT v.czech_text,l.is_preview,c.language_id
                FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE
                JOIN languages g ON g.id=c.language_id AND (g.published=TRUE OR ?)
                WHERE v.id=?
                """, rs -> rs.next() ? new PromptTarget(rs.getString("czech_text"),
                rs.getBoolean("is_preview"), rs.getLong("language_id")) : null,
                LanguageService.isAdmin(authentication), vocabularyId);
        if (target == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Pronunciation prompt not found.");
        }
        if (!target.preview() && !hasPremiumAccess(userId, authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This pronunciation prompt requires lifetime access.");
        }
        String expectedText = target.czechText();
        LearningLanguage learning = languages.byId(target.languageId());
        boolean matches = TextRules.normalize(request.transcript(), learning.locale(),
                        learning.joinsWithoutSpaces(), false)
                .equals(TextRules.normalize(expectedText, learning.locale(), learning.joinsWithoutSpaces(), false));
        Timestamp now = Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC));
        try {
            jdbc.update("""
                    INSERT INTO voice_practice_attempts
                      (user_id,vocabulary_id,request_id,text_match,created_at)
                    VALUES (?,?,?,?,?)
                    """, userId, vocabularyId, request.requestId().toString(), matches, now);
        } catch (DuplicateKeyException duplicateRequest) {
            AttemptResponse existing = jdbc.query("""
                    SELECT a.vocabulary_id,a.text_match,v.czech_text
                    FROM voice_practice_attempts a
                    JOIN vocabulary v ON v.id=a.vocabulary_id
                    WHERE a.user_id=? AND a.request_id=?
                    """, rs -> rs.next() ? response(userId, rs.getLong("vocabulary_id"),
                    rs.getBoolean("text_match"), rs.getString("czech_text"), true) : null,
                    userId, request.requestId().toString());
            if (existing == null) {
                throw duplicateRequest;
            }
            return existing;
        }
        return response(userId, vocabularyId, matches, expectedText, false);
    }

    public static String normalize(String value) {
        return TextRules.normalize(value, Locale.ROOT, false, false);
    }

    private AttemptResponse response(long userId, long vocabularyId, boolean matches,
                                     String expectedText, boolean idempotent) {
        String ofLanguage = """
                 FROM voice_practice_attempts a
                JOIN vocabulary v ON v.id=a.vocabulary_id JOIN lessons l ON l.id=v.lesson_id
                JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                WHERE a.user_id=? AND c.language_id=(SELECT c2.language_id FROM vocabulary v2
                  JOIN lessons l2 ON l2.id=v2.lesson_id JOIN units u2 ON u2.id=l2.unit_id
                  JOIN courses c2 ON c2.id=u2.course_id WHERE v2.id=?)
                """;
        int total = jdbc.queryForObject("SELECT COUNT(*)" + ofLanguage,
                Integer.class, userId, vocabularyId);
        int matching = jdbc.queryForObject("SELECT COUNT(*)" + ofLanguage + " AND a.text_match=TRUE",
                Integer.class, userId, vocabularyId);
        int practicedWords = jdbc.queryForObject("SELECT COUNT(DISTINCT a.vocabulary_id)" + ofLanguage,
                Integer.class, userId, vocabularyId);
        return new AttemptResponse(vocabularyId, matches, fixUtf8(expectedText),
                matching, total, practicedWords, idempotent);
    }

    private String preferredLanguage(long userId) {
        return jdbc.query("""
                SELECT teaching_language FROM user_preferences WHERE user_id=?
                """, rs -> rs.next() ? rs.getString("teaching_language") : "en", userId);
    }

    private boolean hasPremiumAccess(long userId, Authentication authentication) {
        if (authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()))) {
            return true;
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

    private long requireUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authentication required.");
        }
        Long userId = jdbc.query("""
                SELECT id FROM users WHERE email=?
                """, rs -> rs.next() ? rs.getLong("id") : null,
                authentication.getName().toLowerCase(Locale.ROOT));
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Authentication required.");
        }
        return userId;
    }

    private static String fixUtf8(String value) {
        if (value == null || (!value.contains("Ã") && !value.contains("Ä")
                && !value.contains("Â") && !value.contains("â"))) {
            return value;
        }
        String repaired = new String(value.getBytes(StandardCharsets.ISO_8859_1),
                StandardCharsets.UTF_8);
        return repaired.indexOf('\uFFFD') >= 0 ? value : repaired;
    }

    private record PromptTarget(String czechText, boolean preview, long languageId) {
    }
}
