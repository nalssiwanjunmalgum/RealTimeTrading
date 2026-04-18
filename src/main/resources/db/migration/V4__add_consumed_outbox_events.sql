CREATE TABLE consumed_outbox_events (
    outbox_event_id BIGINT NOT NULL,
    consumed_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (outbox_event_id)
);
