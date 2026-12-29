CREATE TABLE vocabulary_audio (
    vocabulary_id BIGINT NOT NULL PRIMARY KEY,
    file_name VARCHAR(80) NOT NULL,
    content_type VARCHAR(32) NOT NULL,
    CONSTRAINT fk_vocabulary_audio_word FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
