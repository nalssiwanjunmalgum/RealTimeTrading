package com.example.trading.infrastructure.outbox.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class ConsumedOutboxEventId implements Serializable {

    @Column(name = "consumer_group", nullable = false, length = 100)
    private String consumerGroup;

    @Column(name = "outbox_event_id", nullable = false)
    private Long outboxEventId;

    protected ConsumedOutboxEventId() {}

    public ConsumedOutboxEventId(String consumerGroup, Long outboxEventId) {
        this.consumerGroup = consumerGroup;
        this.outboxEventId = outboxEventId;
    }

    public String getConsumerGroup() {
        return consumerGroup;
    }

    public Long getOutboxEventId() {
        return outboxEventId;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof ConsumedOutboxEventId that)) {
            return false;
        }
        return Objects.equals(consumerGroup, that.consumerGroup)
                && Objects.equals(outboxEventId, that.outboxEventId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(consumerGroup, outboxEventId);
    }
}
