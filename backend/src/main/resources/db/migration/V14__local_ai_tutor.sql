CREATE TABLE tutor_conversations (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(100) NOT NULL,
    teaching_language CHAR(2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    INDEX ix_tutor_conversations_user_updated (user_id, updated_at),
    CONSTRAINT chk_tutor_conversations_language CHECK (teaching_language IN ('en', 'hi')),
    CONSTRAINT fk_tutor_conversations_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE tutor_messages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(10) NOT NULL,
    content TEXT NOT NULL,
    created_at DATETIME(6) NOT NULL,
    INDEX ix_tutor_messages_conversation_created (conversation_id, created_at, id),
    CONSTRAINT chk_tutor_messages_role CHECK (role IN ('user', 'assistant')),
    CONSTRAINT fk_tutor_messages_conversation FOREIGN KEY (conversation_id)
        REFERENCES tutor_conversations (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
