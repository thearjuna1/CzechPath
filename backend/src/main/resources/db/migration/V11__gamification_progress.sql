CREATE TABLE xp_transactions (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    source_id BIGINT NULL,
    xp_amount INT NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_xp_transaction_key UNIQUE (idempotency_key),
    CONSTRAINT fk_xp_transaction_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_xp_transaction_amount CHECK (xp_amount > 0),
    INDEX ix_xp_transaction_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE learning_activity_daily (
    user_id BIGINT NOT NULL,
    activity_date DATE NOT NULL,
    xp_earned INT NOT NULL DEFAULT 0,
    exercises_completed INT NOT NULL DEFAULT 0,
    lessons_completed INT NOT NULL DEFAULT 0,
    PRIMARY KEY (user_id, activity_date),
    CONSTRAINT fk_learning_activity_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_learning_activity_xp CHECK (xp_earned >= 0),
    INDEX ix_learning_activity_date (activity_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE streak_states (
    user_id BIGINT NOT NULL PRIMARY KEY,
    current_streak INT NOT NULL DEFAULT 0,
    longest_streak INT NOT NULL DEFAULT 0,
    last_activity_date DATE NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_streak_state_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_streak_current CHECK (current_streak >= 0),
    CONSTRAINT chk_streak_longest CHECK (longest_streak >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE achievements (
    code VARCHAR(32) NOT NULL PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    name_hi VARCHAR(80) NOT NULL,
    description VARCHAR(300) NOT NULL,
    description_hi VARCHAR(300) NOT NULL,
    icon VARCHAR(32) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE user_achievements (
    user_id BIGINT NOT NULL,
    achievement_code VARCHAR(32) NOT NULL,
    unlocked_at DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, achievement_code),
    CONSTRAINT fk_user_achievement_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_achievement_code FOREIGN KEY (achievement_code) REFERENCES achievements (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    notification_type VARCHAR(32) NOT NULL,
    title VARCHAR(160) NOT NULL,
    message VARCHAR(500) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL,
    read_at DATETIME(6) NULL,
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX ix_notification_user_read_created (user_id, is_read, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE leaderboard_privacy (
    user_id BIGINT NOT NULL PRIMARY KEY,
    participate BOOLEAN NOT NULL DEFAULT TRUE,
    display_name_mode VARCHAR(16) NOT NULL DEFAULT 'DISPLAY_NAME',
    CONSTRAINT fk_leaderboard_privacy_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT chk_leaderboard_display_mode CHECK (display_name_mode IN ('DISPLAY_NAME','ANON'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO achievements (code,name,name_hi,description,description_hi,icon) VALUES
('FIRST_LESSON','First Lesson','पहला पाठ','Complete your first lesson.','अपना पहला पाठ पूरा करें।','graduation'),
('FIRST_100_XP','First 100 XP','पहले 100 XP','Earn at least 100 XP.','कम से कम 100 XP अर्जित करें।','star'),
('STREAK_7','7-Day Streak','7-दिवसीय श्रृंखला','Learn on 7 consecutive days.','लगातार 7 दिनों तक सीखें।','flame'),
('STREAK_30','30-Day Streak','30-दिवसीय श्रृंखला','Learn on 30 consecutive days.','लगातार 30 दिनों तक सीखें।','trophy'),
('VOCABULARY_EXPLORER','Vocabulary Explorer','शब्दावली अन्वेषक','Answer 10 vocabulary recall exercises correctly.','10 शब्दावली अभ्यास सही दें।','book'),
('GRAMMAR_MASTER','Grammar Master','व्याकरण गुरु','Answer 10 grammar-related exercises correctly.','10 व्याकरण अभ्यास सही दें।','pen'),
('LISTENING_CHAMPION','Listening Champion','श्रवण विजेता','Answer 10 listening exercises correctly.','10 श्रवण अभ्यास सही दें।','headphones'),
('SPEAKING_STARTER','Speaking Starter','बोलने की शुरुआत','Complete 5 speaking exercises correctly.','5 बोलने के अभ्यास सही दें।','mic'),
('A1_COMPLETED','A1 Completed','A1 पूरा','Complete every published lesson in A1.','A1 के सभी प्रकाशित पाठ पूरा करें।','badge'),
('A2_COMPLETED','A2 Completed','A2 पूरा','Complete every published lesson in A2.','A2 के सभी प्रकाशित पाठ पूरा करें।','badge'),
('B1_COMPLETED','B1 Completed','B1 पूरा','Complete every published lesson in B1.','B1 के सभी प्रकाशित पाठ पूरा करें।','badge'),
('B2_COMPLETED','B2 Completed','B2 पूरा','Complete every published lesson in B2.','B2 के सभी प्रकाशित पाठ पूरा करें।','badge');

INSERT INTO leaderboard_privacy (user_id, participate, display_name_mode)
SELECT id, TRUE, 'DISPLAY_NAME' FROM users;
