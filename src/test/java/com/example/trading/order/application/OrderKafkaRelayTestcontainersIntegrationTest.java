package com.example.trading.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.infrastructure.outbox.persistence.ConsumedOutboxEventJpaRepository;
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
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class OrderKafkaRelayTestcontainersIntegrationTest {

    @Container
    private static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

    @DynamicPropertySource
    static void kafkaAndH2Properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:h2:mem:orderkafkacontainer;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1");
        registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
        registry.add("trading.outbox.transport", () -> "kafka");
        registry.add("trading.outbox.relay-initial-delay-ms", () -> "50");
        registry.add("trading.outbox.relay-fixed-delay-ms", () -> "50");
        registry.add("trading.outbox.kafka.order-created-topic", () -> "order.created.v1");
        registry.add("trading.outbox.kafka.consumer-group", () -> "matching-kafka-container-test");
        registry.add("trading.outbox.kafka.publish-timeout-ms", () -> "3000");
        registry.add("trading.auth.jwt-secret", () -> "test-secret-for-order-kafka-container");
    }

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
    private ConsumedOutboxEventJpaRepository consumedEvents;

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @Test
    void kafkaRelayWithTestcontainersMustMatchAndPersistConsumptionMarker() throws Exception {
        Instant now = Instant.parse("2026-04-17T00:00:00Z");
        UserJpaEntity seller = users.save(new UserJpaEntity("kafka-container-seller@example.com", "hash", "Seller", now, now));
        UserJpaEntity buyer = users.save(new UserJpaEntity("kafka-container-buyer@example.com", "hash", "Buyer", now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity("KCTN1", "Kafka Container", money("90.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 20, 0, money("80.0000"), now));

        // 시나리오: 실제 브로커(Testcontainers Kafka) 환경에서도 relay -> consumer -> matching이 끝까지 이어져야 한다.
        OrderView sell = orderService.create(new CreateOrderCommand(
                seller.getId(), stock.getId(), OrderSide.SELL, OrderType.LIMIT, money("100.0000"), 10));
        OrderView buy = orderService.create(new CreateOrderCommand(
                buyer.getId(), stock.getId(), OrderSide.BUY, OrderType.LIMIT, money("110.0000"), 6));

        awaitUntil(() -> trades.findByParticipatingOrderIds(List.of(sell.id(), buy.id())).size() == 1, 15_000);
        awaitUntil(() -> consumedEvents.count() == 2, 15_000);

        OrderJpaEntity persistedSell = orders.findById(sell.id()).orElseThrow();
        OrderJpaEntity persistedBuy = orders.findById(buy.id()).orElseThrow();
        assertThat(persistedSell.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(persistedSell.getRemainingQuantity()).isEqualTo(4);
        assertThat(persistedBuy.getStatus()).isEqualTo(OrderStatus.FILLED);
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
