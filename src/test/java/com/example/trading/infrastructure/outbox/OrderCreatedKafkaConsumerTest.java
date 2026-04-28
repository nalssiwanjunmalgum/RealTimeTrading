package com.example.trading.infrastructure.outbox;

import com.example.trading.common.observability.ConsumeMatchingMetrics;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

@ExtendWith(MockitoExtension.class)
class OrderCreatedKafkaConsumerTest {

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private OrderCreatedConsumerService consumerService;

    @Mock
    private Acknowledgment acknowledgment;

    private ConsumeMatchingMetrics consumeMatchingMetrics;
    private OrderCreatedKafkaConsumer consumer;

    @BeforeEach
    void setUp() {
        consumeMatchingMetrics = new ConsumeMatchingMetrics(new SimpleMeterRegistry());
        consumer = new OrderCreatedKafkaConsumer(objectMapper, consumerService, consumeMatchingMetrics, "matching-v1");
    }

    @Test
    void consumeMustAcknowledgeAfterSuccessfulDbProcessing() throws Exception {
        OrderCreatedMessage message = new OrderCreatedMessage(1, 11L, 22L, 33L);
        when(objectMapper.readValue("payload", OrderCreatedMessage.class)).thenReturn(message);

        consumer.consume("payload", acknowledgment);

        verify(consumerService).consume("matching-v1", message);
        verify(acknowledgment).acknowledge();
    }

    @Test
    void consumeMustNotAcknowledgeWhenBusinessProcessingFails() throws Exception {
        OrderCreatedMessage message = new OrderCreatedMessage(1, 11L, 22L, 33L);
        when(objectMapper.readValue("payload", OrderCreatedMessage.class)).thenReturn(message);
        org.mockito.Mockito.doThrow(new IllegalStateException("db failed"))
                .when(consumerService).consume("matching-v1", message);

        assertThatThrownBy(() -> consumer.consume("payload", acknowledgment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("db failed");
        verify(acknowledgment, never()).acknowledge();
    }

    @Test
    void consumeMustThrowIllegalStateWhenDeserializationFails() throws Exception {
        when(objectMapper.readValue("payload", OrderCreatedMessage.class))
                .thenThrow(new JsonProcessingException("invalid json") {});

        assertThatThrownBy(() -> consumer.consume("payload", acknowledgment))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("failed to deserialize");
        verify(acknowledgment, never()).acknowledge();
    }
}
