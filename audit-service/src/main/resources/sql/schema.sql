DROP TABLE IF EXISTS audit_log CASCADE;
DROP TABLE IF EXISTS login_log CASCADE;

CREATE TABLE audit_log (
    id BIGSERIAL PRIMARY KEY,
    idempotency_key VARCHAR(100) NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    service_name VARCHAR(50) NOT NULL,

    actor_type VARCHAR(30) NOT NULL,
    actor_id VARCHAR(50),
    actor_name VARCHAR(100),

    action VARCHAR(100) NOT NULL,

    target_type VARCHAR(50),
    target_id VARCHAR(100),

    result VARCHAR(20) NOT NULL,
    reason VARCHAR(500),

    ip_address VARCHAR(45),
    user_agent VARCHAR(500),

    request_id VARCHAR(100),
    trace_id VARCHAR(100),

    before_data JSONB,
    after_data JSONB,
    metadata JSONB,

    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_audit_log_service_idempotency UNIQUE (service_name, idempotency_key)
);

CREATE INDEX idx_audit_log_occurred_at ON audit_log(occurred_at);
CREATE INDEX idx_audit_log_actor ON audit_log(actor_type, actor_id);
CREATE INDEX idx_audit_log_action ON audit_log(action);
CREATE INDEX idx_audit_log_target ON audit_log(target_type, target_id);
CREATE INDEX idx_audit_log_trace_id ON audit_log(trace_id);

CREATE TABLE login_log (
    id BIGSERIAL PRIMARY KEY,
    event_id VARCHAR(36) NOT NULL,
    auth_id BIGINT,
    login_id VARCHAR(100) NOT NULL,
    result VARCHAR(20) NOT NULL,
    auth_method VARCHAR(20) NOT NULL,
    failure_reason VARCHAR(100),
    ip_address VARCHAR(45),
    user_agent VARCHAR(500),
    session_id VARCHAR(100),
    request_id VARCHAR(100),
    trace_id VARCHAR(100),
    occurred_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_login_log_event_id UNIQUE (event_id)
);

CREATE INDEX idx_login_log_occurred_at ON login_log(occurred_at);
CREATE INDEX idx_login_log_auth_id ON login_log(auth_id);
CREATE INDEX idx_login_log_login_id ON login_log(login_id);
CREATE INDEX idx_login_log_result_occurred_at ON login_log(result, occurred_at);
CREATE INDEX idx_login_log_ip_address_occurred_at ON login_log(ip_address, occurred_at);

CREATE TABLE IF NOT EXISTS ticketing_detection_log (
    id BIGSERIAL PRIMARY KEY,
    event_id BIGINT NOT NULL,
    user_id VARCHAR(50) NOT NULL,
    session_key_hash VARCHAR(64) NOT NULL,
    detection_type VARCHAR(50) NOT NULL,
    trace_id VARCHAR(100),
    evidence JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ticketing_detection_log_session_type
        UNIQUE (event_id, user_id, session_key_hash, detection_type)
);

CREATE INDEX IF NOT EXISTS idx_ticketing_detection_log_event_occurred_at
    ON ticketing_detection_log(event_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_ticketing_detection_log_user_occurred_at
    ON ticketing_detection_log(user_id, occurred_at DESC);

CREATE TABLE IF NOT EXISTS ticketing_explanation (
    id BIGSERIAL PRIMARY KEY,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING_REVIEW',
    detection_log_id BIGINT NOT NULL REFERENCES ticketing_detection_log(id),
    explanation_requested_at TIMESTAMPTZ,
    reviewed_by VARCHAR(50),
    reviewed_at TIMESTAMPTZ,
    review_note TEXT,
    cancellation_reservation_id BIGINT,
    cancellation_target_selected_by VARCHAR(50),
    cancellation_target_selected_at TIMESTAMPTZ,
    current_round INTEGER NOT NULL DEFAULT 0 CHECK (current_round >= 0),
    CONSTRAINT chk_ticketing_explanation_status CHECK (status IN (
        'PENDING_REVIEW', 'DISMISSED', 'EXPLANATION_REQUESTED', 'EXPLANATION_SUBMITTED',
        'REEXPLANATION_REQUESTED', 'EXPLANATION_ACCEPTED', 'VIOLATION_CONFIRMED'
    ))
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_ticketing_explanation_detection_log
    ON ticketing_explanation(detection_log_id);
CREATE INDEX IF NOT EXISTS idx_ticketing_explanation_status
    ON ticketing_explanation(status, id DESC);

CREATE TABLE IF NOT EXISTS ticketing_explanation_sanction (
    case_id BIGINT PRIMARY KEY REFERENCES ticketing_explanation(id),
    reservation_id BIGINT NOT NULL,
    action VARCHAR(30) NOT NULL CHECK (action IN ('CANCEL_RESERVATION', 'CANCEL_AND_SUSPEND')),
    suspend_until DATE,
    requested_by VARCHAR(50) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL,
    cancellation_completed_at TIMESTAMPTZ,
    suspension_completed_at TIMESTAMPTZ,
    last_failure VARCHAR(300),
    suspension_requested_by VARCHAR(50),
    suspension_requested_at TIMESTAMPTZ,
    suspension_failure VARCHAR(300)
);

CREATE TABLE IF NOT EXISTS ticketing_explanation_submission (
    id BIGSERIAL PRIMARY KEY,
    case_id BIGINT NOT NULL REFERENCES ticketing_explanation(id),
    round_number INTEGER NOT NULL CHECK (round_number >= 0),
    body TEXT NOT NULL CHECK (char_length(body) BETWEEN 1 AND 5000),
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (case_id, round_number)
);

CREATE TABLE IF NOT EXISTS ticketing_explanation_attachment (
    id BIGSERIAL PRIMARY KEY,
    submission_id BIGINT NOT NULL REFERENCES ticketing_explanation_submission(id),
    storage_key VARCHAR(500) NOT NULL UNIQUE,
    original_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    content BYTEA
);
CREATE INDEX IF NOT EXISTS idx_ticketing_explanation_attachment_submission
    ON ticketing_explanation_attachment(submission_id, id);

CREATE TABLE IF NOT EXISTS ticketing_explanation_history (
    id BIGSERIAL PRIMARY KEY,
    case_id BIGINT NOT NULL REFERENCES ticketing_explanation(id),
    round_number INTEGER NOT NULL CHECK (round_number >= 0),
    action VARCHAR(30) NOT NULL CHECK (action IN ('REQUEST', 'SUBMIT', 'REQUEST_AGAIN', 'ACCEPT', 'REJECT', 'DISMISS')),
    actor_id VARCHAR(50) NOT NULL,
    note TEXT,
    detection_log_id BIGINT REFERENCES ticketing_detection_log(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((action IN ('REQUEST', 'REQUEST_AGAIN')) = (detection_log_id IS NOT NULL))
);
CREATE INDEX IF NOT EXISTS idx_ticketing_explanation_history_case
    ON ticketing_explanation_history(case_id, id);

CREATE TABLE IF NOT EXISTS notification_outbox (
    outbox_id BIGSERIAL PRIMARY KEY,
    producer VARCHAR(50) NOT NULL,
    payload TEXT NOT NULL,
    next_attempt_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_notification_outbox_ready
    ON notification_outbox (producer, next_attempt_at, outbox_id);
