ALTER TABLE consumed_outbox_events
    ADD COLUMN consumer_group VARCHAR(100) NOT NULL DEFAULT 'matching-v1';

ALTER TABLE consumed_outbox_events
    DROP PRIMARY KEY;

ALTER TABLE consumed_outbox_events
    ADD PRIMARY KEY (consumer_group, outbox_event_id);
