package com.example.trading.infrastructure.outbox.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "consumed_outbox_events")
public class ConsumedOutboxEventJpaEntity {

    @EmbeddedId
    private ConsumedOutboxEventId id;

    @Column(name = "consumed_at", nullable = false)
    private Instant consumedAt;

    protected ConsumedOutboxEventJpaEntity() {}

    public ConsumedOutboxEventJpaEntity(String consumerGroup, Long outboxEventId, Instant consumedAt) {
        this.id = new ConsumedOutboxEventId(consumerGroup, outboxEventId);
        this.consumedAt = consumedAt;
    }

    public ConsumedOutboxEventId getId() {
        return id;
    }

    public String getConsumerGroup() {
        return id.getConsumerGroup();
    }

    public Long getOutboxEventId() {
        return id.getOutboxEventId();
    }
}
