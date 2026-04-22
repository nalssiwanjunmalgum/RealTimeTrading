package com.example.trading.infrastructure.outbox;

import com.example.trading.common.domain.ResourceNotFoundException;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import com.example.trading.order.infrastructure.persistence.OrderJpaEntity;
import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderCreatedEventProcessor {

    private final OutboxEventJpaRepository outboxEvents;
    private final OrderJpaRepository orders;
    private final OrderCreatedEventDispatcher dispatcher;
    private final Clock clock;
    private final int maxRetryAttempts;

    public OrderCreatedEventProcessor(
            OutboxEventJpaRepository outboxEvents,
            OrderJpaRepository orders,
            OrderCreatedEventDispatcher dispatcher,
            Clock clock,
            @Value("${trading.outbox.kafka.max-retry-attempts:5}") int maxRetryAttempts) {
        this.outboxEvents = outboxEvents;
        this.orders = orders;
        this.dispatcher = dispatcher;
        this.clock = clock;
        this.maxRetryAttempts = maxRetryAttempts;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void process(Long outboxEventId) {
        OutboxEventJpaEntity event = outboxEvents.findById(outboxEventId)
                .orElseThrow(() -> new ResourceNotFoundException("outbox event not found: " + outboxEventId));
        if (event.getStatus() != OutboxEventStatus.PENDING
                && event.getStatus() != OutboxEventStatus.RETRYABLE_FAILED) {
            return;
        }
        if (!"ORDER_CREATED".equals(event.getEventType())) {
            event.markPublished(Instant.now(clock));
            return;
        }
        Long orderId = Long.parseLong(event.getPayload());
        OrderJpaEntity order = orders.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("order not found: " + orderId));
        try {
            dispatcher.dispatch(event.getId(), orderId, order.getStockId());
            event.markPublished(Instant.now(clock));
        } catch (FatalOutboxPublishException exception) {
            event.markFatalFailed("PUBLISH_FATAL", exception.getMessage());
        } catch (RetryableOutboxPublishException exception) {
            int nextAttempt = event.getAttemptCount() + 1;
            if (nextAttempt >= maxRetryAttempts) {
                event.markDlqSent("PUBLISH_RETRY_EXHAUSTED", exception.getMessage());
                return;
            }
            long delaySeconds = retryBackoffSeconds(nextAttempt);
            event.markRetryableFailed(
                    "PUBLISH_RETRYABLE",
                    exception.getMessage(),
                    Instant.now(clock).plusSeconds(delaySeconds));
        }
    }

    private static long retryBackoffSeconds(int attempt) {
        long backoff = 1L << Math.max(0, attempt - 1);
        return Math.min(backoff, 16L);
    }
}
