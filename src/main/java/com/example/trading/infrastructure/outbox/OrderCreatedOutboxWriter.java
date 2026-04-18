package com.example.trading.infrastructure.outbox;

import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCreatedOutboxWriter {

    private final OutboxEventJpaRepository outboxEvents;

    public OrderCreatedOutboxWriter(OutboxEventJpaRepository outboxEvents) {
        this.outboxEvents = outboxEvents;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void appendOrderCreated(Long orderId, Instant createdAt) {
        outboxEvents.save(OutboxEventJpaEntity.orderCreated(orderId, createdAt));
    }
}
