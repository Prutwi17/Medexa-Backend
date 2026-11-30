-- Phase 8: Notifications, pharmacy payouts, rider salaries, reviews, coupon usage, audit log extensions, and performance indexes

CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    notification_type VARCHAR(60) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    reference_type VARCHAR(60) NULL,
    reference_id BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_notifications_user_read_time (user_id, is_read, created_at),
    INDEX idx_notifications_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS pharmacy_payouts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    payout_reference VARCHAR(64) NOT NULL,
    pharmacy_id BIGINT NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    total_sales DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    platform_commission DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    refund_adjustments DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    net_payable DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    approved_by BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    payment_reference VARCHAR(120) NULL,
    payment_method VARCHAR(60) NULL,
    paid_at TIMESTAMP(6) NULL,
    notes VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_pharmacy_payouts PRIMARY KEY (id),
    CONSTRAINT uk_pharmacy_payouts_ref UNIQUE (payout_reference),
    CONSTRAINT fk_pharmacy_payouts_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies (id) ON DELETE CASCADE,
    INDEX idx_pharmacy_payouts_pharmacy_period (pharmacy_id, period_start, period_end),
    INDEX idx_pharmacy_payouts_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rider_salary_configs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    rider_id BIGINT NOT NULL,
    base_monthly_salary DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    per_delivery_incentive DECIMAL(10, 2) NOT NULL DEFAULT 0.00,
    effective_from DATE NOT NULL,
    created_by BIGINT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_rider_salary_configs PRIMARY KEY (id),
    CONSTRAINT fk_rider_salary_configs_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE CASCADE,
    INDEX idx_rider_salary_cfg_effective (rider_id, effective_from)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS rider_monthly_statements (
    id BIGINT NOT NULL AUTO_INCREMENT,
    statement_reference VARCHAR(64) NOT NULL,
    rider_id BIGINT NOT NULL,
    statement_year INT NOT NULL,
    statement_month INT NOT NULL,
    total_deliveries INT NOT NULL DEFAULT 0,
    base_salary DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    delivery_earnings DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    incentive_total DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    bonus_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    deductions_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    net_payable DECIMAL(14, 2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    approved_by BIGINT NULL,
    approved_at TIMESTAMP(6) NULL,
    payment_reference VARCHAR(120) NULL,
    paid_at TIMESTAMP(6) NULL,
    notes VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_rider_monthly_statements PRIMARY KEY (id),
    CONSTRAINT uk_rider_stmt_ref UNIQUE (statement_reference),
    CONSTRAINT uk_rider_stmt_period UNIQUE (rider_id, statement_year, statement_month),
    CONSTRAINT fk_rider_stmt_rider FOREIGN KEY (rider_id) REFERENCES riders (id) ON DELETE CASCADE,
    INDEX idx_rider_stmt_status (status, statement_year, statement_month)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS reviews (
    id BIGINT NOT NULL AUTO_INCREMENT,
    order_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    pharmacy_id BIGINT NOT NULL,
    rating INT NOT NULL,
    title VARCHAR(150) NULL,
    comment VARCHAR(2000) NULL,
    verified_purchase BOOLEAN NOT NULL DEFAULT TRUE,
    approved BOOLEAN NOT NULL DEFAULT TRUE,
    moderated_by BIGINT NULL,
    moderated_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_reviews PRIMARY KEY (id),
    CONSTRAINT uk_reviews_order UNIQUE (order_id),
    CONSTRAINT fk_reviews_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_customer FOREIGN KEY (customer_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_reviews_pharmacy FOREIGN KEY (pharmacy_id) REFERENCES pharmacies (id) ON DELETE CASCADE,
    INDEX idx_reviews_pharmacy_approved (pharmacy_id, approved, created_at),
    INDEX idx_reviews_customer (customer_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE coupons ADD COLUMN max_uses_per_customer INT NULL;

CREATE TABLE IF NOT EXISTS coupon_usage (
    id BIGINT NOT NULL AUTO_INCREMENT,
    coupon_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    checkout_session_id BIGINT NULL,
    discount_amount DECIMAL(12, 2) NOT NULL DEFAULT 0.00,
    used_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_coupon_usage PRIMARY KEY (id),
    CONSTRAINT fk_coupon_usage_coupon FOREIGN KEY (coupon_id) REFERENCES coupons (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_usage_customer FOREIGN KEY (customer_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_coupon_usage_checkout FOREIGN KEY (checkout_session_id) REFERENCES checkout_sessions (id) ON DELETE SET NULL,
    INDEX idx_coupon_usage_coupon_customer (coupon_id, customer_id),
    INDEX idx_coupon_usage_customer (customer_id, used_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    actor_user_id BIGINT NULL,
    actor_role VARCHAR(30) NULL,
    action VARCHAR(120) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id VARCHAR(80) NULL,
    correlation_id VARCHAR(64) NULL,
    ip_address VARCHAR(64) NULL,
    user_agent VARCHAR(512) NULL,
    metadata_json JSON NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT pk_audit_logs PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

ALTER TABLE audit_logs ADD COLUMN actor_name VARCHAR(150) NULL;
ALTER TABLE audit_logs ADD COLUMN details VARCHAR(2000) NULL;

CREATE INDEX idx_audit_logs_action_time ON audit_logs (action, created_at);
CREATE INDEX idx_orders_pharmacy_pay_status ON orders (pharmacy_id, status, payment_status, created_at);
CREATE INDEX idx_orders_payment_status_time ON orders (payment_status, created_at);
CREATE INDEX idx_medicines_active_stock ON medicines (is_active, approval_status, total_available_quantity);
CREATE INDEX idx_prescriptions_status_created ON prescriptions (status, created_at);
CREATE INDEX idx_deliveries_pharmacy_status_time ON deliveries (pharmacy_id, status, delivered_at);
CREATE INDEX idx_payments_captured_at ON payments (status, captured_at);
CREATE INDEX idx_refunds_processed_at ON refunds (status, processed_at);
CREATE INDEX idx_rider_earnings_status_time ON rider_earnings (rider_id, status, earned_at);
