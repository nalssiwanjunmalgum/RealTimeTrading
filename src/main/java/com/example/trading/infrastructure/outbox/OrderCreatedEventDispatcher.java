package com.example.trading.infrastructure.outbox;

public interface OrderCreatedEventDispatcher {

    void dispatch(Long outboxEventId, Long orderId, Long stockId);
}
