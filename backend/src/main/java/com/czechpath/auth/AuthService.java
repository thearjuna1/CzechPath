package com.czechpath.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class AuthService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final AppUserRepository users;
    private final RoleRepository roles;
    private final EmailVerificationTokenRepository verificationTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccountEmailService emailService;
    private final AvatarStorageService avatarStorage;
    private final JdbcTemplate jdbcTemplate;

    public AuthService(AppUserRepository users, RoleRepository roles,
                       EmailVerificationTokenRepository verificationTokens,
                       PasswordResetTokenRepository resetTokens, PasswordEncoder passwordEncoder,
                       AccountEmailService emailService, AvatarStorageService avatarStorage,
                       JdbcTemplate jdbcTemplate) {
        this.users = users;
        this.roles = roles;
        this.verificationTokens = verificationTokens;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
        this.avatarStorage = avatarStorage;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public void register(String displayName, String email, String password) {
        validatePassword(password);
        String normalizedEmail = normalizeEmail(email);
        if (users.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }
        Role studentRole = roles.findByName("ROLE_STUDENT")
                .orElseThrow(() -> new IllegalStateException("ROLE_STUDENT seed is missing"));
        LocalDateTime now = LocalDateTime.now();
        AppUser user = new AppUser(normalizedEmail, passwordEncoder.encode(password),
                displayName.trim(), now);
        user.addRole(studentRole);
        user.setProfile(new UserProfile(user));
        user.setPreferences(new UserPreferences(user));
        users.saveAndFlush(user);
        issueVerification(user, now);
    }

    @Transactional
    public void resendVerification(String email) {
        users.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(user -> !user.isEmailVerified())
                .ifPresent(user -> issueVerification(user, LocalDateTime.now()));
    }

    @Transactional
    public void verifyEmail(String rawToken) {
        VerificationToken token = verificationTokens.findByTokenHash(hashToken(rawToken))
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST,
                        "This verification link is invalid or expired."));
        LocalDateTime now = LocalDateTime.now();
        if (!token.getExpiresAt().isAfter(now)) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "This verification link is invalid or expired.");
        }
        token.getUser().verifyEmail();
        verificationTokens.delete((EmailVerificationToken) token);
    }

    @Transactional
    public void requestPasswordReset(String email) {
        users.findByEmailIgnoreCase(normalizeEmail(email))
                .filter(AppUser::isEmailVerified)
                .ifPresent(user -> {
                    resetTokens.deleteAllByUser_Id(user.getId());
                    String rawToken = newToken();
                    LocalDateTime now = LocalDateTime.now();
                    resetTokens.save(new PasswordResetToken(user, hashToken(rawToken),
                            now.plusMinutes(30), now));
                    emailService.sendPasswordReset(user.getEmail(), rawToken);
                });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        validatePassword(newPassword);
        PasswordResetToken token = resetTokens.findByTokenHash(hashToken(rawToken))
                .orElseThrow(() -> new ResponseStatusException(BAD_REQUEST,
                        "This password-reset link is invalid or expired."));
        if (!token.getExpiresAt().isAfter(LocalDateTime.now())) {
            resetTokens.delete(token);
            throw new ResponseStatusException(BAD_REQUEST,
                    "This password-reset link is invalid or expired.");
        }
        AppUser user = token.getUser();
        user.updatePassword(passwordEncoder.encode(newPassword));
        resetTokens.deleteAllByUser_Id(user.getId());
        jdbcTemplate.update("DELETE FROM SPRING_SESSION WHERE PRINCIPAL_NAME = ?", user.getEmail());
    }

    @Transactional(readOnly = true)
    public AccountResponse account(String email) {
        AppUser user = users.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new IllegalStateException("Authenticated account no longer exists"));
        return AccountResponse.from(user);
    }

    @Transactional
    public AccountResponse updateAccount(String email, ProfileUpdateRequest update) {
        String timezone = update.timezone().trim();
        try {
            ZoneId.of(timezone);
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(BAD_REQUEST, "Enter a valid IANA timezone.");
        }
        AppUser user = users.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new IllegalStateException("Authenticated account no longer exists"));
        user.updateProfile(update.displayName().trim(), timezone, update.teachingLanguage(),
                update.dailyXpGoal(), update.voiceGender());
        return AccountResponse.from(user);
    }

    @Transactional
    public AccountResponse uploadAvatar(String email, MultipartFile upload) {
        AppUser user = users.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new IllegalStateException("Authenticated account no longer exists"));
        user.getProfile().setAvatarPath(avatarStorage.store(upload));
        return AccountResponse.from(user);
    }

    @Transactional(readOnly = true)
    public byte[] avatar(String email) {
        AppUser user = users.findByEmailIgnoreCase(normalizeEmail(email))
                .orElseThrow(() -> new IllegalStateException("Authenticated account no longer exists"));
        return avatarStorage.read(user.getProfile().getAvatarPath());
    }

    private void issueVerification(AppUser user, LocalDateTime now) {
        verificationTokens.deleteAllByUser_Id(user.getId());
        String rawToken = newToken();
        verificationTokens.save(new EmailVerificationToken(user, hashToken(rawToken),
                now.plusHours(24), now));
        emailService.sendVerification(user.getEmail(), rawToken);
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validatePassword(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(BAD_REQUEST,
                    "Password must be no more than 72 UTF-8 bytes.");
        }
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String token) {
        if (token == null || token.isBlank()) {
            throw new ResponseStatusException(BAD_REQUEST, "A valid token is required.");
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
