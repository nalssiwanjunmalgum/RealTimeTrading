package com.example.trading.infrastructure.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "trading.outbox", name = "transport", havingValue = "kafka")
public class OrderCreatedKafkaConsumer {

    private static final int ORDER_CREATED_SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final OrderCreatedConsumerService consumerService;
    private final String consumerGroup;

    public OrderCreatedKafkaConsumer(
            ObjectMapper objectMapper,
            OrderCreatedConsumerService consumerService,
            @Value("${trading.outbox.kafka.consumer-group:matching-v1}") String consumerGroup) {
        this.objectMapper = objectMapper;
        this.consumerService = consumerService;
        this.consumerGroup = consumerGroup;
    }

    @KafkaListener(
            topics = "${trading.outbox.kafka.order-created-topic:order.created.v1}",
            groupId = "${trading.outbox.kafka.consumer-group:matching-v1}")
    public void consume(String payload) {
        try {
            OrderCreatedMessage message = objectMapper.readValue(payload, OrderCreatedMessage.class);
            validateSchema(message);
            consumerService.consume(consumerGroup, message);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("failed to deserialize orderCreated message", exception);
        }
    }

    private static void validateSchema(OrderCreatedMessage message) {
        if (message.schemaVersion() == null || message.schemaVersion() != ORDER_CREATED_SCHEMA_VERSION) {
            throw new IllegalArgumentException("unsupported orderCreated schema version");
        }
        if (message.outboxEventId() == null || message.orderId() == null || message.stockId() == null) {
            throw new IllegalArgumentException("invalid orderCreated message");
        }
    }
}
