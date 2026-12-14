CREATE TABLE IF NOT EXISTS notification_outbox (
    outbox_id BIGSERIAL PRIMARY KEY,
    producer VARCHAR(50) NOT NULL,
    payload TEXT NOT NULL,
    next_attempt_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_notification_outbox_ready
    ON notification_outbox (producer, next_attempt_at, outbox_id);
