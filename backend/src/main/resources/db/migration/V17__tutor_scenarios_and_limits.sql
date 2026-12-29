ALTER TABLE tutor_conversations
    ADD COLUMN scenario VARCHAR(32) NOT NULL DEFAULT 'free',
    ADD COLUMN cefr_level VARCHAR(2) NOT NULL DEFAULT 'A0';

CREATE TABLE tutor_usage (
    user_id BIGINT NOT NULL,
    usage_date DATE NOT NULL,
    message_count INT NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, usage_date),
    INDEX ix_tutor_usage_date (usage_date),
    CONSTRAINT fk_tutor_usage_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
