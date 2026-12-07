-- ==========================================
-- 1. Events 테이블
-- ==========================================
CREATE TABLE events (
    event_id BIGSERIAL PRIMARY KEY,
    artist_name VARCHAR(100) NOT NULL,
    title VARCHAR(100) NOT NULL,
    event_group_code VARCHAR(100) NOT NULL,
    description TEXT,
    venue VARCHAR(100) NOT NULL,
    venue_address VARCHAR(255),
    poster_url VARCHAR(500),
    event_date_time TIMESTAMP NOT NULL,
    sale_start_at TIMESTAMP,
    sale_end_at TIMESTAMP,
    queue_admission_size INTEGER NOT NULL DEFAULT 1000 CHECK (queue_admission_size > 0),
    cancel_deadline_at TIMESTAMP,
    running_minutes INTEGER,
    age_limit INTEGER,
    total_seats INTEGER NOT NULL,
    available_seats INTEGER,
    status VARCHAR(30) NOT NULL,
    max_tickets_per_person INTEGER NOT NULL,
    ticket_limit_scope VARCHAR(30) NOT NULL DEFAULT 'PER_EVENT',
    genre VARCHAR(50) NOT NULL,
    region VARCHAR(50) NOT NULL,
    theme VARCHAR(50) NOT NULL,
    captcha_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_event_artist_name ON events(artist_name);
CREATE INDEX idx_event_status_date_time ON events(status, event_date_time);
CREATE INDEX idx_event_group_code ON events(event_group_code);
CREATE INDEX idx_event_category ON events(genre, region, theme);

-- 정책 스냅샷과 Outbox를 함께 보존한다. 최신 행은 Redis 초기 적재·복구에 사용한다.
CREATE TABLE event_policy_outbox (
    outbox_id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    sale_start_at BIGINT NOT NULL,
    sale_end_at BIGINT NOT NULL,
    event_date_time BIGINT NOT NULL,
    admission_size INTEGER NOT NULL CHECK (admission_size > 0),
    published BOOLEAN NOT NULL DEFAULT FALSE,
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_event_policy_ready ON event_policy_outbox(published, next_attempt_at, outbox_id);
CREATE INDEX idx_event_policy_event ON event_policy_outbox(event_id, outbox_id);

-- ==========================================
-- 2. Areas 테이블
-- ==========================================
CREATE TABLE areas (
    area_id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL,
    area_name VARCHAR(80) NOT NULL,
    layout_key VARCHAR(100) NOT NULL,
    grade VARCHAR(10) NOT NULL,
    price INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_event_area_name UNIQUE (event_id, area_name),
    CONSTRAINT uk_event_area_layout_key UNIQUE (event_id, layout_key)
);

CREATE INDEX idx_area_event_id ON areas(event_id);
CREATE INDEX idx_area_event_name ON areas(event_id, area_name);
CREATE INDEX idx_area_event_layout_key ON areas(event_id, layout_key);

-- ==========================================
-- 3. Event layouts 테이블
-- ==========================================
CREATE TABLE event_layouts (
    layout_id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL UNIQUE,
    original_file_name VARCHAR(255),
    svg_text TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_event_layout_event_id ON event_layouts(event_id);

-- ==========================================
-- 4. Seats 테이블
-- ==========================================
CREATE TABLE seats (
    seat_id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL,
    area_id BIGINT,
    zone VARCHAR(50) NOT NULL,
    seat_row INTEGER NOT NULL,
    seat_col INTEGER NOT NULL,
    grade VARCHAR(10) NOT NULL,
    price INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL,
    position_x DOUBLE PRECISION,
    position_y DOUBLE PRECISION,
    seat_width DOUBLE PRECISION,
    seat_height DOUBLE PRECISION,
    rotation DOUBLE PRECISION,
    layout_angle DOUBLE PRECISION,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_event_seat_location UNIQUE (event_id, zone, seat_row, seat_col)
);

CREATE INDEX idx_seat_event_location ON seats(event_id, zone, seat_row, seat_col);
CREATE INDEX idx_seat_area_id ON seats(area_id);

-- ==========================================
-- 5. Reservations 테이블
-- ==========================================
CREATE TABLE reservations (
    reservation_id BIGSERIAL PRIMARY KEY,
    order_id VARCHAR(50) NOT NULL,
    user_id VARCHAR(255) NOT NULL,
    event_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    reserved_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_reservations_order_id UNIQUE (order_id)
);

CREATE INDEX idx_reservation_user_id ON reservations(user_id);
CREATE INDEX idx_reservation_event_id ON reservations(event_id);

-- ==========================================
-- 6. Reservation deliveries
-- ==========================================
CREATE TABLE reservation_deliveries (
    reservation_delivery_id BIGSERIAL PRIMARY KEY,
    reservation_id BIGINT NOT NULL,
    recipient_name VARCHAR(30) NOT NULL,
    recipient_phone VARCHAR(20) NOT NULL,
    zip_code VARCHAR(10) NOT NULL,
    address VARCHAR(255) NOT NULL,
    detail_address VARCHAR(255),
    delivery_message VARCHAR(255),
    status VARCHAR(30) NOT NULL,
    carrier VARCHAR(50),
    tracking_number VARCHAR(80),
    shipped_at TIMESTAMP,
    delivered_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_reservation_deliveries_reservation_id UNIQUE (reservation_id)
);

CREATE INDEX idx_reservation_delivery_reservation_id ON reservation_deliveries(reservation_id);
CREATE INDEX idx_reservation_delivery_status ON reservation_deliveries(status);

-- ==========================================
-- 7. Coupons
-- ==========================================
CREATE TABLE coupons (
    coupon_id BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    code VARCHAR(50) NOT NULL,
    discount_type VARCHAR(30) NOT NULL,
    discount_value INTEGER NOT NULL,
    max_discount_amount INTEGER,
    min_order_amount INTEGER,
    valid_from TIMESTAMP,
    valid_until TIMESTAMP,
    valid_days_after_issue INTEGER,
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_coupons_code UNIQUE (code)
);

CREATE INDEX idx_coupon_status_valid_until ON coupons(status, valid_until);
CREATE INDEX idx_coupon_status_valid_days_after_issue ON coupons(status, valid_days_after_issue);

-- ==========================================
-- 8. User coupons
-- ==========================================
CREATE TABLE user_coupons (
    user_coupon_id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    coupon_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    issued_at TIMESTAMP NOT NULL,
    used_at TIMESTAMP,
    expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_user_coupons_user_coupon UNIQUE (user_id, coupon_id)
);

CREATE INDEX idx_user_coupon_user_status ON user_coupons(user_id, status);
CREATE INDEX idx_user_coupon_coupon_id ON user_coupons(coupon_id);

-- ==========================================
-- 9. Reservation discounts
-- ==========================================
CREATE TABLE reservation_discounts (
    reservation_discount_id BIGSERIAL PRIMARY KEY,
    reservation_id BIGINT NOT NULL,
    user_coupon_id BIGINT,
    discount_type VARCHAR(30) NOT NULL,
    discount_name VARCHAR(100) NOT NULL,
    coupon_discount_type VARCHAR(30),
    discount_value INTEGER,
    discount_amount INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_reservation_discount_reservation_id ON reservation_discounts(reservation_id);
CREATE INDEX idx_reservation_discount_user_coupon_id ON reservation_discounts(user_coupon_id);

-- ==========================================
-- 10. Payments
-- ==========================================
-- 결제 확정 당시의 금액 계산 근거
CREATE TABLE payment_snapshots (
    payment_snapshot_id BIGSERIAL PRIMARY KEY,
    amount INTEGER NOT NULL,
    reservation_fee_amount INTEGER NOT NULL DEFAULT 0,
    delivery_fee_amount INTEGER NOT NULL DEFAULT 0,
    captured_at TIMESTAMP NOT NULL
);

CREATE TABLE payment_snapshot_tickets (
    payment_snapshot_id BIGINT NOT NULL REFERENCES payment_snapshots(payment_snapshot_id),
    item_order INTEGER NOT NULL,
    ticket_id BIGINT,
    ticket_price INTEGER NOT NULL,

    PRIMARY KEY (payment_snapshot_id, item_order)
);

CREATE TABLE payment_snapshot_discounts (
    payment_snapshot_id BIGINT NOT NULL REFERENCES payment_snapshots(payment_snapshot_id),
    item_order INTEGER NOT NULL,
    user_coupon_id BIGINT,
    discount_type VARCHAR(30),
    discount_name VARCHAR(100),
    coupon_discount_type VARCHAR(30),
    discount_value INTEGER,
    discount_amount INTEGER NOT NULL,

    PRIMARY KEY (payment_snapshot_id, item_order)
);

-- 결제 작업의 최신 진행 단계
CREATE TABLE payment_processes (
    payment_process_id BIGSERIAL PRIMARY KEY,
    stage VARCHAR(40) NOT NULL,
    failure_reason VARCHAR(1000),
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_tried_at TIMESTAMP NOT NULL
);

-- 개별 환불의 확정된 계산 근거
CREATE TABLE payment_refund_snapshots (
    refund_account_ciphertext TEXT,
    payment_refund_snapshot_id BIGSERIAL PRIMARY KEY,
    refund_amount INTEGER NOT NULL,
    reservation_fee_refund_amount INTEGER NOT NULL DEFAULT 0 CHECK (reservation_fee_refund_amount >= 0),
    cancellation_fee_amount INTEGER NOT NULL DEFAULT 0,
    full_cancellation BOOLEAN NOT NULL,
    ticket_amount INTEGER NOT NULL DEFAULT 0,
    discount_amount INTEGER NOT NULL DEFAULT 0,
    delivery_refund_amount INTEGER NOT NULL DEFAULT 0,
    refund_bank_company VARCHAR(30),
    refund_account_number_masked VARCHAR(50),
    refund_account_number_hash VARCHAR(64),
    refund_account_holder VARCHAR(50),
    captured_at TIMESTAMP NOT NULL,
    restore_coupon BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE payment_refund_snapshot_tickets (
    payment_refund_history_ticket_id BIGSERIAL PRIMARY KEY,
    refund_snapshot_id BIGINT NOT NULL REFERENCES payment_refund_snapshots(payment_refund_snapshot_id),
    ticket_id BIGINT NOT NULL,
    ticket_price INTEGER NOT NULL
);

CREATE TABLE payment_refunds (
    payment_refund_id BIGSERIAL PRIMARY KEY,
    payment_id BIGINT NOT NULL,
    refund_snapshot_id BIGINT NOT NULL UNIQUE REFERENCES payment_refund_snapshots(payment_refund_snapshot_id),
    status VARCHAR(30) NOT NULL
);

CREATE TABLE payments (
    payment_id BIGSERIAL PRIMARY KEY,
    reservation_id BIGINT NOT NULL,
    payment_no VARCHAR(60) NOT NULL,
    pg_payment_id VARCHAR(44),
    gateway_bank_company VARCHAR(30),
    gateway_expires_at TIMESTAMP,
    gateway_issue_pending BOOLEAN NOT NULL DEFAULT FALSE,
    method VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    refunded_amount INTEGER NOT NULL DEFAULT 0,
    reservation_fee_refunded_amount INTEGER NOT NULL DEFAULT 0 CHECK (reservation_fee_refunded_amount >= 0),
    cancellation_fee_amount INTEGER NOT NULL DEFAULT 0,
    idempotency_key VARCHAR(100) NOT NULL,
    payment_snapshot_id BIGINT NOT NULL UNIQUE REFERENCES payment_snapshots(payment_snapshot_id),
    payment_process_id BIGINT NOT NULL UNIQUE REFERENCES payment_processes(payment_process_id),
    card_transaction_id VARCHAR(80),
    card_company VARCHAR(30),
    card_number_masked VARCHAR(30),
    bank_name VARCHAR(50),
    account_number VARCHAR(50),
    depositor_name VARCHAR(50),
    requested_at TIMESTAMP NOT NULL,
    paid_at TIMESTAMP,
    expires_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_payments_reservation_id UNIQUE (reservation_id),
    CONSTRAINT uk_payments_payment_no UNIQUE (payment_no),
    CONSTRAINT uk_payments_pg_payment_id UNIQUE (pg_payment_id),
    CONSTRAINT uk_payments_account_number UNIQUE (account_number),
    CONSTRAINT uk_payments_idempotency_key UNIQUE (idempotency_key)
);

CREATE INDEX idx_payment_reservation_id ON payments(reservation_id);
CREATE INDEX idx_payment_status_expires_at ON payments(status, expires_at);
CREATE INDEX idx_payments_idempotency_key_status ON payments(idempotency_key, status);
CREATE INDEX idx_payments_gateway_expiration ON payments(method, status, gateway_expires_at, payment_id);

-- ==========================================
-- 11. Checkout attempts
-- ==========================================
CREATE TABLE checkout_attempts (
    idempotency_key VARCHAR(100) PRIMARY KEY,
    user_id VARCHAR(100) NOT NULL,
    order_id VARCHAR(50) NOT NULL,
    event_id BIGINT NOT NULL,
    payment_no VARCHAR(60) NOT NULL,
    payment_id BIGINT,
    gateway_switch_bank_company VARCHAR(30),
    gateway_switch_expires_at TIMESTAMP(6),
    status VARCHAR(30) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_checkout_attempts_order_id UNIQUE (order_id),
    CONSTRAINT uk_checkout_attempts_payment_no UNIQUE (payment_no),
    CONSTRAINT uk_checkout_attempts_payment_id UNIQUE (payment_id)
);

CREATE INDEX idx_checkout_attempts_status_expires_at ON checkout_attempts(status, expires_at);

-- prepare에서 검증한 좌석 ID 스냅샷. confirm은 이 목록을 변경할 수 없다.
CREATE TABLE checkout_attempt_seats (
    idempotency_key VARCHAR(100) NOT NULL REFERENCES checkout_attempts(idempotency_key) ON DELETE CASCADE,
    seat_id BIGINT NOT NULL,

    CONSTRAINT uk_checkout_attempt_seats PRIMARY KEY (idempotency_key, seat_id),
    CONSTRAINT chk_checkout_attempt_seats_id CHECK (seat_id > 0)
);

-- ==========================================
-- 12. Payment refund processes
-- ==========================================
CREATE TABLE payment_refund_processes (
    payment_refund_process_id BIGSERIAL PRIMARY KEY,
    refund_id BIGINT NOT NULL UNIQUE REFERENCES payment_refunds(payment_refund_id),
    sanction_case_id BIGINT UNIQUE,
    sanction_refund_failure VARCHAR(300),
    status VARCHAR(30) NOT NULL,
    failure_reason VARCHAR(1000),
    retry_count INTEGER NOT NULL DEFAULT 0,
    last_tried_at TIMESTAMP,
    completed_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_payment_refund_processes_status ON payment_refund_processes(status);

-- 환불 요청·실패·재시도·성공의 사건 이력. 성공 결과는 success_key로 한 번만 저장한다.
CREATE TABLE payment_refund_histories (
    payment_refund_history_id BIGSERIAL PRIMARY KEY,
    payment_refund_process_id BIGINT NOT NULL REFERENCES payment_refund_processes(payment_refund_process_id),
    event_type VARCHAR(40) NOT NULL,
    before_status VARCHAR(30),
    after_status VARCHAR(30),
    failure_reason VARCHAR(1000),
    refunded_amount_after INTEGER,
    refundable_amount_after INTEGER,
    payment_status_after VARCHAR(30),
    success_key VARCHAR(100) UNIQUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refund_history_process ON payment_refund_histories(payment_refund_process_id);

-- ==========================================
-- 15. Tickets
-- ==========================================
CREATE TABLE tickets (
    ticket_id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(255) NOT NULL,
    reservation_id BIGINT NOT NULL,
    event_id BIGINT NOT NULL,
    seat_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL,
    price INTEGER NOT NULL
);

CREATE INDEX idx_ticket_reservation_id ON tickets(reservation_id);
CREATE INDEX idx_ticket_user_id ON tickets(user_id);
CREATE INDEX idx_ticket_seat_id ON tickets(seat_id);
CREATE INDEX idx_ticket_user_event_status ON tickets(user_id, event_id, status);

-- ==========================================
-- 16. Seat cache sync failures
-- ==========================================
CREATE TABLE seat_cache_sync_failures (
    id BIGSERIAL PRIMARY KEY,
    operation VARCHAR(100) NOT NULL,
    key_prefix VARCHAR(50) NOT NULL,
    redis_keys TEXT NOT NULL,
    target_value VARCHAR(50) NOT NULL,
    failure_message TEXT,
    status VARCHAR(20) NOT NULL,
    retry_count INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    last_failed_at TIMESTAMP NOT NULL,
    resolved_at TIMESTAMP,
    resolved_message TEXT
);

CREATE INDEX idx_seat_cache_sync_failure_status ON seat_cache_sync_failures(status);
CREATE INDEX idx_seat_cache_sync_failure_status_created_at ON seat_cache_sync_failures(status, created_at);

-- ==========================================
-- 17. ticket_purchase_locks
-- ==========================================
CREATE TABLE ticket_purchase_locks (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(100) NOT NULL,
    limit_scope VARCHAR(20) NOT NULL,
    scope_key VARCHAR(100) NOT NULL,
    ticket_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_ticket_purchase_locks_user_scope
        UNIQUE (user_id, limit_scope, scope_key),
    CONSTRAINT ck_ticket_purchase_locks_scope
        CHECK (limit_scope IN ('PER_EVENT', 'PER_GROUP')),
    CONSTRAINT ck_ticket_purchase_locks_count CHECK (ticket_count >= 0)
);

-- 결제 사건의 누적 이력
CREATE TABLE payment_histories (
    payment_history_id BIGSERIAL PRIMARY KEY,
    payment_id BIGINT NOT NULL REFERENCES payments(payment_id),
    event_type VARCHAR(40) NOT NULL,
    method VARCHAR(30) NOT NULL,
    before_status VARCHAR(30),
    after_status VARCHAR(30) NOT NULL,
    refunded_amount_after INTEGER NOT NULL,
    cancellation_fee_amount_after INTEGER NOT NULL,
    reason VARCHAR(1000),
    occurred_at TIMESTAMP NOT NULL
);

CREATE INDEX idx_payment_histories_payment ON payment_histories(payment_id);

-- ticket DB에서 실행한다. 좌석 상태 변경과 함께 저장하는 Redis 동기화 작업.
CREATE TABLE IF NOT EXISTS seat_cache_sync_outbox (
    outbox_id BIGSERIAL PRIMARY KEY,
    seat_id BIGINT NOT NULL,
    redis_key VARCHAR(200) NOT NULL,
    lock_value VARCHAR(500) NOT NULL,
    operation VARCHAR(100) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error_type VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    applied_at TIMESTAMP,

    CONSTRAINT chk_seat_cache_outbox_status CHECK (status IN ('PENDING', 'APPLIED')),
    CONSTRAINT chk_seat_cache_outbox_retry_count CHECK (retry_count >= 0)
);

CREATE INDEX IF NOT EXISTS idx_seat_cache_outbox_ready
    ON seat_cache_sync_outbox(status, next_attempt_at, outbox_id);

-- 입금 전 예매 취소와 함께 저장하는 PG 계좌 취소 작업. 같은 paymentNo의 취소는 한 번만 생성한다.
CREATE TABLE IF NOT EXISTS virtual_account_cancel_outbox (
    outbox_id BIGSERIAL PRIMARY KEY,
    payment_no VARCHAR(60) NOT NULL,
    bank_name VARCHAR(50) NOT NULL,
    account_number VARCHAR(50),
    pg_payment_id VARCHAR(44),
    buyer_reference VARCHAR(100),
    bank_company VARCHAR(30),
    gateway_result VARCHAR(30),
    gateway_reason VARCHAR(100),
    delivery_attempt BIGINT NOT NULL DEFAULT 0,
    lease_until TIMESTAMP,
    amount INTEGER NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    retry_count INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error_type VARCHAR(100),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    delivered_at TIMESTAMP,

    CONSTRAINT uk_va_cancel_outbox_payment_no UNIQUE (payment_no),
    CONSTRAINT chk_va_cancel_outbox_status CHECK (status IN ('PENDING', 'DELIVERED')),
    CONSTRAINT chk_va_cancel_outbox_retry_count CHECK (retry_count >= 0),
    CONSTRAINT chk_va_cancel_outbox_amount CHECK (amount >= 0)
);

CREATE INDEX IF NOT EXISTS idx_va_cancel_outbox_ready
    ON virtual_account_cancel_outbox(status, next_attempt_at, outbox_id);

-- PG의 최종 은행 취소 결과 수신 이력. 예매·좌석 취소와 자금 반환을 다시 실행하지 않는다.
CREATE TABLE gateway_bank_cancellation_receipts (
    event_id VARCHAR(100) PRIMARY KEY,
    payment_no VARCHAR(60) NOT NULL,
    payload JSONB NOT NULL,
    received_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_gateway_bank_cancel_receipt_payment UNIQUE (payment_no),
    CONSTRAINT fk_gateway_bank_cancel_receipt_payment FOREIGN KEY (payment_no)
        REFERENCES payments(payment_no)
);

-- 소명, 공지, 예매, 쿠폰 및 가상계좌 입금에 관한 사용자 인앱 알림.
CREATE TABLE IF NOT EXISTS in_app_notifications (
    notification_id BIGSERIAL PRIMARY KEY,
    recipient_user_id VARCHAR(50),
    explanation_id BIGINT,
    request_round INTEGER,
    type VARCHAR(30) NOT NULL,
    title VARCHAR(100) NOT NULL,
    message_preview VARCHAR(255),
    requested_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    read_at TIMESTAMP(6) WITH TIME ZONE,

    CONSTRAINT uk_in_app_notification_request UNIQUE (recipient_user_id, explanation_id, request_round),
    CONSTRAINT chk_in_app_notification_recipient CHECK ((type = 'NOTICE') = (recipient_user_id IS NULL)),
    CONSTRAINT chk_in_app_notification_explanation CHECK (
        (type IN ('EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED')
            AND explanation_id IS NOT NULL AND request_round IS NOT NULL AND request_round > 0)
        OR (type NOT IN ('EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED')
            AND explanation_id IS NULL AND request_round IS NULL)
    ),
    CONSTRAINT chk_in_app_notification_type CHECK (type IN (
        'EXPLANATION_REQUESTED', 'REEXPLANATION_REQUESTED', 'NOTICE', 'RESERVATION_COMPLETED',
        'COUPON_EXPIRY_REMINDER', 'COUPON_EXPIRED', 'DEPOSIT_EXPIRY_REMINDER', 'DEPOSIT_EXPIRED'
    ))
);

CREATE INDEX IF NOT EXISTS idx_in_app_notification_recipient_latest
    ON in_app_notifications (recipient_user_id, requested_at DESC, notification_id DESC);

CREATE INDEX IF NOT EXISTS idx_in_app_notification_recipient_read
    ON in_app_notifications (recipient_user_id, read_at);

ALTER TABLE in_app_notifications ADD COLUMN IF NOT EXISTS source_key VARCHAR(200);
ALTER TABLE in_app_notifications ALTER COLUMN recipient_user_id DROP NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_in_app_notification_source
    ON in_app_notifications (source_key);

-- 전체 공지의 읽음 상태는 사용자별로 보관한다.
CREATE TABLE IF NOT EXISTS in_app_notification_reads (
    notification_read_id BIGSERIAL PRIMARY KEY,
    notification_id BIGINT NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    read_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,

    CONSTRAINT fk_in_app_notification_read_notification FOREIGN KEY (notification_id)
        REFERENCES in_app_notifications(notification_id),
    CONSTRAINT uk_in_app_notification_read_user UNIQUE (notification_id, user_id)
);
