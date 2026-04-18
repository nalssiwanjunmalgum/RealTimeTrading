package com.example.trading.infrastructure.outbox;

import com.example.trading.common.domain.ResourceNotFoundException;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCreatedEventProcessor {

    private final OutboxEventJpaRepository outboxEvents;
    private final OrderCreatedEventDispatcher dispatcher;
    private final Clock clock;

    public OrderCreatedEventProcessor(
            OutboxEventJpaRepository outboxEvents,
            OrderCreatedEventDispatcher dispatcher,
            Clock clock) {
        this.outboxEvents = outboxEvents;
        this.dispatcher = dispatcher;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long outboxEventId) {
        OutboxEventJpaEntity event = outboxEvents.findById(outboxEventId)
                .orElseThrow(() -> new ResourceNotFoundException("outbox event not found: " + outboxEventId));
        if (event.getStatus() != OutboxEventStatus.PENDING) {
            return;
        }
        if (!"ORDER_CREATED".equals(event.getEventType())) {
            event.markPublished(Instant.now(clock));
            return;
        }
        Long orderId = Long.parseLong(event.getPayload());
        dispatcher.dispatch(event.getId(), orderId);
        event.markPublished(Instant.now(clock));
    }
}
