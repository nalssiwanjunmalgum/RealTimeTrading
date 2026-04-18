package com.example.trading.infrastructure.outbox;

import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaRepository;
import com.example.trading.matching.application.MatchingService;
import java.time.Clock;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCreatedConsumerService {

    private final ConsumedOutboxEventJpaRepository consumedEvents;
    private final MatchingService matchingService;
    private final Clock clock;

    public OrderCreatedConsumerService(
            ConsumedOutboxEventJpaRepository consumedEvents,
            MatchingService matchingService,
            Clock clock) {
        this.consumedEvents = consumedEvents;
        this.matchingService = matchingService;
        this.clock = clock;
    }

    @Transactional
    public void consume(String consumerGroup, OrderCreatedMessage message) {
        try {
            consumedEvents.save(new ConsumedOutboxEventJpaEntity(
                    consumerGroup, message.outboxEventId(), Instant.now(clock)));
        } catch (DataIntegrityViolationException exception) {
            return;
        }
        matchingService.matchByOrderId(message.orderId());
    }
}
