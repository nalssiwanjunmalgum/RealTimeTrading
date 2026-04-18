package com.example.trading.order.application;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:orderconcurrency;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "trading.auth.jwt-secret=test-secret-for-order-concurrency"
})
class OrderConcurrencyTest {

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

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @Test
    void concurrentBuyReservationsMustNotReserveMoreCashThanAvailable() throws Exception {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity("concurrent-buy@example.com", "hash", "Buyer", now, now));
        portfolios.save(new PortfolioJpaEntity(user.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "CBUY1", "Concurrent Buy", money("700000.0000"), TradingStatus.ACTIVE, now));

        List<AttemptResult> results = runConcurrently(List.of(
                () -> createBuy(user.getId(), stock.getId(), "700000.0000", 1),
                () -> createBuy(user.getId(), stock.getId(), "700000.0000", 1)));

        long successfulOrders = results.stream().filter(AttemptResult::succeeded).count();
        PortfolioJpaEntity portfolio = portfolios.findByUserId(user.getId()).orElseThrow();
        List<OrderJpaEntity> userOrders = orders.findByUserIdOrderByCreatedAtDesc(user.getId());
        BigDecimal successfulReservation = userOrders.stream()
                .filter(order -> order.getStatus() == OrderStatus.OPEN || order.getStatus() == OrderStatus.PARTIALLY_FILLED)
                .map(order -> order.getReservationPrice().multiply(BigDecimal.valueOf(order.getRemainingQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(successfulOrders).isLessThanOrEqualTo(1);
        assertThat(successfulReservation).isLessThanOrEqualTo(money("1000000.0000"));
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo(successfulReservation);
        assertThat(portfolio.getAvailableCash().add(portfolio.getReservedCash())).isEqualByComparingTo("1000000.0000");
    }

    @Test
    void concurrentSellReservationsMustNotReserveMoreSharesThanSellableQuantity() throws Exception {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity("concurrent-sell@example.com", "hash", "Seller", now, now));
        PortfolioJpaEntity portfolio =
                portfolios.save(new PortfolioJpaEntity(user.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "CSEL1", "Concurrent Sell", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                portfolio.getId(), stock.getId(), 10, 0, money("80.0000"), now));

        List<AttemptResult> results = runConcurrently(List.of(
                () -> createSell(user.getId(), stock.getId(), "100.0000", 7),
                () -> createSell(user.getId(), stock.getId(), "100.0000", 7)));

        long successfulOrders = results.stream().filter(AttemptResult::succeeded).count();
        PortfolioStockJpaEntity holding =
                portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()).orElseThrow();
        long successfulReservedQuantity = orders.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .filter(order -> order.getStatus() == OrderStatus.OPEN || order.getStatus() == OrderStatus.PARTIALLY_FILLED)
                .mapToLong(OrderJpaEntity::getRemainingQuantity)
                .sum();

        assertThat(successfulOrders).isLessThanOrEqualTo(1);
        assertThat(successfulReservedQuantity).isLessThanOrEqualTo(10);
        assertThat(holding.getReservedQuantity()).isEqualTo(successfulReservedQuantity);
        assertThat(holding.getReservedQuantity()).isLessThanOrEqualTo(holding.getQuantity());
    }

    private AttemptResult createBuy(Long userId, Long stockId, String limitPrice, long quantity) {
        return create(new CreateOrderCommand(
                userId, stockId, OrderSide.BUY, OrderType.LIMIT, money(limitPrice), quantity));
    }

    private AttemptResult createSell(Long userId, Long stockId, String limitPrice, long quantity) {
        return create(new CreateOrderCommand(
                userId, stockId, OrderSide.SELL, OrderType.LIMIT, money(limitPrice), quantity));
    }

    private AttemptResult create(CreateOrderCommand command) {
        try {
            return AttemptResult.success(orderService.create(command));
        } catch (RuntimeException exception) {
            return AttemptResult.failure(exception);
        }
    }

    private static List<AttemptResult> runConcurrently(List<Callable<AttemptResult>> attempts) throws Exception {
        CountDownLatch ready = new CountDownLatch(attempts.size());
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(attempts.size());
        try {
            List<Future<AttemptResult>> futures = new ArrayList<>();
            for (Callable<AttemptResult> attempt : attempts) {
                futures.add(executor.submit(() -> {
                    ready.countDown();
                    assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                    return attempt.call();
                }));
            }
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<AttemptResult> results = new ArrayList<>();
            for (Future<AttemptResult> future : futures) {
                results.add(future.get(10, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private record AttemptResult(OrderView order, RuntimeException failure) {
        static AttemptResult success(OrderView order) {
            return new AttemptResult(order, null);
        }

        static AttemptResult failure(RuntimeException failure) {
            return new AttemptResult(null, failure);
        }

        boolean succeeded() {
            return order != null;
        }
    }
}
