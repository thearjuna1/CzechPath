CREATE TABLE roles (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(32) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE cefr_levels (
    code VARCHAR(2) NOT NULL PRIMARY KEY,
    sort_order TINYINT NOT NULL UNIQUE,
    title VARCHAR(80) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE regional_pricing (
    region_code VARCHAR(10) NOT NULL PRIMARY KEY,
    currency CHAR(3) NOT NULL,
    amount_minor BIGINT NOT NULL,
    display_amount VARCHAR(32) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_regional_pricing_positive_amount CHECK (amount_minor > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT INTO roles (name) VALUES ('ROLE_STUDENT'), ('ROLE_ADMIN');

INSERT INTO cefr_levels (code, sort_order, title) VALUES
    ('A0', 0, 'Pre-beginner'),
    ('A1', 1, 'Beginner'),
    ('A2', 2, 'Elementary'),
    ('B1', 3, 'Intermediate'),
    ('B2', 4, 'Upper intermediate');

INSERT INTO regional_pricing (region_code, currency, amount_minor, display_amount, active) VALUES
    ('IN', 'INR', 49900, '₹499', TRUE),
    ('DEFAULT', 'CZK', 20000, '200 Kč', TRUE);
