package com.example.trading.infrastructure.outbox;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

@ExtendWith(MockitoExtension.class)
class KafkaOrderCreatedDlqPublisherTest {

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Mock
    private ObjectMapper objectMapper;

    private OutboxRelayMetrics relayMetrics;
    private KafkaOrderCreatedDlqPublisher publisher;

    @BeforeEach
    void setUp() {
        relayMetrics = new OutboxRelayMetrics(new SimpleMeterRegistry());
        publisher =
                new KafkaOrderCreatedDlqPublisher(kafkaTemplate, objectMapper, relayMetrics, "order.created.v1.dlq", 3000);
    }

    @Test
    void publishMustThrowFatalWhenSerializationFails() throws Exception {
        OrderCreatedDlqMessage message = message();
        when(objectMapper.writeValueAsString(message)).thenThrow(new JsonProcessingException("broken json") {});

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(FatalOutboxPublishException.class)
                .hasMessageContaining("serialize");
    }

    @Test
    void publishMustThrowRetryableWhenKafkaSendTimesOut() throws Exception {
        OrderCreatedDlqMessage message = message();
        when(objectMapper.writeValueAsString(message)).thenReturn("{\"ok\":true}");
        CompletableFuture<SendResult<String, String>> failed = new CompletableFuture<>();
        failed.completeExceptionally(new TimeoutException("timeout"));
        when(kafkaTemplate.send("order.created.v1.dlq", "100", "{\"ok\":true}")).thenReturn(failed);

        assertThatThrownBy(() -> publisher.publish(message))
                .isInstanceOf(RetryableOutboxPublishException.class)
                .hasMessageContaining("dlq");
    }

    private static OrderCreatedDlqMessage message() {
        return new OrderCreatedDlqMessage(
                1L,
                1,
                10L,
                100L,
                "order.created.v1",
                null,
                null,
                "matching-v1",
                "PUBLISH_RETRY_EXHAUSTED",
                "timeout",
                5,
                java.time.Instant.parse("2026-04-27T00:00:00Z"),
                "{\"orderId\":10}");
    }
}
