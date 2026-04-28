package com.example.trading.infrastructure.outbox;

public interface OrderCreatedDlqPublisher {

    void publish(OrderCreatedDlqMessage message);
}
