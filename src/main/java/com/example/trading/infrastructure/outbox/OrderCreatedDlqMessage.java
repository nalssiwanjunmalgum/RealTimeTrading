package com.example.trading.infrastructure.outbox;

import java.time.Instant;

public record OrderCreatedDlqMessage(
        Long eventId,
        Integer schemaVersion,
        Long orderId,
        Long stockId,
        String originalTopic,
        Integer originalPartition,
        Long originalOffset,
        String consumerGroup,
        String errorType,
        String errorMessage,
        Integer retryCount,
        Instant failedAt,
        String originalPayload) {}
