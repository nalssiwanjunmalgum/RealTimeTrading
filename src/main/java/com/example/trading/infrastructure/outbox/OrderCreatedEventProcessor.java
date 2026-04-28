package com.example.trading.infrastructure.outbox;

import com.example.trading.common.runtime.ConditionalOnServiceRole;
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
@ConditionalOnServiceRole({"all", "order"})
public class OrderCreatedEventProcessor {

    private final OutboxEventJpaRepository outboxEvents;
    private final OrderJpaRepository orders;
    private final OrderCreatedEventDispatcher dispatcher;
    private final OrderCreatedDlqPublisher dlqPublisher;
    private final OutboxRelayMetrics relayMetrics;
    private final Clock clock;
    private final int maxRetryAttempts;
    private final String orderCreatedTopic;
    private final String consumerGroup;

    public OrderCreatedEventProcessor(
            OutboxEventJpaRepository outboxEvents,
            OrderJpaRepository orders,
            OrderCreatedEventDispatcher dispatcher,
            OrderCreatedDlqPublisher dlqPublisher,
            OutboxRelayMetrics relayMetrics,
            Clock clock,
            @Value("${trading.outbox.kafka.max-retry-attempts:5}") int maxRetryAttempts,
            @Value("${trading.outbox.kafka.order-created-topic:order.created.v1}") String orderCreatedTopic,
            @Value("${trading.outbox.kafka.consumer-group:matching-v1}") String consumerGroup) {
        this.outboxEvents = outboxEvents;
        this.orders = orders;
        this.dispatcher = dispatcher;
        this.dlqPublisher = dlqPublisher;
        this.relayMetrics = relayMetrics;
        this.clock = clock;
        this.maxRetryAttempts = maxRetryAttempts;
        this.orderCreatedTopic = orderCreatedTopic;
        this.consumerGroup = consumerGroup;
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
            relayMetrics.recordStatusTransition("PUBLISHED");
            return;
        }
        Long orderId = Long.parseLong(event.getPayload());
        OrderJpaEntity order = orders.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("order not found: " + orderId));
        try {
            dispatcher.dispatch(event.getId(), orderId, order.getStockId());
            event.markPublished(Instant.now(clock));
            relayMetrics.recordStatusTransition("PUBLISHED");
        } catch (FatalOutboxPublishException exception) {
            event.markFatalFailed("PUBLISH_FATAL", exception.getMessage());
            relayMetrics.recordStatusTransition("FATAL_FAILED");
        } catch (RetryableOutboxPublishException exception) {
            int nextAttempt = event.getAttemptCount() + 1;
            if (nextAttempt >= maxRetryAttempts) {
                publishToDlqAndMarkStatus(event, orderId, order.getStockId(), exception.getMessage(), nextAttempt);
                return;
            }
            long delaySeconds = retryBackoffSeconds(nextAttempt);
            event.markRetryableFailed(
                    "PUBLISH_RETRYABLE",
                    exception.getMessage(),
                    Instant.now(clock).plusSeconds(delaySeconds));
            relayMetrics.recordStatusTransition("RETRYABLE_FAILED");
        }
    }

    private void publishToDlqAndMarkStatus(
            OutboxEventJpaEntity event,
            Long orderId,
            Long stockId,
            String errorMessage,
            int retryCount) {
        try {
            dlqPublisher.publish(new OrderCreatedDlqMessage(
                    event.getId(),
                    1,
                    orderId,
                    stockId,
                    orderCreatedTopic,
                    null,
                    null,
                    consumerGroup,
                    "PUBLISH_RETRY_EXHAUSTED",
                    errorMessage,
                    retryCount,
                    Instant.now(clock),
                    event.getPayload()));
            event.markDlqSent("PUBLISH_RETRY_EXHAUSTED", errorMessage);
            relayMetrics.recordStatusTransition("DLQ_SENT");
        } catch (FatalOutboxPublishException exception) {
            event.markFatalFailed("DLQ_PUBLISH_FATAL", exception.getMessage());
            relayMetrics.recordStatusTransition("FATAL_FAILED");
        } catch (RetryableOutboxPublishException exception) {
            long delaySeconds = retryBackoffSeconds(retryCount);
            event.markRetryableFailed(
                    "DLQ_PUBLISH_RETRYABLE",
                    exception.getMessage(),
                    Instant.now(clock).plusSeconds(delaySeconds));
            relayMetrics.recordStatusTransition("RETRYABLE_FAILED");
        }
    }

    private static long retryBackoffSeconds(int attempt) {
        long backoff = 1L << Math.max(0, attempt - 1);
        return Math.min(backoff, 16L);
    }
}
