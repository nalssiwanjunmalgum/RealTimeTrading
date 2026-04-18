package com.example.trading.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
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
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:orderoutbox;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "trading.auth.jwt-secret=test-secret-for-order-outbox",
    "trading.outbox.relay-initial-delay-ms=600000",
    "trading.outbox.relay-fixed-delay-ms=600000"
})
class OrderOutboxBoundaryTest {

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
    private OutboxEventJpaRepository outboxEvents;

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @Test
    void createMustCommitOrderAndOutboxBeforeAsyncMatching() {
        Instant now = Instant.parse("2026-04-17T00:00:00Z");
        UserJpaEntity seller = users.save(new UserJpaEntity("outbox-seller@example.com", "hash", "Seller", now, now));
        UserJpaEntity buyer = users.save(new UserJpaEntity("outbox-buyer@example.com", "hash", "Buyer", now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity("OUTBX", "Outbox", money("90.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 20, 0, money("80.0000"), now));

        OrderView sellOrder = orderService.create(new CreateOrderCommand(
                seller.getId(), stock.getId(), OrderSide.SELL, OrderType.LIMIT, money("100.0000"), 10));
        OrderView buyOrder = orderService.create(new CreateOrderCommand(
                buyer.getId(), stock.getId(), OrderSide.BUY, OrderType.LIMIT, money("110.0000"), 6));

        OrderJpaEntity persistedSellOrder = orders.findById(sellOrder.id()).orElseThrow();
        OrderJpaEntity persistedBuyOrder = orders.findById(buyOrder.id()).orElseThrow();

        assertThat(persistedSellOrder.getStatus()).isEqualTo(OrderStatus.OPEN);
        assertThat(persistedBuyOrder.getStatus()).isEqualTo(OrderStatus.OPEN);
        assertThat(outboxEvents.findTop50ByStatusOrderByIdAsc(OutboxEventStatus.PENDING)).hasSize(2);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
