package com.example.trading.infrastructure.outbox;

import com.example.trading.common.observability.ConsumeMatchingMetrics;
import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "trading.outbox", name = "transport", havingValue = "kafka")
@ConditionalOnServiceRole({"all", "matching"})
public class OrderCreatedKafkaConsumer {

    private static final int ORDER_CREATED_SCHEMA_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final OrderCreatedConsumerService consumerService;
    private final ConsumeMatchingMetrics consumeMatchingMetrics;
    private final String consumerGroup;

    public OrderCreatedKafkaConsumer(
            ObjectMapper objectMapper,
            OrderCreatedConsumerService consumerService,
            ConsumeMatchingMetrics consumeMatchingMetrics,
            @Value("${trading.outbox.kafka.consumer-group:matching-v1}") String consumerGroup) {
        this.objectMapper = objectMapper;
        this.consumerService = consumerService;
        this.consumeMatchingMetrics = consumeMatchingMetrics;
        this.consumerGroup = consumerGroup;
    }

    @KafkaListener(
            containerFactory = "orderCreatedKafkaListenerContainerFactory",
            topics = "${trading.outbox.kafka.order-created-topic:order.created.v1}",
            groupId = "${trading.outbox.kafka.consumer-group:matching-v1}",
            concurrency = "${trading.outbox.kafka.listener-concurrency:1}")
    public void consume(String payload, Acknowledgment acknowledgment) {
        long listenerStartedAtNs = System.nanoTime();
        try {
            OrderCreatedMessage message;
            long deserializeStartedAtNs = System.nanoTime();
            try {
                message = objectMapper.readValue(payload, OrderCreatedMessage.class);
            } finally {
                consumeMatchingMetrics.recordConsumeDeserializeDuration(System.nanoTime() - deserializeStartedAtNs);
            }
            validateSchema(message);
            consumerService.consume(consumerGroup, message);
            long ackStartedAtNs = System.nanoTime();
            acknowledgment.acknowledge();
            consumeMatchingMetrics.recordConsumeAckDuration(System.nanoTime() - ackStartedAtNs);
            consumeMatchingMetrics.recordConsumeListenerTotal("success", System.nanoTime() - listenerStartedAtNs);
        } catch (JsonProcessingException exception) {
            consumeMatchingMetrics.recordConsumeListenerTotal("error", System.nanoTime() - listenerStartedAtNs);
            throw new IllegalStateException("failed to deserialize orderCreated message", exception);
        } catch (RuntimeException exception) {
            consumeMatchingMetrics.recordConsumeListenerTotal("error", System.nanoTime() - listenerStartedAtNs);
            throw exception;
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
