package com.example.trading.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import com.example.trading.order.infrastructure.persistence.OrderJpaEntity;
import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderCreatedEventProcessorTest {

    @Mock
    private OutboxEventJpaRepository outboxEvents;

    @Mock
    private OrderJpaRepository orders;

    @Mock
    private OrderCreatedEventDispatcher dispatcher;

    @Mock
    private OrderJpaEntity order;

    private Clock fixedClock;
    private OrderCreatedEventProcessor processor;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-04-21T00:00:00Z"), ZoneOffset.UTC);
        processor = new OrderCreatedEventProcessor(outboxEvents, orders, dispatcher, fixedClock, 5);
        when(order.getStockId()).thenReturn(100L);
    }

    @Test
    void processMustMoveToRetryableFailedOnRetryablePublishError() {
        OutboxEventJpaEntity event = pendingEvent(0);
        when(outboxEvents.findById(1L)).thenReturn(Optional.of(event));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        doThrow(new RetryableOutboxPublishException("broker down", null))
                .when(dispatcher).dispatch(null, 10L, 100L);

        processor.process(1L);

        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.RETRYABLE_FAILED);
        assertThat(event.getAttemptCount()).isEqualTo(1);
    }

    @Test
    void processMustMoveToDlqSentWhenRetryCountExceeded() {
        OutboxEventJpaEntity event = pendingEvent(4);
        when(outboxEvents.findById(1L)).thenReturn(Optional.of(event));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        doThrow(new RetryableOutboxPublishException("timeout", null))
                .when(dispatcher).dispatch(null, 10L, 100L);

        processor.process(1L);

        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.DLQ_SENT);
        assertThat(event.getAttemptCount()).isEqualTo(4);
    }

    @Test
    void processMustMoveToFatalFailedOnFatalPublishError() {
        OutboxEventJpaEntity event = pendingEvent(0);
        when(outboxEvents.findById(1L)).thenReturn(Optional.of(event));
        when(orders.findById(10L)).thenReturn(Optional.of(order));
        doThrow(new FatalOutboxPublishException("serialization failed", null))
                .when(dispatcher).dispatch(null, 10L, 100L);

        processor.process(1L);

        assertThat(event.getStatus()).isEqualTo(OutboxEventStatus.FATAL_FAILED);
        assertThat(event.getAttemptCount()).isEqualTo(0);
    }

    private static OutboxEventJpaEntity pendingEvent(int attemptCount) {
        return new OutboxEventJpaEntity(
                "ORDER",
                10L,
                "ORDER_CREATED",
                "10",
                OutboxEventStatus.PENDING,
                Instant.parse("2026-04-20T00:00:00Z"),
                null,
                attemptCount,
                null,
                null,
                null);
    }
}

