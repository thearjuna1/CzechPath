CREATE TABLE courses (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    slug VARCHAR(64) NOT NULL UNIQUE,
    cefr_code VARCHAR(2) NOT NULL,
    sort_order SMALLINT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_courses_cefr FOREIGN KEY (cefr_code) REFERENCES cefr_levels (code),
    CONSTRAINT uk_courses_sort UNIQUE (sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE course_translations (
    course_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    title VARCHAR(160) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    PRIMARY KEY (course_id, language_code),
    CONSTRAINT fk_course_translations_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE,
    CONSTRAINT chk_course_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE units (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    slug VARCHAR(64) NOT NULL,
    sort_order SMALLINT NOT NULL,
    published BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_units_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE,
    CONSTRAINT uk_units_course_slug UNIQUE (course_id, slug),
    CONSTRAINT uk_units_course_sort UNIQUE (course_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE unit_translations (
    unit_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    title VARCHAR(160) NOT NULL,
    description VARCHAR(1000) NULL,
    PRIMARY KEY (unit_id, language_code),
    CONSTRAINT fk_unit_translations_unit FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE CASCADE,
    CONSTRAINT chk_unit_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lessons (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    unit_id BIGINT NOT NULL,
    slug VARCHAR(64) NOT NULL,
    sort_order SMALLINT NOT NULL,
    is_preview BOOLEAN NOT NULL DEFAULT FALSE,
    published BOOLEAN NOT NULL DEFAULT TRUE,
    estimated_minutes SMALLINT NOT NULL DEFAULT 10,
    CONSTRAINT fk_lessons_unit FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE CASCADE,
    CONSTRAINT uk_lessons_unit_slug UNIQUE (unit_id, slug),
    CONSTRAINT uk_lessons_unit_sort UNIQUE (unit_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_translations (
    lesson_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    title VARCHAR(160) NOT NULL,
    objective VARCHAR(1000) NOT NULL,
    summary VARCHAR(2000) NULL,
    PRIMARY KEY (lesson_id, language_code),
    CONSTRAINT fk_lesson_translations_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id) ON DELETE CASCADE,
    CONSTRAINT chk_lesson_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_sections (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    lesson_id BIGINT NOT NULL,
    section_type VARCHAR(32) NOT NULL,
    sort_order SMALLINT NOT NULL,
    CONSTRAINT fk_lesson_sections_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id) ON DELETE CASCADE,
    CONSTRAINT uk_lesson_sections_sort UNIQUE (lesson_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_section_translations (
    section_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    title VARCHAR(160) NOT NULL,
    body TEXT NOT NULL,
    PRIMARY KEY (section_id, language_code),
    CONSTRAINT fk_section_translations_section FOREIGN KEY (section_id) REFERENCES lesson_sections (id) ON DELETE CASCADE,
    CONSTRAINT chk_section_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE vocabulary (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    lesson_id BIGINT NOT NULL,
    czech_text VARCHAR(120) NOT NULL,
    pronunciation VARCHAR(160) NULL,
    czech_example VARCHAR(300) NULL,
    sort_order SMALLINT NOT NULL,
    CONSTRAINT fk_vocabulary_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id) ON DELETE CASCADE,
    CONSTRAINT uk_vocabulary_sort UNIQUE (lesson_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE vocabulary_translations (
    vocabulary_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    primary_text VARCHAR(300) NOT NULL,
    secondary_text VARCHAR(300) NULL,
    PRIMARY KEY (vocabulary_id, language_code),
    CONSTRAINT fk_vocabulary_translations_vocabulary FOREIGN KEY (vocabulary_id) REFERENCES vocabulary (id) ON DELETE CASCADE,
    CONSTRAINT chk_vocabulary_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_exercises (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    lesson_id BIGINT NOT NULL,
    exercise_type VARCHAR(32) NOT NULL,
    sort_order SMALLINT NOT NULL,
    prompt_czech VARCHAR(500) NOT NULL,
    answer_czech VARCHAR(500) NOT NULL,
    options_json JSON NULL,
    CONSTRAINT fk_lesson_exercises_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id) ON DELETE CASCADE,
    CONSTRAINT uk_lesson_exercises_sort UNIQUE (lesson_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_exercise_translations (
    exercise_id BIGINT NOT NULL,
    language_code CHAR(2) NOT NULL,
    prompt_text VARCHAR(500) NOT NULL,
    feedback_text VARCHAR(1000) NULL,
    PRIMARY KEY (exercise_id, language_code),
    CONSTRAINT fk_exercise_translations_exercise FOREIGN KEY (exercise_id) REFERENCES lesson_exercises (id) ON DELETE CASCADE,
    CONSTRAINT chk_exercise_translations_language CHECK (language_code IN ('en', 'hi'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE access_entitlements (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    entitlement_type VARCHAR(32) NOT NULL,
    granted_at DATETIME(6) NOT NULL,
    revoked_at DATETIME(6) NULL,
    source VARCHAR(64) NOT NULL,
    CONSTRAINT fk_access_entitlements_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uk_access_entitlement_active UNIQUE (user_id, entitlement_type, source)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE lesson_progress (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    lesson_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    completed_at DATETIME(6) NULL,
    last_activity_at DATETIME(6) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    xp_earned INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_lesson_progress_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_lesson_progress_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id) ON DELETE CASCADE,
    CONSTRAINT uk_lesson_progress_user_lesson UNIQUE (user_id, lesson_id),
    CONSTRAINT chk_lesson_progress_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
