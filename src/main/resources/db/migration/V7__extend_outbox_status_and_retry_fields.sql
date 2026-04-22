ALTER TABLE outbox_events
    ADD COLUMN attempt_count INT NOT NULL DEFAULT 0;

ALTER TABLE outbox_events
    ADD COLUMN next_attempt_at TIMESTAMP(6) NULL;

ALTER TABLE outbox_events
    ADD COLUMN last_error_code VARCHAR(100) NULL;

ALTER TABLE outbox_events
    ADD COLUMN last_error_message VARCHAR(500) NULL;
