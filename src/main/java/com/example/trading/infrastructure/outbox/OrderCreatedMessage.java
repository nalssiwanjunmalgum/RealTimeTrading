package com.example.trading.infrastructure.outbox;

public record OrderCreatedMessage(Long outboxEventId, Long orderId) {}
