CREATE TABLE payment_orders (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    provider VARCHAR(16) NOT NULL,
    region_code VARCHAR(16) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    amount_minor BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL,
    idempotency_key VARCHAR(64) NOT NULL,
    provider_order_id VARCHAR(128) NULL,
    provider_payment_id VARCHAR(128) NULL,
    checkout_url VARCHAR(1000) NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT fk_payment_order_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_payment_order_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT uk_payment_order_provider UNIQUE (provider, provider_order_id),
    INDEX ix_payment_order_payment (provider, provider_payment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment_events (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    provider VARCHAR(16) NOT NULL,
    provider_event_id VARCHAR(128) NOT NULL,
    event_type VARCHAR(64) NOT NULL,
    order_id BIGINT NULL,
    outcome VARCHAR(32) NOT NULL,
    received_at DATETIME(6) NOT NULL,
    CONSTRAINT uk_payment_event UNIQUE (provider, provider_event_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
