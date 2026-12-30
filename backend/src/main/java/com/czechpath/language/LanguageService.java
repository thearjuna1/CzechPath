package com.czechpath.language;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Which languages exist, which one a learner is studying, and who may see unpublished ones. */
@Service
public class LanguageService {
    private static final String SELECT = """
            SELECT g.id,g.code,g.name,g.native_name,g.flag,g.script,g.text_direction,g.speech_locale,
                   g.speech_rate,g.pronunciation_system,g.word_separation,g.published,g.sort_order
            FROM languages g
            """;

    private final JdbcTemplate jdbc;

    public LanguageService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<LearningLanguage> all(boolean publishedOnly) {
        return jdbc.query(SELECT + (publishedOnly ? " WHERE g.published=TRUE" : "")
                + " ORDER BY g.sort_order,g.id", (rs, row) -> map(rs));
    }

    public LearningLanguage byCode(String code) {
        return jdbc.query(SELECT + " WHERE g.code=?", (rs, row) -> map(rs), code).stream().findFirst()
                .orElseThrow(LanguageService::notFound);
    }

    public LearningLanguage byId(long id) {
        return jdbc.query(SELECT + " WHERE g.id=?", (rs, row) -> map(rs), id).stream().findFirst()
                .orElseThrow(LanguageService::notFound);
    }

    public LearningLanguage ofLesson(long lessonId) {
        return jdbc.query(SELECT + """
                 JOIN courses c ON c.language_id=g.id JOIN units u ON u.course_id=c.id
                 JOIN lessons l ON l.unit_id=u.id WHERE l.id=?
                """, (rs, row) -> map(rs), lessonId).stream().findFirst().orElseThrow(LanguageService::notFound);
    }

    public LearningLanguage ofExercise(long exerciseId) {
        Long lessonId = jdbc.query("SELECT lesson_id FROM lesson_exercises WHERE id=?",
                rs -> rs.next() ? rs.getLong(1) : null, exerciseId);
        if (lessonId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This exercise was not found.");
        }
        return ofLesson(lessonId);
    }

    /**
     * The language a request is about: the one asked for, otherwise the learner's current one, otherwise
     * Czech. Unpublished languages exist only for administrators.
     */
    public LearningLanguage resolve(Authentication authentication, String requestedCode) {
        boolean admin = isAdmin(authentication);
        if (requestedCode != null && !requestedCode.isBlank()) {
            LearningLanguage language = byCode(requestedCode.toLowerCase(Locale.ROOT));
            if (!language.published() && !admin) {
                throw notFound();
            }
            return language;
        }
        Long userId = userIdOrNull(authentication);
        if (userId != null) {
            Long current = jdbc.query("SELECT current_language_id FROM user_preferences WHERE user_id=?",
                    rs -> rs.next() ? rs.getObject(1, Long.class) : null, userId);
            if (current != null) {
                LearningLanguage language = byId(current);
                if (language.published() || admin) {
                    return language;
                }
            }
        }
        return byCode(LearningLanguage.DEFAULT_CODE);
    }

    public List<String> enrolledCodes(long userId) {
        return jdbc.queryForList("""
                SELECT g.code FROM user_languages ul JOIN languages g ON g.id=ul.language_id
                WHERE ul.user_id=? AND g.published=TRUE ORDER BY g.sort_order,g.id
                """, String.class, userId);
    }

    @Transactional
    public void enrol(long userId, long languageId) {
        jdbc.update("""
                INSERT INTO user_languages (user_id,language_id,enrolled_at) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE user_id=user_id
                """, userId, languageId, Timestamp.valueOf(LocalDateTime.now(ZoneOffset.UTC)));
    }

    /** Switching to a language also enrols in it. Progress in other languages is left as it was. */
    @Transactional
    public LearningLanguage switchTo(Authentication authentication, String code) {
        Long userId = requireUser(authentication);
        LearningLanguage language = resolve(authentication, Objects.requireNonNull(code));
        enrol(userId, language.id());
        jdbc.update("UPDATE user_preferences SET current_language_id=? WHERE user_id=?", language.id(), userId);
        return language;
    }

    public Long requireUser(Authentication authentication) {
        Long userId = userIdOrNull(authentication);
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        return userId;
    }

    private Long userIdOrNull(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getName())) {
            return null;
        }
        return jdbc.query("SELECT id FROM users WHERE email=?", rs -> rs.next() ? rs.getLong(1) : null,
                authentication.getName().toLowerCase(Locale.ROOT));
    }

    public static boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "This language is not available.");
    }

    private LearningLanguage map(ResultSet rs) throws SQLException {
        long id = rs.getLong("id");
        List<String> levels = jdbc.queryForList("""
                SELECT l.cefr_code FROM language_levels l JOIN cefr_levels c ON c.code=l.cefr_code
                WHERE l.language_id=? ORDER BY c.sort_order
                """, String.class, id);
        return new LearningLanguage(id, rs.getString("code"), rs.getString("name"), rs.getString("native_name"),
                rs.getString("flag"), rs.getString("script"), rs.getString("text_direction"),
                rs.getString("speech_locale"), rs.getBigDecimal("speech_rate"),
                rs.getString("pronunciation_system"), rs.getString("word_separation"),
                rs.getBoolean("published"), rs.getInt("sort_order"), levels);
    }
}
