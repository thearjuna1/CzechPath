package com.czechpath.gamification;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import com.czechpath.language.LanguageService;
import com.czechpath.language.LearningLanguage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GamificationService {
    private static final int XP_PER_LEVEL = 100;
    private final JdbcTemplate jdbc;

    private final LanguageService languages;

    public GamificationService(JdbcTemplate jdbc, LanguageService languages) {
        this.jdbc = jdbc;
        this.languages = languages;
    }

    @Transactional
    public boolean awardExerciseCorrect(Long userId, long exerciseId) {
        String key = "EXERCISE_CORRECT:" + userId + ":" + exerciseId;
        long languageId = languages.ofExercise(exerciseId).id();
        boolean awarded = awardXp(userId, languageId, "EXERCISE_CORRECT", exerciseId, 5, key);
        if (awarded) {
            recordActivity(userId, languageId, 5, 1, 0);
            evaluateAchievements(userId);
        }
        return awarded;
    }

    @Transactional
    public boolean awardLessonComplete(Long userId, long lessonId) {
        String key = "LESSON_COMPLETE:" + userId + ":" + lessonId;
        long languageId = languages.ofLesson(lessonId).id();
        boolean awarded = awardXp(userId, languageId, "LESSON_COMPLETE", lessonId, 50, key);
        if (awarded) {
            recordActivity(userId, languageId, 50, 0, 1);
            evaluateAchievements(userId);
        }
        return awarded;
    }

    private boolean awardXp(Long userId, long languageId, String sourceType, long sourceId, int amount,
                            String idempotencyKey) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM xp_transactions WHERE idempotency_key=?",
                Integer.class, idempotencyKey);
        if (exists != null && exists > 0) {
            return false;
        }
        try {
            jdbc.update("""
                    INSERT INTO xp_transactions
                      (user_id,language_id,source_type,source_id,xp_amount,idempotency_key,created_at)
                    VALUES (?,?,?,?,?,?,?)
                    """, userId, languageId, sourceType, sourceId, amount, idempotencyKey,
                    Timestamp.valueOf(LocalDateTime.now()));
            return true;
        } catch (DuplicateKeyException exception) {
            return false;
        }
    }

    private void recordActivity(Long userId, long languageId, int xp, int exercises, int lessons) {
        LocalDate today = todayForUser(userId);
        languages.enrol(userId, languageId);
        recordLanguageStreak(userId, languageId, today);
        jdbc.update("""
                INSERT INTO learning_activity_daily
                  (user_id,activity_date,xp_earned,exercises_completed,lessons_completed)
                VALUES (?,?,?,?,?)
                ON DUPLICATE KEY UPDATE xp_earned=xp_earned+VALUES(xp_earned),
                  exercises_completed=exercises_completed+VALUES(exercises_completed),
                  lessons_completed=lessons_completed+VALUES(lessons_completed)
                """, userId, java.sql.Date.valueOf(today), xp, exercises, lessons);

        jdbc.update("""
                INSERT INTO streak_states
                  (user_id,current_streak,longest_streak,last_activity_date,updated_at)
                VALUES (?,0,0,NULL,?)
                ON DUPLICATE KEY UPDATE current_streak=current_streak
                """, userId, Timestamp.valueOf(LocalDateTime.now()));

        LocalDate last = jdbc.query("""
                SELECT last_activity_date FROM streak_states WHERE user_id=?
                """, rs -> rs.next() && rs.getDate("last_activity_date") != null
                        ? rs.getDate("last_activity_date").toLocalDate() : null, userId);
        int current = jdbc.queryForObject(
                "SELECT current_streak FROM streak_states WHERE user_id=?", Integer.class, userId);
        int longest = jdbc.queryForObject(
                "SELECT longest_streak FROM streak_states WHERE user_id=?", Integer.class, userId);
        int next = calculateStreak(last, today, current);
        int nextLongest = Math.max(longest, next);
        jdbc.update("""
                UPDATE streak_states
                SET current_streak=?, longest_streak=?, last_activity_date=?, updated_at=?
                WHERE user_id=?
                """, next, nextLongest, java.sql.Date.valueOf(today),
                Timestamp.valueOf(LocalDateTime.now()), userId);
    }

    private record Streak(int current, int longest, LocalDate last) {
    }

    /** Each language keeps its own streak alongside the overall one. */
    private void recordLanguageStreak(Long userId, long languageId, LocalDate today) {
        Streak old = jdbc.query("""
                SELECT current_streak,longest_streak,last_activity_date FROM streak_language
                WHERE user_id=? AND language_id=?
                """, rs -> rs.next() ? new Streak(rs.getInt(1), rs.getInt(2),
                        rs.getDate(3) == null ? null : rs.getDate(3).toLocalDate())
                        : new Streak(0, 0, null), userId, languageId);
        int next = calculateStreak(old.last(), today, old.current());
        jdbc.update("""
                INSERT INTO streak_language
                  (user_id,language_id,current_streak,longest_streak,last_activity_date)
                VALUES (?,?,?,?,?)
                ON DUPLICATE KEY UPDATE current_streak=VALUES(current_streak),
                  longest_streak=VALUES(longest_streak),last_activity_date=VALUES(last_activity_date)
                """, userId, languageId, next, Math.max(old.longest(), next), java.sql.Date.valueOf(today));
    }

    private LocalDate todayForUser(Long userId) {
        String timezone = jdbc.query("""
                SELECT timezone FROM user_profiles WHERE user_id=?
                """, rs -> rs.next() ? rs.getString("timezone") : "UTC", userId);
        try {
            return LocalDate.now(ZoneId.of(timezone == null || timezone.isBlank()
                    ? "UTC" : timezone));
        } catch (RuntimeException exception) {
            return LocalDate.now(ZoneId.of("UTC"));
        }
    }

    public static int calculateStreak(LocalDate lastActivity, LocalDate today,
                                      int currentStreak) {
        if (today.equals(lastActivity)) {
            return currentStreak;
        }
        if (lastActivity != null && today.minusDays(1).equals(lastActivity)) {
            return currentStreak + 1;
        }
        return 1;
    }

    /** Share of all submitted attempts that were correct, 0-100. */
    public static int calculateAccuracy(int correctAttempts, int totalAttempts) {
        return totalAttempts <= 0 ? 0 : (int) Math.round(100.0 * correctAttempts / totalAttempts);
    }

    public static int calculateLevel(int totalXp) {
        if (totalXp < 0) {
            return 1;
        }
        return totalXp / XP_PER_LEVEL + 1;
    }

    private void evaluateAchievements(Long userId) {
        Integer totalXp = jdbc.queryForObject(
                "SELECT COALESCE(SUM(xp_amount),0) FROM xp_transactions WHERE user_id=?",
                Integer.class, userId);
        unlockIf(userId, "FIRST_100_XP", totalXp != null && totalXp >= 100);
        Integer completedLessons = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lesson_progress WHERE user_id=? AND status='COMPLETED'",
                Integer.class, userId);
        unlockIf(userId, "FIRST_LESSON", completedLessons != null && completedLessons >= 1);

        Integer longest = jdbc.queryForObject(
                "SELECT longest_streak FROM streak_states WHERE user_id=?", Integer.class, userId);
        unlockIf(userId, "STREAK_7", longest != null && longest >= 7);
        unlockIf(userId, "STREAK_30", longest != null && longest >= 30);

        unlockTypeCount(userId, "VOCABULARY_EXPLORER", "VOCABULARY_RECALL", 10);
        unlockTypeCount(userId, "GRAMMAR_MASTER", "GRAMMAR_CORRECTION", 10);
        unlockTypeCount(userId, "LISTENING_CHAMPION", "LISTENING_COMPREHENSION", 10);
        unlockTypeCount(userId, "SPEAKING_STARTER", "SPEAKING", 5);

        for (String code : List.of("A1", "A2", "B1", "B2")) {
            // A level is complete when every published lesson of it is done in any one language.
            List<Integer> finished = jdbc.queryForList("""
                    SELECT 1 FROM lessons l
                    JOIN units u ON u.id=l.unit_id
                    JOIN courses c ON c.id=u.course_id
                    LEFT JOIN lesson_progress lp
                      ON lp.lesson_id=l.id AND lp.user_id=? AND lp.status='COMPLETED'
                    WHERE c.cefr_code=? AND l.published=TRUE AND c.published=TRUE
                    GROUP BY c.language_id
                    HAVING COUNT(*)=COUNT(lp.lesson_id)
                    """, Integer.class, userId, code);
            unlockIf(userId, code + "_COMPLETED", !finished.isEmpty());
        }
    }

    private void unlockTypeCount(Long userId, String achievementCode,
                                 String exerciseType, int required) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT ea.exercise_id)
                FROM exercise_attempts ea
                JOIN lesson_exercises e ON e.id=ea.exercise_id
                WHERE ea.user_id=? AND ea.is_correct=TRUE AND e.exercise_type=?
                """, Integer.class, userId, exerciseType);
        unlockIf(userId, achievementCode, count != null && count >= required);
    }

    private void unlockIf(Long userId, String code, boolean condition) {
        if (!condition) {
            return;
        }
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM user_achievements
                WHERE user_id=? AND achievement_code=?
                """, Integer.class, userId, code);
        if (exists != null && exists > 0) {
            return;
        }
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        jdbc.update("""
                INSERT INTO user_achievements (user_id,achievement_code,unlocked_at)
                VALUES (?,?,?)
                """, userId, code, now);
        String[] achievement = jdbc.query("""
                SELECT name,name_hi FROM achievements WHERE code=?
                """, rs -> rs.next()
                        ? new String[]{rs.getString("name"), rs.getString("name_hi")}
                        : new String[]{code, code}, code);
        jdbc.update("""
                INSERT INTO notifications
                  (user_id,notification_type,title,message,is_read,created_at)
                VALUES (?, 'ACHIEVEMENT', ?, ?, FALSE, ?)
                """, userId, achievement[0], "You unlocked " + achievement[0] + ".", now);
    }

    public GamificationSnapshot snapshot(Authentication authentication, String target) {
        Long userId = requireUser(authentication);
        LearningLanguage selected = languages.resolve(authentication, target);
        jdbc.update("""
                INSERT INTO leaderboard_privacy (user_id,participate,display_name_mode)
                VALUES (?,TRUE,'DISPLAY_NAME')
                ON DUPLICATE KEY UPDATE user_id=VALUES(user_id)
                """, userId);
        Integer totalXp = jdbc.queryForObject(
                "SELECT COALESCE(SUM(xp_amount),0) FROM xp_transactions WHERE user_id=?",
                Integer.class, userId);
        totalXp = totalXp == null ? 0 : totalXp;
        int level = calculateLevel(totalXp);
        int xpIntoLevel = totalXp % XP_PER_LEVEL;
        int levelProgress = (int) Math.round(100.0 * xpIntoLevel / XP_PER_LEVEL);

        int currentStreak = jdbc.query("""
                SELECT current_streak FROM streak_states WHERE user_id=?
                """, rs -> rs.next() ? rs.getInt("current_streak") : 0, userId);
        int longestStreak = jdbc.query("""
                SELECT longest_streak FROM streak_states WHERE user_id=?
                """, rs -> rs.next() ? rs.getInt("longest_streak") : 0, userId);
        int dailyGoal = jdbc.queryForObject(
                "SELECT daily_xp_goal FROM user_preferences WHERE user_id=?", Integer.class, userId);

        LocalDate today = todayForUser(userId);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Integer weeklyXp = jdbc.queryForObject("""
                SELECT COALESCE(SUM(xp_earned),0) FROM learning_activity_daily
                WHERE user_id=? AND activity_date>=? AND activity_date<=?
                """, Integer.class, userId, java.sql.Date.valueOf(monday),
                java.sql.Date.valueOf(today));
        weeklyXp = weeklyXp == null ? 0 : weeklyXp;

        Integer lessons = jdbc.queryForObject(
                "SELECT COUNT(*) FROM lesson_progress WHERE user_id=? AND status='COMPLETED'",
                Integer.class, userId);
        Integer exercises = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT exercise_id) FROM exercise_attempts "
                        + "WHERE user_id=? AND is_correct=TRUE",
                Integer.class, userId);
        int accuracy = jdbc.query("""
                SELECT COALESCE(SUM(is_correct),0) correct_count, COUNT(*) total_count
                FROM exercise_attempts WHERE user_id=?
                """, rs -> rs.next()
                        ? calculateAccuracy(rs.getInt("correct_count"), rs.getInt("total_count")) : 0,
                userId);

        List<CefrProgressDto> cefr = jdbc.query("""
                SELECT c.cefr_code code,COUNT(*) total,COUNT(lp.lesson_id) done
                FROM lessons l
                JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                JOIN cefr_levels v ON v.code=c.cefr_code
                LEFT JOIN lesson_progress lp
                  ON lp.lesson_id=l.id AND lp.user_id=? AND lp.status='COMPLETED'
                WHERE c.language_id=? AND l.published=TRUE AND c.published=TRUE
                GROUP BY c.cefr_code,v.sort_order ORDER BY v.sort_order
                """, (rs, row) -> new CefrProgressDto(rs.getString("code"), rs.getInt("done"),
                rs.getInt("total"), (int) Math.round(100.0 * rs.getInt("done") / rs.getInt("total"))),
                userId, selected.id());

        String language = jdbc.query("""
                SELECT teaching_language FROM user_preferences WHERE user_id=?
                """, rs -> rs.next() ? rs.getString("teaching_language") : "en", userId);
        List<AchievementDto> achievements = jdbc.query("""
                SELECT a.code,a.name,a.name_hi,a.description,a.description_hi,a.icon,
                       ua.unlocked_at
                FROM achievements a
                LEFT JOIN user_achievements ua
                  ON ua.achievement_code=a.code AND ua.user_id=?
                ORDER BY a.code
                """, (rs, row) -> new AchievementDto(
                rs.getString("code"),
                "hi".equals(language) ? rs.getString("name_hi") : rs.getString("name"),
                "hi".equals(language) ? rs.getString("description_hi") : rs.getString("description"),
                rs.getString("icon"), rs.getTimestamp("unlocked_at") != null,
                rs.getTimestamp("unlocked_at") == null ? null
                        : rs.getTimestamp("unlocked_at").toInstant().toString()), userId);

        List<NotificationDto> notificationList = notifications(authentication);
        Integer unread = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE user_id=? AND is_read=FALSE",
                Integer.class, userId);

        List<WeeklyActivityDto> weekly = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate date = monday.plusDays(i);
            if (date.isAfter(today)) {
                break;
            }
            WeeklyActivityDto row = jdbc.query("""
                    SELECT xp_earned,exercises_completed,lessons_completed
                    FROM learning_activity_daily WHERE user_id=? AND activity_date=?
                    """, rs -> rs.next() ? new WeeklyActivityDto(
                    date.toString(), rs.getInt("xp_earned"),
                    rs.getInt("exercises_completed"), rs.getInt("lessons_completed"))
                    : new WeeklyActivityDto(date.toString(), 0, 0, 0),
                    userId, java.sql.Date.valueOf(date));
            weekly.add(row);
        }

        return new GamificationSnapshot(totalXp, level, xpIntoLevel, XP_PER_LEVEL,
                levelProgress, currentStreak, longestStreak,
                dailyGoal, dailyGoal * 7, weeklyXp,
                lessons == null ? 0 : lessons, exercises == null ? 0 : exercises,
                accuracy, cefr, achievements, notificationList,
                unread == null ? 0 : unread, weekly, selected.code(), languageProgress(userId));
    }

    /** One line per language the learner studies. Totals above cover all of them together. */
    private List<LanguageProgressDto> languageProgress(Long userId) {
        return jdbc.query("""
                SELECT g.code,g.name,g.native_name,
                  (SELECT COALESCE(SUM(x.xp_amount),0) FROM xp_transactions x
                    WHERE x.user_id=ul.user_id AND x.language_id=g.id) xp,
                  COALESCE(s.current_streak,0) current_streak,COALESCE(s.longest_streak,0) longest_streak,
                  (SELECT COUNT(*) FROM lesson_progress p JOIN lessons l ON l.id=p.lesson_id
                    JOIN units u ON u.id=l.unit_id JOIN courses c ON c.id=u.course_id
                    WHERE p.user_id=ul.user_id AND p.status='COMPLETED' AND c.language_id=g.id) lessons
                FROM user_languages ul
                JOIN languages g ON g.id=ul.language_id
                LEFT JOIN streak_language s ON s.user_id=ul.user_id AND s.language_id=g.id
                WHERE ul.user_id=? AND g.published=TRUE
                ORDER BY g.sort_order,g.id
                """, (rs, row) -> new LanguageProgressDto(rs.getString("code"), rs.getString("name"),
                rs.getString("native_name"), rs.getInt("xp"), rs.getInt("current_streak"),
                rs.getInt("longest_streak"), rs.getInt("lessons")), userId);
    }

    public LeaderboardResponse leaderboard(Authentication authentication) {
        Long currentUserId = requireUser(authentication);
        LocalDate today = todayForUser(currentUserId);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<LeaderboardEntry> entries = jdbc.query("""
                SELECT u.id,u.display_name,p.participate,p.display_name_mode,
                       COALESCE(SUM(x.xp_amount),0) weekly_xp
                FROM users u
                JOIN leaderboard_privacy p ON p.user_id=u.id
                LEFT JOIN xp_transactions x ON x.user_id=u.id
                  AND x.created_at>=? AND x.created_at<?
                WHERE p.participate=TRUE
                GROUP BY u.id,u.display_name,p.participate,p.display_name_mode
                HAVING weekly_xp>0
                ORDER BY weekly_xp DESC,u.id ASC
                LIMIT 100
                """, (rs, row) -> new LeaderboardEntry(0, rs.getLong("id"),
                "ANON".equals(rs.getString("display_name_mode"))
                        ? "Learner #" + rs.getLong("id")
                        : rs.getString("display_name"),
                rs.getInt("weekly_xp"), rs.getLong("id") == currentUserId),
                Timestamp.valueOf(monday.atStartOfDay()),
                Timestamp.valueOf(today.plusDays(1).atStartOfDay()));
        List<LeaderboardEntry> ranked = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            ranked.add(new LeaderboardEntry(i + 1, entry.userId(),
                    entry.displayName(), entry.weeklyXp(), entry.isCurrentUser()));
        }
        return new LeaderboardResponse(monday.toString(), ranked);
    }

    @Transactional
    public void updatePrivacy(Authentication authentication, PrivacyUpdateRequest request) {
        Long userId = requireUser(authentication);
        String mode = "ANON".equalsIgnoreCase(request.displayNameMode()) ? "ANON" : "DISPLAY_NAME";
        jdbc.update("""
                INSERT INTO leaderboard_privacy (user_id,participate,display_name_mode)
                VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE participate=VALUES(participate),
                  display_name_mode=VALUES(display_name_mode)
                """, userId, request.participate(), mode);
    }

    private static final String NOTIFICATION_SELECT = """
            SELECT n.id,n.notification_type,n.is_read,n.created_at,
                   IF(p.teaching_language='hi' AND a.code IS NOT NULL, a.name_hi, n.title) title,
                   IF(p.teaching_language='hi' AND a.code IS NOT NULL,
                      CONCAT('आपने ', a.name_hi, ' हासिल किया।'), n.message) message
            FROM notifications n
            LEFT JOIN achievements a ON a.name=n.title AND n.notification_type='ACHIEVEMENT'
            LEFT JOIN user_preferences p ON p.user_id=n.user_id
            """;

    private static NotificationDto notificationRow(java.sql.ResultSet rs)
            throws java.sql.SQLException {
        return new NotificationDto(rs.getLong("id"), rs.getString("notification_type"),
                rs.getString("title"), rs.getString("message"), rs.getBoolean("is_read"),
                rs.getTimestamp("created_at").toInstant().toString());
    }

    public List<NotificationDto> notifications(Authentication authentication) {
        Long userId = requireUser(authentication);
        return jdbc.query(NOTIFICATION_SELECT
                        + " WHERE n.user_id=? ORDER BY n.created_at DESC LIMIT 50",
                (rs, row) -> notificationRow(rs), userId);
    }

    @Transactional
    public NotificationDto markNotificationRead(Authentication authentication, long id) {
        Long userId = requireUser(authentication);
        jdbc.update("""
                UPDATE notifications SET is_read=TRUE,read_at=?
                WHERE id=? AND user_id=? AND is_read=FALSE
                """, Timestamp.valueOf(LocalDateTime.now()), id, userId);
        return jdbc.query(NOTIFICATION_SELECT + " WHERE n.id=? AND n.user_id=?",
                rs -> rs.next() ? notificationRow(rs) : null, id, userId);
    }

    private Long requireUser(Authentication authentication) {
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
}
