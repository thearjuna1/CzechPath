CREATE TABLE flashcard_progress (
    user_id BIGINT NOT NULL,
    vocabulary_id BIGINT NOT NULL,
    repetitions INT NOT NULL DEFAULT 0,
    interval_days INT NOT NULL DEFAULT 0,
    ease_factor DECIMAL(4,2) NOT NULL DEFAULT 2.50,
    due_at DATETIME(6) NULL,
    last_reviewed_at DATETIME(6) NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, vocabulary_id),
    CONSTRAINT fk_flashcard_progress_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_flashcard_progress_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (id),
    CONSTRAINT chk_flashcard_repetitions CHECK (repetitions >= 0),
    CONSTRAINT chk_flashcard_interval CHECK (interval_days >= 0),
    CONSTRAINT chk_flashcard_ease CHECK (ease_factor >= 1.30),
    INDEX ix_flashcard_due (user_id, due_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE flashcard_reviews (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    vocabulary_id BIGINT NOT NULL,
    request_id CHAR(36) NOT NULL,
    quality TINYINT NOT NULL,
    repetitions INT NOT NULL,
    interval_days INT NOT NULL,
    ease_factor DECIMAL(4,2) NOT NULL,
    due_at DATETIME(6) NOT NULL,
    reviewed_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_flashcard_review_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_flashcard_review_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (id),
    CONSTRAINT uk_flashcard_review_request UNIQUE (user_id, request_id),
    CONSTRAINT chk_flashcard_review_quality CHECK (quality BETWEEN 0 AND 5),
    INDEX ix_flashcard_review_user_time (user_id, reviewed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
