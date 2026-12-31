package com.czechpath.flashcards;

import com.czechpath.flashcards.FlashcardDtos.Flashcard;
import com.czechpath.flashcards.FlashcardDtos.FlashcardStats;
import com.czechpath.flashcards.FlashcardDtos.ReviewRequest;
import com.czechpath.flashcards.FlashcardDtos.ReviewResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import com.czechpath.language.LanguageService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class FlashcardService {
    private final JdbcTemplate jdbc;

    private final LanguageService languages;

    /** Set while the site is free: every signed-in learner can open every lesson. */
    @org.springframework.beans.factory.annotation.Value("${czechpath.all-lessons-free:false}")
    private boolean allLessonsFree;

    public FlashcardService(JdbcTemplate jdbc, LanguageService languages) {
        this.jdbc = jdbc;
        this.languages = languages;
    }

    /** SQL condition and ordering for each revision view. Values are fixed here, never user text. */
    private static final Map<String, String[]> VIEWS = Map.of(
            "due", new String[]{"(fp.user_id IS NULL OR fp.due_at<=?)",
                    "(fp.user_id IS NULL) DESC,fp.due_at,v.id"},
            "difficult", new String[]{"fp.ease_factor<2.40 AND ? IS NOT NULL", "fp.ease_factor,v.id"},
            "forgotten", new String[]{"""
                    (SELECT r.quality FROM flashcard_reviews r
                     WHERE r.user_id=fp.user_id AND r.vocabulary_id=fp.vocabulary_id
                     ORDER BY r.id DESC LIMIT 1) < 3 AND ? IS NOT NULL""", "fp.last_reviewed_at DESC,v.id"},
            "mastered", new String[]{"fp.repetitions>=2 AND fp.interval_days>=21 AND ? IS NOT NULL",
                    "fp.interval_days DESC,v.id"},
            "recent", new String[]{"fp.last_reviewed_at>=DATE_SUB(?, INTERVAL 7 DAY)",
                    "fp.last_reviewed_at DESC,v.id"});

    /** {@code target} is the language being learned; {@code language} the one explanations are in. */
    public List<Flashcard> cards(Authentication authentication, int limit, String language,
                                 String view, String target) {
        String[] filter = VIEWS.get(view);
        if (filter == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown revision view.");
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
        Timestamp now = Timestamp.valueOf(utcNow());
        return jdbc.query("""
                SELECT v.id,v.czech_text,v.pronunciation,v.czech_example,
                       vt.primary_text,vt.secondary_text,lt.title,
                       COALESCE(fp.repetitions,0) repetitions,
                       COALESCE(fp.interval_days,0) interval_days,
                       COALESCE(fp.ease_factor,2.50) ease_factor,fp.due_at
                FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE AND c.language_id=?
                JOIN vocabulary_translations vt
                  ON vt.vocabulary_id=v.id AND vt.language_code=?
                JOIN lesson_translations lt
                  ON lt.lesson_id=l.id AND lt.language_code=?
                LEFT JOIN flashcard_progress fp
                  ON fp.user_id=? AND fp.vocabulary_id=v.id
                WHERE (l.is_preview=TRUE OR ?=TRUE OR EXISTS (
                    SELECT 1 FROM access_entitlements ae
                    WHERE ae.user_id=? AND ae.revoked_at IS NULL
                ))
                  AND %s
                ORDER BY %s
                LIMIT ?
                """.formatted(filter[0], filter[1]), (rs, row) -> new Flashcard(
                rs.getLong("id"), fixUtf8(rs.getString("czech_text")),
                rs.getString("pronunciation"), fixUtf8(rs.getString("czech_example")),
                fixUtf8(rs.getString("primary_text")), fixUtf8(rs.getString("secondary_text")),
                fixUtf8(rs.getString("title")), rs.getInt("repetitions"),
                rs.getInt("interval_days"), rs.getBigDecimal("ease_factor").doubleValue(),
                rs.getTimestamp("due_at") == null ? null : isoUtc(rs.getTimestamp("due_at"))),
                learning, teachingLanguage, teachingLanguage, userId, premiumAccess, userId, now, limit);
    }

    private int countView(long userId, long learning, boolean premiumAccess, String view) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM flashcard_progress fp
                JOIN vocabulary v ON v.id=fp.vocabulary_id
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE AND c.language_id=?
                WHERE fp.user_id=? AND (l.is_preview=TRUE OR ?=TRUE) AND %s
                """.formatted(VIEWS.get(view)[0]), Integer.class,
                learning, userId, premiumAccess, Timestamp.valueOf(utcNow()));
    }

    public FlashcardStats stats(Authentication authentication, String target) {
        long userId = requireUser(authentication);
        long learning = languages.resolve(authentication, target).id();
        boolean premiumAccess = hasPremiumAccess(userId, authentication);
        LocalDateTime todayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay();
        LocalDateTime tomorrowStart = todayStart.plusDays(1);
        return jdbc.query("""
                SELECT COUNT(v.id) total_cards,
                       COALESCE(SUM(fp.user_id IS NULL),0) new_cards,
                       COALESCE(SUM(fp.user_id IS NOT NULL AND fp.due_at<=?),0) due_cards,
                       COALESCE(SUM(fp.repetitions>=2 AND fp.interval_days>=21),0) mastered_cards,
                       (SELECT COUNT(*) FROM flashcard_reviews r
                        JOIN vocabulary rv ON rv.id=r.vocabulary_id
                        JOIN lessons rl ON rl.id=rv.lesson_id AND rl.published=TRUE
                        JOIN units ru ON ru.id=rl.unit_id AND ru.published=TRUE
                        JOIN courses rc ON rc.id=ru.course_id AND rc.published=TRUE AND rc.language_id={language}
                        WHERE r.user_id=? AND
                          (rl.is_preview=TRUE OR ?=TRUE OR EXISTS (
                            SELECT 1 FROM access_entitlements ae
                            WHERE ae.user_id=? AND ae.revoked_at IS NULL
                          ))) total_reviews,
                       (SELECT COUNT(*) FROM flashcard_reviews r
                        JOIN vocabulary rv ON rv.id=r.vocabulary_id
                        JOIN lessons rl ON rl.id=rv.lesson_id AND rl.published=TRUE
                        JOIN units ru ON ru.id=rl.unit_id AND ru.published=TRUE
                        JOIN courses rc ON rc.id=ru.course_id AND rc.published=TRUE AND rc.language_id={language}
                        WHERE r.user_id=? AND r.reviewed_at>=? AND r.reviewed_at<? AND
                          (rl.is_preview=TRUE OR ?=TRUE OR EXISTS (
                            SELECT 1 FROM access_entitlements ae
                            WHERE ae.user_id=? AND ae.revoked_at IS NULL
                          ))) reviews_today
                FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id AND l.published=TRUE
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE AND c.language_id={language}
                LEFT JOIN flashcard_progress fp ON fp.user_id=? AND fp.vocabulary_id=v.id
                WHERE l.is_preview=TRUE OR ?=TRUE OR EXISTS (
                    SELECT 1 FROM access_entitlements ae
                    WHERE ae.user_id=? AND ae.revoked_at IS NULL
                )
                """.replace("{language}", Long.toString(learning)), rs -> {
            if (!rs.next()) {
                return new FlashcardStats(0, 0, 0, 0, 0, 0, 0);
            }
            return new FlashcardStats(rs.getInt("due_cards"), rs.getInt("new_cards"),
                    rs.getInt("mastered_cards"), rs.getInt("reviews_today"),
                    rs.getInt("total_reviews"),
                    countView(userId, learning, premiumAccess, "difficult"),
                    countView(userId, learning, premiumAccess, "forgotten"));
        }, Timestamp.valueOf(utcNow()), userId, premiumAccess, userId,
                userId, Timestamp.valueOf(todayStart), Timestamp.valueOf(tomorrowStart),
                premiumAccess, userId, userId, premiumAccess, userId);
    }

    @Transactional
    public ReviewResponse review(Authentication authentication, long vocabularyId,
                                 ReviewRequest request) {
        long userId = requireUser(authentication);
        CardAccess access = jdbc.query("""
                SELECT l.is_preview FROM vocabulary v
                JOIN lessons l ON l.id=v.lesson_id
                JOIN units u ON u.id=l.unit_id AND u.published=TRUE
                JOIN courses c ON c.id=u.course_id AND c.published=TRUE
                JOIN languages g ON g.id=c.language_id AND (g.published=TRUE OR ?)
                WHERE v.id=? AND l.published=TRUE
                """, rs -> rs.next() ? new CardAccess(rs.getBoolean("is_preview")) : null,
                LanguageService.isAdmin(authentication), vocabularyId);
        if (access == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Flashcard not found.");
        }
        if (!access.preview() && !hasPremiumAccess(userId, authentication)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This flashcard requires lifetime access.");
        }

        LocalDateTime now = utcNow();
        jdbc.update("""
                INSERT INTO flashcard_progress
                  (user_id,vocabulary_id,repetitions,interval_days,ease_factor,updated_at)
                VALUES (?,?,0,0,2.50,?)
                ON DUPLICATE KEY UPDATE user_id=VALUES(user_id)
                """, userId, vocabularyId, Timestamp.valueOf(now));
        Schedule previous = jdbc.query("""
                SELECT repetitions,interval_days,ease_factor,due_at
                FROM flashcard_progress
                WHERE user_id=? AND vocabulary_id=? FOR UPDATE
                """, rs -> rs.next() ? new Schedule(rs.getInt("repetitions"),
                rs.getInt("interval_days"), rs.getBigDecimal("ease_factor"),
                rs.getTimestamp("due_at") == null ? null
                        : rs.getTimestamp("due_at").toLocalDateTime()) : null,
                userId, vocabularyId);
        if (previous == null) {
            throw new IllegalStateException("Flashcard progress row was not created.");
        }
        ReviewResponse prior = jdbc.query("""
                SELECT vocabulary_id,quality,repetitions,interval_days,ease_factor,due_at
                FROM flashcard_reviews WHERE user_id=? AND request_id=? FOR UPDATE
                """, rs -> rs.next() ? new ReviewResponse(
                rs.getLong("vocabulary_id"), rs.getInt("quality"), rs.getInt("repetitions"),
                rs.getInt("interval_days"), rs.getBigDecimal("ease_factor").doubleValue(),
                isoUtc(rs.getTimestamp("due_at")), true) : null,
                userId, request.requestId().toString());
        if (prior != null) {
            return prior;
        }
        if (previous.dueAt() != null && previous.dueAt().isAfter(now)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This flashcard is not due for review yet.");
        }
        Schedule next = schedule(previous.repetitions(), previous.intervalDays(),
                previous.easeFactor(), request.quality(), now);

        try {
            jdbc.update("""
                    INSERT INTO flashcard_reviews
                      (user_id,vocabulary_id,request_id,quality,repetitions,interval_days,
                       ease_factor,due_at,reviewed_at)
                    VALUES (?,?,?,?,?,?,?,?,?)
                    """, userId, vocabularyId, request.requestId().toString(), request.quality(),
                    next.repetitions(), next.intervalDays(), next.easeFactor(),
                    Timestamp.valueOf(next.dueAt()), Timestamp.valueOf(now));
        } catch (DuplicateKeyException duplicateRequest) {
            ReviewResponse existing = jdbc.query("""
                    SELECT vocabulary_id,quality,repetitions,interval_days,ease_factor,due_at
                    FROM flashcard_reviews WHERE user_id=? AND request_id=?
                    """, rs -> rs.next() ? new ReviewResponse(
                    rs.getLong("vocabulary_id"), rs.getInt("quality"), rs.getInt("repetitions"),
                    rs.getInt("interval_days"), rs.getBigDecimal("ease_factor").doubleValue(),
                    isoUtc(rs.getTimestamp("due_at")), true) : null,
                    userId, request.requestId().toString());
            if (existing == null) {
                throw duplicateRequest;
            }
            return existing;
        }

        jdbc.update("""
                UPDATE flashcard_progress
                SET repetitions=?,interval_days=?,ease_factor=?,due_at=?,
                    last_reviewed_at=?,updated_at=?
                WHERE user_id=? AND vocabulary_id=?
                """, next.repetitions(), next.intervalDays(), next.easeFactor(),
                Timestamp.valueOf(next.dueAt()), Timestamp.valueOf(now),
                Timestamp.valueOf(now), userId, vocabularyId);
        return new ReviewResponse(vocabularyId, request.quality(), next.repetitions(),
                next.intervalDays(), next.easeFactor().doubleValue(),
                next.dueAt().toInstant(ZoneOffset.UTC).toString(), false);
    }

    public static Schedule schedule(int repetitions, int intervalDays, BigDecimal easeFactor,
                                    int quality, LocalDateTime reviewedAt) {
        if (repetitions < 0 || intervalDays < 0 || easeFactor == null
                || easeFactor.compareTo(new BigDecimal("1.30")) < 0
                || quality < 0 || quality > 5 || reviewedAt == null) {
            throw new IllegalArgumentException("Invalid SM-2 review state.");
        }
        int nextRepetitions;
        int nextInterval;
        if (quality < 3) {
            nextRepetitions = 0;
            nextInterval = 1;
        } else {
            nextRepetitions = repetitions + 1;
            nextInterval = switch (nextRepetitions) {
                case 1 -> 1;
                case 2 -> 6;
                default -> Math.max(1, (int) Math.round(intervalDays * easeFactor.doubleValue()));
            };
        }
        int difference = 5 - quality;
        BigDecimal adjustment = BigDecimal.valueOf(
                0.1 - difference * (0.08 + difference * 0.02));
        BigDecimal nextEase = easeFactor.add(adjustment)
                .max(new BigDecimal("1.30"))
                .setScale(2, RoundingMode.HALF_UP);
        return new Schedule(nextRepetitions, nextInterval, nextEase,
                reviewedAt.plusDays(nextInterval));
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

    private static LocalDateTime utcNow() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    private static String fixUtf8(String value) {
        if (value == null || (!value.contains("Ã") && !value.contains("Ä")
                && !value.contains("Â") && !value.contains("â"))) {
            return value;
        }
        String repaired = new String(value.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1),
                java.nio.charset.StandardCharsets.UTF_8);
        return repaired.indexOf('\uFFFD') >= 0 ? value : repaired;
    }

    private static String isoUtc(Timestamp timestamp) {
        return timestamp.toLocalDateTime().toInstant(ZoneOffset.UTC).toString();
    }

    private record CardAccess(boolean preview) {
    }

    public record Schedule(int repetitions, int intervalDays, BigDecimal easeFactor,
                           LocalDateTime dueAt) {
    }
}
