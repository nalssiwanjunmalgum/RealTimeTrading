package com.example.trading.runtime;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.infrastructure.outbox.KafkaOrderCreatedEventDispatcher;
import com.example.trading.infrastructure.outbox.OrderCreatedConsumerService;
import com.example.trading.infrastructure.outbox.OrderCreatedEventProcessor;
import com.example.trading.infrastructure.outbox.OrderCreatedKafkaConsumer;
import com.example.trading.infrastructure.outbox.OrderCreatedOutboxRelay;
import com.example.trading.matching.application.MatchingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@TestPropertySource(properties = {
    "trading.runtime.mode=split",
    "trading.service.role=matching",
    "trading.outbox.transport=kafka",
    "spring.kafka.bootstrap-servers=localhost:9092,localhost:9094,localhost:9096"
})
class MatchingRoleSplitSmokeTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Test
    void matchingRoleLoadsMatchingBoundaryBeansAndExcludesOrderRelayBoundaryBeans() {
        assertThat(applicationContext.getBean(OrderCreatedKafkaConsumer.class)).isNotNull();
        assertThat(applicationContext.getBean(OrderCreatedConsumerService.class)).isNotNull();
        assertThat(applicationContext.getBean(MatchingService.class)).isNotNull();

        assertThat(applicationContext.getBeansOfType(KafkaOrderCreatedEventDispatcher.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(OrderCreatedEventProcessor.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(OrderCreatedOutboxRelay.class)).isEmpty();
    }
}
