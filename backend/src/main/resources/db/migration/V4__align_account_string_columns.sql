ALTER TABLE user_profiles
    MODIFY COLUMN country_code VARCHAR(2) NULL;

ALTER TABLE user_preferences
    MODIFY COLUMN teaching_language VARCHAR(2) NOT NULL DEFAULT 'en';

ALTER TABLE email_verification_tokens
    MODIFY COLUMN token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL;

ALTER TABLE password_reset_tokens
    MODIFY COLUMN token_hash VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL;
