package com.example.trading.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
import com.example.trading.infrastructure.outbox.OrderCreatedMessage;
import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaRepository;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import com.example.trading.order.infrastructure.persistence.OrderJpaEntity;
import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaRepository;
import com.example.trading.realtime.application.RealtimeUpdatePublisher;
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@EmbeddedKafka(partitions = 1, topics = "order.created.v1")
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:orderkafka;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
    "trading.auth.jwt-secret=test-secret-for-order-kafka",
    "trading.outbox.transport=kafka",
    "trading.outbox.relay-initial-delay-ms=50",
    "trading.outbox.relay-fixed-delay-ms=50",
    "trading.outbox.kafka.order-created-topic=order.created.v1",
    "trading.outbox.kafka.consumer-group=matching-kafka-test",
    "trading.outbox.kafka.publish-timeout-ms=3000"
})
class OrderKafkaRelayIntegrationTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserJpaRepository users;

    @Autowired
    private PortfolioJpaRepository portfolios;

    @Autowired
    private PortfolioStockJpaRepository portfolioStocks;

    @Autowired
    private StockJpaRepository stocks;

    @Autowired
    private OrderJpaRepository orders;

    @Autowired
    private TradeJpaRepository trades;

    @Autowired
    private OutboxEventJpaRepository outboxEvents;

    @Autowired
    private ConsumedOutboxEventJpaRepository consumedEvents;

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private KafkaListenerEndpointRegistry listenerEndpointRegistry;

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @Test
    void kafkaRelayMustPublishOutboxAndConsumerMustMatch() throws Exception {
        // 시나리오: Kafka consumer가 파티션 할당 전에 메시지를 놓치지 않도록 리스너 준비 완료를 보장한다.
        for (MessageListenerContainer listenerContainer : listenerEndpointRegistry.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(listenerContainer, 1);
        }

        Instant now = Instant.parse("2026-04-17T00:00:00Z");
        UserJpaEntity seller = users.save(new UserJpaEntity("kafka-seller@example.com", "hash", "Seller", now, now));
        UserJpaEntity buyer = users.save(new UserJpaEntity("kafka-buyer@example.com", "hash", "Buyer", now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity("KAFKA1", "Kafka One", money("90.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 20, 0, money("80.0000"), now));

        OrderView sell = orderService.create(new CreateOrderCommand(
                seller.getId(), stock.getId(), OrderSide.SELL, OrderType.LIMIT, money("100.0000"), 10));
        OrderView buy = orderService.create(new CreateOrderCommand(
                buyer.getId(), stock.getId(), OrderSide.BUY, OrderType.LIMIT, money("110.0000"), 6));

        // 시나리오: relay가 outbox를 Kafka로 발행하고 consumer가 정상 소비해 체결이 반영되어야 한다.
        awaitUntil(() -> trades.findByParticipatingOrderIds(List.of(sell.id(), buy.id())).size() == 1, 10_000);
        awaitUntil(() -> outboxEvents.findTop50ByStatusOrderByIdAsc(OutboxEventStatus.PENDING).isEmpty(), 10_000);

        // 시나리오: 동일 메시지가 재전달되어도(중복 소비) idempotency 저장소가 중복 처리를 차단해야 한다.
        OutboxEventJpaEntity buyCreatedEvent = outboxEvents
                .findByEventTypeAndPayload("ORDER_CREATED", buy.id().toString())
                .orElseThrow();
        OrderCreatedMessage duplicate = new OrderCreatedMessage(1, buyCreatedEvent.getId(), buy.id(), stock.getId());
        String duplicatePayload =
                "{\"schemaVersion\":%d,\"outboxEventId\":%d,\"orderId\":%d,\"stockId\":%d}"
                        .formatted(
                                duplicate.schemaVersion(),
                                duplicate.outboxEventId(),
                                duplicate.orderId(),
                                duplicate.stockId());
        kafkaTemplate.send("order.created.v1", duplicate.stockId().toString(), duplicatePayload).get();
        Thread.sleep(300);

        OrderJpaEntity persistedSell = orders.findById(sell.id()).orElseThrow();
        OrderJpaEntity persistedBuy = orders.findById(buy.id()).orElseThrow();
        assertThat(persistedSell.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(persistedSell.getRemainingQuantity()).isEqualTo(4);
        assertThat(persistedBuy.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(trades.findByParticipatingOrderIds(List.of(sell.id(), buy.id()))).hasSize(1);
        assertThat(consumedEvents.count()).isEqualTo(2);

        // 시나리오: 같은 outboxEventId라도 consumer group이 다르면 별도 처리 기록으로 저장 가능해야 한다.
        consumedEvents.save(new ConsumedOutboxEventJpaEntity(
                "matching-kafka-replay", buyCreatedEvent.getId(), now.plusSeconds(1)));
        assertThat(consumedEvents.count()).isEqualTo(3);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static void awaitUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("condition was not met within timeout");
    }
}
