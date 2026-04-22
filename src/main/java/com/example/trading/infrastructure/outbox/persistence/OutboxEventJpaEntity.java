package com.example.trading.infrastructure.outbox.persistence;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEventJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "aggregate_type", nullable = false, length = 50)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private Long aggregateId;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(nullable = false, length = 255)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboxEventStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "last_error_code", length = 100)
    private String lastErrorCode;

    @Column(name = "last_error_message", length = 500)
    private String lastErrorMessage;

    protected OutboxEventJpaEntity() {}

    public OutboxEventJpaEntity(
            String aggregateType,
            Long aggregateId,
            String eventType,
            String payload,
            OutboxEventStatus status,
            Instant createdAt,
            Instant publishedAt,
            int attemptCount,
            Instant nextAttemptAt,
            String lastErrorCode,
            String lastErrorMessage) {
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = status;
        this.createdAt = createdAt;
        this.publishedAt = publishedAt;
        this.attemptCount = attemptCount;
        this.nextAttemptAt = nextAttemptAt;
        this.lastErrorCode = lastErrorCode;
        this.lastErrorMessage = lastErrorMessage;
    }

    public static OutboxEventJpaEntity orderCreated(Long orderId, Instant createdAt) {
        return new OutboxEventJpaEntity(
                "ORDER",
                orderId,
                "ORDER_CREATED",
                Long.toString(orderId),
                OutboxEventStatus.PENDING,
                createdAt,
                null,
                0,
                null,
                null,
                null);
    }

    public Long getId() {
        return id;
    }

    public String getEventType() {
        return eventType;
    }

    public String getPayload() {
        return payload;
    }

    public OutboxEventStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public void markPublished(Instant publishedAt) {
        this.status = OutboxEventStatus.PUBLISHED;
        this.publishedAt = publishedAt;
        this.nextAttemptAt = null;
        this.lastErrorCode = null;
        this.lastErrorMessage = null;
    }

    public void markRetryableFailed(String errorCode, String errorMessage, Instant nextAttemptAt) {
        this.status = OutboxEventStatus.RETRYABLE_FAILED;
        this.attemptCount += 1;
        this.nextAttemptAt = nextAttemptAt;
        this.lastErrorCode = errorCode;
        this.lastErrorMessage = truncateErrorMessage(errorMessage);
    }

    public void markDlqSent(String errorCode, String errorMessage) {
        this.status = OutboxEventStatus.DLQ_SENT;
        this.lastErrorCode = errorCode;
        this.lastErrorMessage = truncateErrorMessage(errorMessage);
        this.nextAttemptAt = null;
    }

    public void markFatalFailed(String errorCode, String errorMessage) {
        this.status = OutboxEventStatus.FATAL_FAILED;
        this.lastErrorCode = errorCode;
        this.lastErrorMessage = truncateErrorMessage(errorMessage);
        this.nextAttemptAt = null;
    }

    private static String truncateErrorMessage(String message) {
        if (message == null) {
            return null;
        }
        if (message.length() <= 500) {
            return message;
        }
        return message.substring(0, 500);
    }
}
