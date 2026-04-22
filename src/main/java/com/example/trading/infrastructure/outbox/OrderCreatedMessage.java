package com.example.trading.infrastructure.outbox;

public record OrderCreatedMessage(Integer schemaVersion, Long outboxEventId, Long orderId, Long stockId) {}
