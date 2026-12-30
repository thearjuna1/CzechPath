-- Courses now belong to a learning language. Existing content and learner data become Czech.
-- Columns such as czech_text keep their names; they hold text in the course's language.

CREATE TABLE languages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(16) NOT NULL,
    name VARCHAR(80) NOT NULL,
    native_name VARCHAR(80) NOT NULL,
    flag VARCHAR(16) NULL,
    script VARCHAR(16) NOT NULL DEFAULT 'Latn',
    text_direction VARCHAR(3) NOT NULL DEFAULT 'LTR',
    speech_locale VARCHAR(16) NOT NULL,
    speech_rate DECIMAL(3,2) NOT NULL DEFAULT 1.00,
    pronunciation_system VARCHAR(40) NULL,
    word_separation VARCHAR(10) NOT NULL DEFAULT 'SPACES',
    published BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order SMALLINT NOT NULL,
    CONSTRAINT uk_languages_code UNIQUE (code),
    CONSTRAINT chk_languages_direction CHECK (text_direction IN ('LTR', 'RTL')),
    CONSTRAINT chk_languages_separation CHECK (word_separation IN ('SPACES', 'CHARACTERS'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO languages (id, code, name, native_name, flag, script, speech_locale, published, sort_order)
VALUES (1, 'cs', 'Czech', 'Čeština', '🇨🇿', 'Latn', 'cs-CZ', TRUE, 0);

INSERT INTO cefr_levels (code, sort_order, title) VALUES ('C1', 5, 'Advanced'), ('C2', 6, 'Proficiency');

CREATE TABLE language_levels (
    language_id BIGINT NOT NULL,
    cefr_code VARCHAR(2) NOT NULL,
    PRIMARY KEY (language_id, cefr_code),
    CONSTRAINT fk_language_levels_language FOREIGN KEY (language_id) REFERENCES languages (id) ON DELETE CASCADE,
    CONSTRAINT fk_language_levels_cefr FOREIGN KEY (cefr_code) REFERENCES cefr_levels (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO language_levels (language_id, cefr_code) SELECT 1, code FROM cefr_levels;

ALTER TABLE courses
    ADD COLUMN language_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_courses_language FOREIGN KEY (language_id) REFERENCES languages (id),
    ADD CONSTRAINT uk_courses_language_sort UNIQUE (language_id, sort_order),
    DROP INDEX uk_courses_sort;

-- Explanation languages are no longer limited by the database.
ALTER TABLE course_translations DROP CHECK chk_course_translations_language;
ALTER TABLE course_translations MODIFY language_code VARCHAR(16) NOT NULL;
ALTER TABLE unit_translations DROP CHECK chk_unit_translations_language;
ALTER TABLE unit_translations MODIFY language_code VARCHAR(16) NOT NULL;
ALTER TABLE lesson_translations DROP CHECK chk_lesson_translations_language;
ALTER TABLE lesson_translations MODIFY language_code VARCHAR(16) NOT NULL;
ALTER TABLE lesson_section_translations DROP CHECK chk_section_translations_language;
ALTER TABLE lesson_section_translations MODIFY language_code VARCHAR(16) NOT NULL;
ALTER TABLE vocabulary_translations DROP CHECK chk_vocabulary_translations_language;
ALTER TABLE vocabulary_translations MODIFY language_code VARCHAR(16) NOT NULL;
ALTER TABLE lesson_exercise_translations DROP CHECK chk_exercise_translations_language;
ALTER TABLE lesson_exercise_translations MODIFY language_code VARCHAR(16) NOT NULL;

ALTER TABLE user_preferences
    ADD COLUMN current_language_id BIGINT NULL,
    ADD CONSTRAINT fk_preferences_language FOREIGN KEY (current_language_id) REFERENCES languages (id) ON DELETE SET NULL;

CREATE TABLE user_languages (
    user_id BIGINT NOT NULL,
    language_id BIGINT NOT NULL,
    enrolled_at DATETIME(6) NOT NULL,
    last_lesson_id BIGINT NULL,
    PRIMARY KEY (user_id, language_id),
    CONSTRAINT fk_user_languages_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_languages_language FOREIGN KEY (language_id) REFERENCES languages (id),
    CONSTRAINT fk_user_languages_lesson FOREIGN KEY (last_lesson_id) REFERENCES lessons (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO user_languages (user_id, language_id, enrolled_at) SELECT id, 1, UTC_TIMESTAMP(6) FROM users;

ALTER TABLE xp_transactions
    ADD COLUMN language_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_xp_language FOREIGN KEY (language_id) REFERENCES languages (id),
    ADD INDEX ix_xp_user_language (user_id, language_id);

CREATE TABLE streak_language (
    user_id BIGINT NOT NULL,
    language_id BIGINT NOT NULL,
    current_streak INT NOT NULL DEFAULT 0,
    longest_streak INT NOT NULL DEFAULT 0,
    last_activity_date DATE NULL,
    PRIMARY KEY (user_id, language_id),
    CONSTRAINT fk_streak_language_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_streak_language_language FOREIGN KEY (language_id) REFERENCES languages (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO streak_language (user_id, language_id, current_streak, longest_streak, last_activity_date)
SELECT user_id, 1, current_streak, longest_streak, last_activity_date FROM streak_states;

ALTER TABLE tutor_conversations
    ADD COLUMN language_id BIGINT NOT NULL DEFAULT 1,
    ADD CONSTRAINT fk_tutor_language FOREIGN KEY (language_id) REFERENCES languages (id);
