package com.example.trading.infrastructure.outbox;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "trading.outbox", name = "transport", havingValue = "kafka")
public class KafkaOrderCreatedEventDispatcher implements OrderCreatedEventDispatcher {

    private static final int ORDER_CREATED_SCHEMA_VERSION = 1;

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String orderCreatedTopic;
    private final Duration publishTimeout;

    public KafkaOrderCreatedEventDispatcher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${trading.outbox.kafka.order-created-topic:order.created.v1}") String orderCreatedTopic,
            @Value("${trading.outbox.kafka.publish-timeout-ms:3000}") long publishTimeoutMillis) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.orderCreatedTopic = orderCreatedTopic;
        this.publishTimeout = Duration.ofMillis(publishTimeoutMillis);
    }

    @Override
    public void dispatch(Long outboxEventId, Long orderId, Long stockId) {
        try {
            String payload = objectMapper.writeValueAsString(new OrderCreatedMessage(
                    ORDER_CREATED_SCHEMA_VERSION, outboxEventId, orderId, stockId));
            kafkaTemplate.send(orderCreatedTopic, stockId.toString(), payload)
                    .get(publishTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (JsonProcessingException exception) {
            throw new FatalOutboxPublishException("failed to serialize orderCreated message", exception);
        } catch (TimeoutException | KafkaException exception) {
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to kafka", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new RetryableOutboxPublishException("kafka publish interrupted", exception);
        } catch (ExecutionException exception) {
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to kafka", exception);
        } catch (Exception exception) {
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to kafka", exception);
        }
    }
}
