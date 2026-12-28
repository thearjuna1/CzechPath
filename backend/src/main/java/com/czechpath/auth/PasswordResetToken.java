package com.czechpath.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "password_reset_tokens")
public class PasswordResetToken extends VerificationToken {
    protected PasswordResetToken() {
    }

    public PasswordResetToken(AppUser user, String tokenHash, LocalDateTime expiresAt,
                              LocalDateTime createdAt) {
        super(user, tokenHash, expiresAt, createdAt);
    }
}
