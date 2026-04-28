package com.example.trading.infrastructure.outbox;

import com.example.trading.common.observability.CountedFailure;
import com.example.trading.common.observability.ConsumeMatchingMetrics;
import com.example.trading.common.observability.MeasuredOperation;
import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaRepository;
import com.example.trading.matching.application.MatchingService;
import java.time.Clock;
import java.time.Instant;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnServiceRole({"all", "matching"})
public class OrderCreatedConsumerService {

    private final ConsumedOutboxEventJpaRepository consumedEvents;
    private final MatchingService matchingService;
    private final ConsumeMatchingMetrics consumeMatchingMetrics;
    private final Clock clock;

    public OrderCreatedConsumerService(
            ConsumedOutboxEventJpaRepository consumedEvents,
            MatchingService matchingService,
            ConsumeMatchingMetrics consumeMatchingMetrics,
            Clock clock) {
        this.consumedEvents = consumedEvents;
        this.matchingService = matchingService;
        this.consumeMatchingMetrics = consumeMatchingMetrics;
        this.clock = clock;
    }

    @Transactional
    @MeasuredOperation(metric = "trading.consume.tx.duration.aspect", component = "order-created-consumer-service")
    @CountedFailure(metric = "trading.consume.tx.failures", component = "order-created-consumer-service")
    public void consume(String consumerGroup, OrderCreatedMessage message) {
        long txStartedAtNs = System.nanoTime();
        boolean success = false;
        try {
            long dedupeStartedAtNs = System.nanoTime();
            try {
                consumedEvents.save(new ConsumedOutboxEventJpaEntity(
                        consumerGroup, message.outboxEventId(), Instant.now(clock)));
            } finally {
                consumeMatchingMetrics.recordConsumeDedupeInsertDuration(System.nanoTime() - dedupeStartedAtNs);
            }
        } catch (DataIntegrityViolationException exception) {
            consumeMatchingMetrics.incrementConsumeDedupeDuplicate();
            success = true;
            consumeMatchingMetrics.recordConsumeTxDuration("success", System.nanoTime() - txStartedAtNs);
            return;
        }
        long matchingStartedAtNs = System.nanoTime();
        try {
            matchingService.matchByOrderId(message.orderId());
            consumeMatchingMetrics.recordConsumeMatchingCallDuration("success", System.nanoTime() - matchingStartedAtNs);
            success = true;
        } catch (RuntimeException exception) {
            consumeMatchingMetrics.recordConsumeMatchingCallDuration("error", System.nanoTime() - matchingStartedAtNs);
            throw exception;
        } finally {
            consumeMatchingMetrics.recordConsumeTxDuration(success ? "success" : "error", System.nanoTime() - txStartedAtNs);
        }
    }
}
