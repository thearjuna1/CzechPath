CREATE TABLE voice_practice_attempts (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    vocabulary_id BIGINT NOT NULL,
    request_id CHAR(36) NOT NULL,
    text_match BOOLEAN NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_voice_attempt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_voice_attempt_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (id),
    CONSTRAINT uk_voice_attempt_request UNIQUE (user_id, request_id),
    INDEX ix_voice_attempt_user_time (user_id, created_at),
    INDEX ix_voice_attempt_user_vocabulary (user_id, vocabulary_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
