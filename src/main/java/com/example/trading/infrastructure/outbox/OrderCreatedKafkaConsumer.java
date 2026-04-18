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
            consumerService.consume(consumerGroup, message);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("failed to deserialize orderCreated message", exception);
        }
    }
}
