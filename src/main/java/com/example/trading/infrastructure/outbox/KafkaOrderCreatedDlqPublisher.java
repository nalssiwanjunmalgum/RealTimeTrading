package com.example.trading.infrastructure.outbox;

import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "trading.outbox", name = "transport", havingValue = "kafka")
@ConditionalOnServiceRole({"all", "order"})
public class KafkaOrderCreatedDlqPublisher implements OrderCreatedDlqPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final OutboxRelayMetrics relayMetrics;
    private final String dlqTopic;
    private final Duration publishTimeout;

    public KafkaOrderCreatedDlqPublisher(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            OutboxRelayMetrics relayMetrics,
            @Value("${trading.outbox.kafka.order-created-dlq-topic:order.created.v1.dlq}") String dlqTopic,
            @Value("${trading.outbox.kafka.publish-timeout-ms:3000}") long publishTimeoutMillis) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.relayMetrics = relayMetrics;
        this.dlqTopic = dlqTopic;
        this.publishTimeout = Duration.ofMillis(publishTimeoutMillis);
    }

    @Override
    public void publish(OrderCreatedDlqMessage message) {
        long startedAtNs = System.nanoTime();
        try {
            String payload = objectMapper.writeValueAsString(message);
            String key = message.stockId() == null ? "unknown-stock" : message.stockId().toString();
            kafkaTemplate.send(dlqTopic, key, payload).get(publishTimeout.toMillis(), TimeUnit.MILLISECONDS);
            relayMetrics.recordPublishDispatch("dlq_published", System.nanoTime() - startedAtNs);
        } catch (JsonProcessingException exception) {
            relayMetrics.recordPublishDispatch("dlq_fatal_failed", System.nanoTime() - startedAtNs);
            throw new FatalOutboxPublishException("failed to serialize orderCreated dlq message", exception);
        } catch (TimeoutException | KafkaException exception) {
            relayMetrics.recordPublishDispatch("dlq_retryable_failed", System.nanoTime() - startedAtNs);
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to dlq", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            relayMetrics.recordPublishDispatch("dlq_retryable_failed", System.nanoTime() - startedAtNs);
            throw new RetryableOutboxPublishException("dlq publish interrupted", exception);
        } catch (ExecutionException exception) {
            relayMetrics.recordPublishDispatch("dlq_retryable_failed", System.nanoTime() - startedAtNs);
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to dlq", exception);
        } catch (Exception exception) {
            relayMetrics.recordPublishDispatch("dlq_retryable_failed", System.nanoTime() - startedAtNs);
            throw new RetryableOutboxPublishException("failed to publish orderCreated event to dlq", exception);
        }
    }
}
