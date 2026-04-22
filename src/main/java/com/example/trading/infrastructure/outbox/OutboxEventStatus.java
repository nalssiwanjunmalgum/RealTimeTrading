package com.example.trading.infrastructure.outbox;

public enum OutboxEventStatus {
    PENDING,
    RETRYABLE_FAILED,
    PUBLISHED,
    DLQ_SENT,
    FATAL_FAILED
}
