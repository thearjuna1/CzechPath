package com.czechpath.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "email_verification_tokens")
public class EmailVerificationToken extends VerificationToken {
    protected EmailVerificationToken() {
    }

    public EmailVerificationToken(AppUser user, String tokenHash, LocalDateTime expiresAt,
                                 LocalDateTime createdAt) {
        super(user, tokenHash, expiresAt, createdAt);
    }
}
