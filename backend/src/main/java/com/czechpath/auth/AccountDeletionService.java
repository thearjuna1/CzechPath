package com.czechpath.auth;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Lets learners erase their own account. Payment records are kept, without personal details. */
@Service
public class AccountDeletionService {
    private static final List<String> PERSONAL_TABLES = List.of(
            "access_entitlements", "email_verification_tokens", "exercise_attempts", "flashcard_progress",
            "flashcard_reviews", "leaderboard_privacy", "learning_activity_daily", "lesson_progress",
            "notifications", "password_reset_tokens", "streak_language", "streak_states", "tutor_conversations",
            "tutor_usage", "user_achievements", "user_languages", "user_preferences", "user_profiles", "user_roles",
            "voice_practice_attempts", "xp_transactions");

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwords;
    private final AvatarStorageService avatars;

    public AccountDeletionService(JdbcTemplate jdbc, PasswordEncoder passwords, AvatarStorageService avatars) {
        this.jdbc = jdbc;
        this.passwords = passwords;
        this.avatars = avatars;
    }

    @Transactional
    public void delete(String email, String password) {
        Map<String, Object> user = jdbc.queryForMap(
                "SELECT id,email,password_hash FROM users WHERE email=?", email);
        if (!passwords.matches(password, (String) user.get("password_hash"))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That password is not correct.");
        }
        long id = ((Number) user.get("id")).longValue();
        List<String> avatarFiles = jdbc.queryForList(
                "SELECT avatar_path FROM user_profiles WHERE user_id=? AND avatar_path IS NOT NULL", String.class, id);
        jdbc.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME=?", user.get("email"));
        Integer payments = jdbc.queryForObject(
                "SELECT COUNT(*) FROM payment_orders WHERE user_id=?", Integer.class, id);
        if (payments == null || payments == 0) {
            // Every other table that refers to the user deletes with it.
            jdbc.update("DELETE FROM users WHERE id=?", id);
        } else {
            PERSONAL_TABLES.forEach(table -> jdbc.update("DELETE FROM " + table + " WHERE user_id=?", id));
            jdbc.update("""
                    UPDATE users SET email=?,password_hash=?,display_name='Deleted account',email_verified=FALSE,
                        enabled=FALSE,updated_at=UTC_TIMESTAMP(6) WHERE id=?
                    """, "deleted-" + id + "@deleted.invalid", passwords.encode(UUID.randomUUID().toString()), id);
        }
        avatarFiles.forEach(avatars::deleteIfPresent);
    }
}
