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
import com.example.trading.trade.infrastructure.persistence.TradeJpaEntity;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class OrderConcurrencyMySqlTest {

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("trading_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("trading.auth.jwt-secret", () -> "test-secret-for-order-concurrency-mysql");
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

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @Test
    void concurrentBuyReservationsMustNotReserveMoreCashThanAvailableOnMySql() throws Exception {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity("mysql-concurrent-buy@example.com", "hash", "Buyer", now, now));
        portfolios.save(new PortfolioJpaEntity(user.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCBUY1", "MySQL Concurrent Buy", money("700000.0000"), TradingStatus.ACTIVE, now));

        List<AttemptResult> results = runConcurrently(List.of(
                () -> createBuy(user.getId(), stock.getId(), "700000.0000", 1),
                () -> createBuy(user.getId(), stock.getId(), "700000.0000", 1)));

        long successfulOrders = results.stream().filter(AttemptResult::succeeded).count();
        PortfolioJpaEntity portfolio = portfolios.findByUserId(user.getId()).orElseThrow();
        BigDecimal successfulReservation = orders.findByUserIdOrderByCreatedAtDesc(user.getId()).stream()
                .filter(order -> order.getStatus() == OrderStatus.OPEN || order.getStatus() == OrderStatus.PARTIALLY_FILLED)
                .map(order -> order.getReservationPrice().multiply(BigDecimal.valueOf(order.getRemainingQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        assertThat(successfulOrders).isLessThanOrEqualTo(1);
        assertThat(successfulReservation).isLessThanOrEqualTo(money("1000000.0000"));
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo(successfulReservation);
        assertThat(portfolio.getAvailableCash().add(portfolio.getReservedCash())).isEqualByComparingTo("1000000.0000");
    }

    @Test
    void concurrentSellReservationsMustNotReserveMoreSharesThanSellableQuantityOnMySql() throws Exception {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity("mysql-concurrent-sell@example.com", "hash", "Seller", now, now));
        PortfolioJpaEntity portfolio =
                portfolios.save(new PortfolioJpaEntity(user.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCSEL1", "MySQL Concurrent Sell", money("100.0000"), TradingStatus.ACTIVE, now));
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

    @Test
    void concurrentMatchingMustNotFillSameRestingOrderTwiceOnMySql() throws Exception {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity seller = users.save(new UserJpaEntity(
                "mysql-resting-seller@example.com", "hash", "Seller", now, now));
        UserJpaEntity firstBuyer = users.save(new UserJpaEntity(
                "mysql-racing-buyer-1@example.com", "hash", "Buyer1", now, now));
        UserJpaEntity secondBuyer = users.save(new UserJpaEntity(
                "mysql-racing-buyer-2@example.com", "hash", "Buyer2", now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(firstBuyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(secondBuyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCRACE1", "MySQL Matching Race", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 5, 0, money("80.0000"), now));
        AttemptResult restingSell = createSell(seller.getId(), stock.getId(), "100.0000", 5);
        assertThat(restingSell.succeeded()).isTrue();

        List<AttemptResult> results = runConcurrently(List.of(
                () -> createBuy(firstBuyer.getId(), stock.getId(), "100.0000", 5),
                () -> createBuy(secondBuyer.getId(), stock.getId(), "100.0000", 5)));
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(restingSell.order().id())).stream()
                        .filter(trade -> trade.getSellOrderId().equals(restingSell.order().id()))
                        .count()
                        == 1,
                10_000);

        OrderJpaEntity restingOrder = orders.findById(restingSell.order().id()).orElseThrow();
        List<TradeJpaEntity> restingTrades = trades.findByParticipatingOrderIds(List.of(restingOrder.getId()));
        long restingTradeQuantity = restingTrades.stream()
                .filter(trade -> trade.getSellOrderId().equals(restingOrder.getId()))
                .mapToLong(TradeJpaEntity::getTradeQuantity)
                .sum();

        assertThat(results).allSatisfy(result -> assertThat(result.failure()).isNull());
        assertThat(restingOrder.getFilledQuantity()).isLessThanOrEqualTo(restingOrder.getQuantity());
        assertThat(restingOrder.getRemainingQuantity()).isGreaterThanOrEqualTo(0);
        assertThat(restingOrder.getFilledQuantity() + restingOrder.getRemainingQuantity())
                .isEqualTo(restingOrder.getQuantity());
        assertThat(restingTradeQuantity).isLessThanOrEqualTo(restingOrder.getQuantity());
        assertThat(restingTrades)
                .filteredOn(trade -> trade.getSellOrderId().equals(restingOrder.getId()))
                .hasSize(1);
    }

    @Test
    void concurrentCrossMatchingMustNotDeadlockWhenPortfolioLockOrderIsCanonicalOnMySql() throws Exception {
        // 상황: 사용자 A/B가 서로의 resting SELL 주문을 동시에 BUY로 체결하는 교차 매칭 시나리오다.
        // 과거 buyer->seller lock 순서라면 A->B, B->A 역순 획득으로 deadlock이 발생할 수 있는 구조다.
        Instant now = Instant.parse("2026-04-19T00:00:00Z");
        UserJpaEntity userA = users.save(new UserJpaEntity("mysql-deadlock-a@example.com", "hash", "UserA", now, now));
        UserJpaEntity userB = users.save(new UserJpaEntity("mysql-deadlock-b@example.com", "hash", "UserB", now, now));
        PortfolioJpaEntity portfolioA =
                portfolios.save(new PortfolioJpaEntity(userA.getId(), money("1000000.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity portfolioB =
                portfolios.save(new PortfolioJpaEntity(userB.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCDEAD1", "MySQL Deadlock Guard", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolioA.getId(), stock.getId(), 1, 0, money("80.0000"), now));
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolioB.getId(), stock.getId(), 1, 0, money("80.0000"), now));

        Long sellByA = createSell(userA.getId(), stock.getId(), "100.0000", 1).order().id();
        Long sellByB = createSell(userB.getId(), stock.getId(), "100.0000", 1).order().id();

        // 실행: A와 B의 BUY incoming 주문을 동시에 생성한다.
        List<AttemptResult> results = runConcurrently(List.of(
                () -> createBuy(userA.getId(), stock.getId(), "100.0000", 1),
                () -> createBuy(userB.getId(), stock.getId(), "100.0000", 1)));

        // 검증 1: create 단계에서 deadlock/lock timeout 예외 없이 두 요청이 모두 성공해야 한다.
        assertThat(results).allSatisfy(result -> assertThat(result.failure()).isNull());
        List<Long> buyOrderIds = results.stream().map(result -> result.order().id()).toList();
        List<Long> allOrderIds = List.of(sellByA, sellByB, buyOrderIds.get(0), buyOrderIds.get(1));

        // 검증 2: 비동기 체결이 완료되면 교차 체결 2건이 정확히 반영되어야 한다.
        awaitUntil(() -> trades.findByParticipatingOrderIds(allOrderIds).size() == 2, 10_000);
        List<TradeJpaEntity> persistedTrades = trades.findByParticipatingOrderIds(allOrderIds);
        assertThat(persistedTrades).hasSize(2);

        // 검증 3: 두 resting SELL과 두 incoming BUY가 모두 정확히 1주씩 체결되어 FILLED가 되어야 한다.
        assertThat(orders.findById(sellByA).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(sellByB).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(buyOrderIds.get(0)).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(buyOrderIds.get(1)).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
    }

    @Test
    void fillAndCancelRaceOnRestingSellMustKeepInvariantsOnMySql() throws Exception {
        // 상황: resting SELL 주문에 대해 취소 요청과 반대편 BUY 체결 요청이 동시에 경쟁한다.
        // 목적: 취소/체결의 승패가 갈리더라도 주문/보유 수량/체결 불변식이 깨지지 않아야 한다.
        Instant now = Instant.parse("2026-04-19T01:00:00Z");
        UserJpaEntity seller = users.save(new UserJpaEntity("mysql-race-sell-cancel@example.com", "hash", "Seller", now, now));
        UserJpaEntity buyer = users.save(new UserJpaEntity("mysql-race-sell-buyer@example.com", "hash", "Buyer", now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity buyerPortfolio =
                portfolios.save(new PortfolioJpaEntity(buyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCRSC1", "MySQL Race Sell Cancel", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 5, 0, money("80.0000"), now));

        AttemptResult restingSell = createSell(seller.getId(), stock.getId(), "100.0000", 5);
        assertThat(restingSell.succeeded()).isTrue();

        // 실행: 취소와 체결 트리거(BUY 생성)를 동시에 시작한다.
        RaceOutcome raceOutcome = runCancelAndCreateConcurrently(
                () -> cancel(seller.getId(), restingSell.order().id()),
                () -> createBuy(buyer.getId(), stock.getId(), "100.0000", 5));

        // 검증 1: BUY 생성 경로 자체는 실패 없이 완료되어야 한다.
        assertThat(raceOutcome.createAttempt().failure()).isNull();
        Long buyOrderId = raceOutcome.createAttempt().order().id();

        // 검증 2: resting SELL 최종 상태는 CANCELLED 또는 FILLED 중 하나여야 한다.
        awaitUntil(() -> {
            OrderStatus status = orders.findById(restingSell.order().id()).orElseThrow().getStatus();
            return status == OrderStatus.CANCELLED || status == OrderStatus.FILLED;
        }, 10_000);
        OrderJpaEntity persistedSell = orders.findById(restingSell.order().id()).orElseThrow();
        List<TradeJpaEntity> sellTrades = trades.findByParticipatingOrderIds(List.of(restingSell.order().id(), buyOrderId));
        PortfolioStockJpaEntity sellerHolding =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolio.getId(), stock.getId()).orElseThrow();

        // 검증 3: 어떤 결과가 나오든 정합성이 유지되어야 한다.
        assertThat(persistedSell.getFilledQuantity() + persistedSell.getRemainingQuantity())
                .isEqualTo(persistedSell.getQuantity());
        assertThat(sellerHolding.getReservedQuantity()).isZero();

        if (persistedSell.getStatus() == OrderStatus.CANCELLED) {
            assertThat(sellTrades).isEmpty();
            assertThat(sellerHolding.getQuantity()).isEqualTo(5);
            assertThat(raceOutcome.cancelAttempt().order()).isNotNull();
            assertThat(raceOutcome.cancelAttempt().failure()).isNull();
        } else {
            assertThat(persistedSell.getStatus()).isEqualTo(OrderStatus.FILLED);
            assertThat(sellTrades).hasSize(1);
            assertThat(sellerHolding.getQuantity()).isZero();
            assertThat(raceOutcome.cancelAttempt().failure()).isNotNull();
        }

        PortfolioJpaEntity refreshedBuyerPortfolio = portfolios.findById(buyerPortfolio.getId()).orElseThrow();
        OrderJpaEntity persistedBuy = orders.findById(buyOrderId).orElseThrow();
        assertThat(refreshedBuyerPortfolio.getAvailableCash().add(refreshedBuyerPortfolio.getReservedCash()))
                .isEqualByComparingTo("1000000.0000");
        assertThat(persistedBuy.getFilledQuantity() + persistedBuy.getRemainingQuantity())
                .isEqualTo(persistedBuy.getQuantity());
    }

    @Test
    void fillAndCancelRaceOnRestingBuyMustKeepInvariantsOnMySql() throws Exception {
        // 상황: resting BUY 주문에 대해 취소 요청과 반대편 SELL 체결 요청이 동시에 경쟁한다.
        // 목적: 취소/체결 경쟁에서도 현금 예약/해제와 주문 상태 불변식이 유지되어야 한다.
        Instant now = Instant.parse("2026-04-19T02:00:00Z");
        UserJpaEntity buyer = users.save(new UserJpaEntity("mysql-race-buy-buyer@example.com", "hash", "Buyer", now, now));
        UserJpaEntity seller = users.save(new UserJpaEntity("mysql-race-buy-seller@example.com", "hash", "Seller", now, now));
        PortfolioJpaEntity buyerPortfolio =
                portfolios.save(new PortfolioJpaEntity(buyer.getId(), money("1000000.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity sellerPortfolio =
                portfolios.save(new PortfolioJpaEntity(seller.getId(), money("0.0000"), money("0.0000"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCRBC1", "MySQL Race Buy Cancel", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 5, 0, money("80.0000"), now));

        AttemptResult restingBuy = createBuy(buyer.getId(), stock.getId(), "100.0000", 5);
        assertThat(restingBuy.succeeded()).isTrue();

        // 실행: 취소와 체결 트리거(SELL 생성)를 동시에 시작한다.
        RaceOutcome raceOutcome = runCancelAndCreateConcurrently(
                () -> cancel(buyer.getId(), restingBuy.order().id()),
                () -> createSell(seller.getId(), stock.getId(), "100.0000", 5));

        // 검증 1: SELL 생성 경로 자체는 실패 없이 완료되어야 한다.
        assertThat(raceOutcome.createAttempt().failure()).isNull();
        Long sellOrderId = raceOutcome.createAttempt().order().id();

        // 검증 2: resting BUY 최종 상태는 CANCELLED 또는 FILLED 중 하나여야 한다.
        awaitUntil(() -> {
            OrderStatus status = orders.findById(restingBuy.order().id()).orElseThrow().getStatus();
            return status == OrderStatus.CANCELLED || status == OrderStatus.FILLED;
        }, 10_000);
        OrderJpaEntity persistedBuy = orders.findById(restingBuy.order().id()).orElseThrow();
        List<TradeJpaEntity> buyTrades = trades.findByParticipatingOrderIds(List.of(restingBuy.order().id(), sellOrderId));
        PortfolioJpaEntity refreshedBuyerPortfolio = portfolios.findById(buyerPortfolio.getId()).orElseThrow();

        // 검증 3: 어떤 결과가 나오든 현금/주문 정합성이 유지되어야 한다.
        assertThat(persistedBuy.getFilledQuantity() + persistedBuy.getRemainingQuantity())
                .isEqualTo(persistedBuy.getQuantity());
        assertThat(refreshedBuyerPortfolio.getReservedCash()).isEqualByComparingTo("0.0000");

        if (persistedBuy.getStatus() == OrderStatus.CANCELLED) {
            assertThat(buyTrades).isEmpty();
            assertThat(refreshedBuyerPortfolio.getAvailableCash()).isEqualByComparingTo("1000000.0000");
            assertThat(raceOutcome.cancelAttempt().order()).isNotNull();
            assertThat(raceOutcome.cancelAttempt().failure()).isNull();
        } else {
            assertThat(persistedBuy.getStatus()).isEqualTo(OrderStatus.FILLED);
            assertThat(buyTrades).hasSize(1);
            assertThat(refreshedBuyerPortfolio.getAvailableCash()).isEqualByComparingTo("999500.0000");
            assertThat(raceOutcome.cancelAttempt().failure()).isNotNull();
        }
    }

    @Test
    void concurrentPartialFillChainMustKeepQuantityInvariantsOnMySql() throws Exception {
        // 상황: 동일 종목에 다수의 resting SELL이 있고, 2개의 BUY incoming이 동시에 들어와 부분체결이 연쇄로 발생한다.
        // 목적: 연쇄 부분체결 상황에서도 과체결/중복체결 없이 주문/체결 수량 보존식이 유지되어야 한다.
        Instant now = Instant.parse("2026-04-20T00:00:00Z");
        UserJpaEntity sellerA = users.save(new UserJpaEntity("mysql-chain-seller-a@example.com", "hash", "SellerA", now, now));
        UserJpaEntity sellerB = users.save(new UserJpaEntity("mysql-chain-seller-b@example.com", "hash", "SellerB", now, now));
        UserJpaEntity sellerC = users.save(new UserJpaEntity("mysql-chain-seller-c@example.com", "hash", "SellerC", now, now));
        UserJpaEntity buyerA = users.save(new UserJpaEntity("mysql-chain-buyer-a@example.com", "hash", "BuyerA", now, now));
        UserJpaEntity buyerB = users.save(new UserJpaEntity("mysql-chain-buyer-b@example.com", "hash", "BuyerB", now, now));

        PortfolioJpaEntity sellerPortfolioA =
                portfolios.save(new PortfolioJpaEntity(sellerA.getId(), money("0.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity sellerPortfolioB =
                portfolios.save(new PortfolioJpaEntity(sellerB.getId(), money("0.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity sellerPortfolioC =
                portfolios.save(new PortfolioJpaEntity(sellerC.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyerA.getId(), money("1000000.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyerB.getId(), money("1000000.0000"), money("0.0000"), now, now));

        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "MCPART1", "MySQL Partial Fill Chain", money("100.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(sellerPortfolioA.getId(), stock.getId(), 4, 0, money("80.0000"), now));
        portfolioStocks.save(new PortfolioStockJpaEntity(sellerPortfolioB.getId(), stock.getId(), 3, 0, money("80.0000"), now));
        portfolioStocks.save(new PortfolioStockJpaEntity(sellerPortfolioC.getId(), stock.getId(), 3, 0, money("80.0000"), now));

        AttemptResult restingSellA = createSell(sellerA.getId(), stock.getId(), "100.0000", 4);
        AttemptResult restingSellB = createSell(sellerB.getId(), stock.getId(), "100.0000", 3);
        AttemptResult restingSellC = createSell(sellerC.getId(), stock.getId(), "100.0000", 3);
        assertThat(restingSellA.succeeded()).isTrue();
        assertThat(restingSellB.succeeded()).isTrue();
        assertThat(restingSellC.succeeded()).isTrue();

        // 실행: 총 12주 수요(BUY 6 + BUY 6)와 총 10주 공급(resting SELL 4 + 3 + 3)을 경쟁시킨다.
        List<AttemptResult> buyResults = runConcurrently(List.of(
                () -> createBuy(buyerA.getId(), stock.getId(), "100.0000", 6),
                () -> createBuy(buyerB.getId(), stock.getId(), "100.0000", 6)));
        assertThat(buyResults).allSatisfy(result -> assertThat(result.failure()).isNull());

        Long buyOrderAId = buyResults.get(0).order().id();
        Long buyOrderBId = buyResults.get(1).order().id();
        List<Long> trackedOrderIds = List.of(
                restingSellA.order().id(),
                restingSellB.order().id(),
                restingSellC.order().id(),
                buyOrderAId,
                buyOrderBId);
        long totalSellQuantity = 10L;
        long totalBuyRequestedQuantity = 12L;

        // 비동기 relay/consumer가 체결을 완료할 때까지 기다린다.
        awaitUntil(() -> {
            List<TradeJpaEntity> persisted = trades.findByParticipatingOrderIds(trackedOrderIds);
            long traded = persisted.stream().mapToLong(TradeJpaEntity::getTradeQuantity).sum();
            return traded == totalSellQuantity;
        }, 10_000);

        awaitUntil(() -> {
            List<OrderJpaEntity> persisted = orders.findByIdIn(trackedOrderIds);
            return persisted.stream()
                    .allMatch(order -> order.getFilledQuantity() + order.getRemainingQuantity() == order.getQuantity());
        }, 10_000);

        List<OrderJpaEntity> persistedOrders = orders.findByIdIn(trackedOrderIds);
        List<TradeJpaEntity> persistedTrades = trades.findByParticipatingOrderIds(trackedOrderIds);
        long tradedQuantity = persistedTrades.stream().mapToLong(TradeJpaEntity::getTradeQuantity).sum();

        // 검증 1: 체결 총량은 공급 총량을 넘지 않아야 하며, 이 시나리오에서는 공급 총량(10주)과 같아야 한다.
        assertThat(tradedQuantity).isEqualTo(totalSellQuantity);
        assertThat(tradedQuantity).isLessThanOrEqualTo(totalBuyRequestedQuantity);

        // 검증 2: 모든 주문에서 수량 보존식이 유지되어야 한다.
        assertThat(persistedOrders).allSatisfy(order -> {
            assertThat(order.getFilledQuantity()).isLessThanOrEqualTo(order.getQuantity());
            assertThat(order.getRemainingQuantity()).isGreaterThanOrEqualTo(0);
            assertThat(order.getFilledQuantity() + order.getRemainingQuantity()).isEqualTo(order.getQuantity());
        });

        // 검증 3: resting SELL 3건은 모두 FILLED, BUY 2건 중 최소 1건은 PARTIALLY_FILLED여야 한다.
        assertThat(orders.findById(restingSellA.order().id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(restingSellB.order().id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(restingSellC.order().id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        List<OrderStatus> buyStatuses = List.of(
                orders.findById(buyOrderAId).orElseThrow().getStatus(),
                orders.findById(buyOrderBId).orElseThrow().getStatus());
        assertThat(buyStatuses).contains(OrderStatus.PARTIALLY_FILLED);

        // 검증 4: 매도자 보유 수량/예약 수량 정합성이 유지되어야 한다.
        PortfolioStockJpaEntity sellerHoldingA =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolioA.getId(), stock.getId()).orElseThrow();
        PortfolioStockJpaEntity sellerHoldingB =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolioB.getId(), stock.getId()).orElseThrow();
        PortfolioStockJpaEntity sellerHoldingC =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolioC.getId(), stock.getId()).orElseThrow();
        assertThat(sellerHoldingA.getQuantity()).isZero();
        assertThat(sellerHoldingB.getQuantity()).isZero();
        assertThat(sellerHoldingC.getQuantity()).isZero();
        assertThat(sellerHoldingA.getReservedQuantity()).isZero();
        assertThat(sellerHoldingB.getReservedQuantity()).isZero();
        assertThat(sellerHoldingC.getReservedQuantity()).isZero();
    }

    @Test
    void concurrentDifferentStocksMustProcessInParallelWithoutCrossImpactOnMySql() throws Exception {
        // 상황: 서로 다른 종목(stock A/B)의 주문 체결을 동시에 실행한다.
        // 목적: 종목 분리 병행 처리에서 교차 영향 없이 각 종목의 정합성이 독립적으로 유지되어야 한다.
        Instant now = Instant.parse("2026-04-20T01:00:00Z");
        UserJpaEntity sellerA = users.save(new UserJpaEntity("mysql-split-seller-a@example.com", "hash", "SellerA", now, now));
        UserJpaEntity buyerA = users.save(new UserJpaEntity("mysql-split-buyer-a@example.com", "hash", "BuyerA", now, now));
        UserJpaEntity sellerB = users.save(new UserJpaEntity("mysql-split-seller-b@example.com", "hash", "SellerB", now, now));
        UserJpaEntity buyerB = users.save(new UserJpaEntity("mysql-split-buyer-b@example.com", "hash", "BuyerB", now, now));

        PortfolioJpaEntity sellerPortfolioA =
                portfolios.save(new PortfolioJpaEntity(sellerA.getId(), money("0.0000"), money("0.0000"), now, now));
        PortfolioJpaEntity sellerPortfolioB =
                portfolios.save(new PortfolioJpaEntity(sellerB.getId(), money("0.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyerA.getId(), money("1000000.0000"), money("0.0000"), now, now));
        portfolios.save(new PortfolioJpaEntity(buyerB.getId(), money("1000000.0000"), money("0.0000"), now, now));

        StockJpaEntity stockA = stocks.save(new StockJpaEntity(
                "MCSPLA", "MySQL Split Stock A", money("100.0000"), TradingStatus.ACTIVE, now));
        StockJpaEntity stockB = stocks.save(new StockJpaEntity(
                "MCSPLB", "MySQL Split Stock B", money("200.0000"), TradingStatus.ACTIVE, now));
        portfolioStocks.save(new PortfolioStockJpaEntity(sellerPortfolioA.getId(), stockA.getId(), 5, 0, money("80.0000"), now));
        portfolioStocks.save(new PortfolioStockJpaEntity(sellerPortfolioB.getId(), stockB.getId(), 4, 0, money("150.0000"), now));

        AttemptResult restingSellA = createSell(sellerA.getId(), stockA.getId(), "100.0000", 5);
        AttemptResult restingSellB = createSell(sellerB.getId(), stockB.getId(), "200.0000", 4);
        assertThat(restingSellA.succeeded()).isTrue();
        assertThat(restingSellB.succeeded()).isTrue();

        // 실행: 종목 A BUY와 종목 B BUY를 동시에 생성해 병행 체결을 유도한다.
        List<AttemptResult> buyResults = runConcurrently(List.of(
                () -> createBuy(buyerA.getId(), stockA.getId(), "100.0000", 5),
                () -> createBuy(buyerB.getId(), stockB.getId(), "200.0000", 4)));
        assertThat(buyResults).allSatisfy(result -> assertThat(result.failure()).isNull());

        Long buyOrderAId = buyResults.get(0).order().id();
        Long buyOrderBId = buyResults.get(1).order().id();
        List<Long> orderIds = List.of(restingSellA.order().id(), buyOrderAId, restingSellB.order().id(), buyOrderBId);
        awaitUntil(() -> trades.findByParticipatingOrderIds(orderIds).size() == 2, 10_000);
        List<TradeJpaEntity> persistedTrades = trades.findByParticipatingOrderIds(orderIds);

        // 검증 1: 종목 A/B 각각 정확히 1건의 체결이 발생해야 한다.
        long stockATradeCount = persistedTrades.stream()
                .filter(trade -> trade.getStockId().equals(stockA.getId()))
                .count();
        long stockBTradeCount = persistedTrades.stream()
                .filter(trade -> trade.getStockId().equals(stockB.getId()))
                .count();
        assertThat(stockATradeCount).isEqualTo(1L);
        assertThat(stockBTradeCount).isEqualTo(1L);

        // 검증 2: 두 종목 주문이 모두 FILLED로 종료되어야 한다.
        assertThat(orders.findById(restingSellA.order().id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(buyOrderAId).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(restingSellB.order().id()).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(orders.findById(buyOrderBId).orElseThrow().getStatus()).isEqualTo(OrderStatus.FILLED);

        // 검증 3: 종목별 매도자 보유 수량이 독립적으로 소진되고 예약 수량은 0이어야 한다.
        PortfolioStockJpaEntity sellerAHolding =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolioA.getId(), stockA.getId()).orElseThrow();
        PortfolioStockJpaEntity sellerBHolding =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolioB.getId(), stockB.getId()).orElseThrow();
        assertThat(sellerAHolding.getQuantity()).isZero();
        assertThat(sellerAHolding.getReservedQuantity()).isZero();
        assertThat(sellerBHolding.getQuantity()).isZero();
        assertThat(sellerBHolding.getReservedQuantity()).isZero();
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

    private CancelAttempt cancel(Long userId, Long orderId) {
        try {
            return CancelAttempt.success(orderService.cancel(userId, orderId));
        } catch (RuntimeException exception) {
            return CancelAttempt.failure(exception);
        }
    }

    private static RaceOutcome runCancelAndCreateConcurrently(
            Callable<CancelAttempt> cancelAttempt, Callable<AttemptResult> createAttempt) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<CancelAttempt> cancelFuture = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                return cancelAttempt.call();
            });
            Future<AttemptResult> createFuture = executor.submit(() -> {
                ready.countDown();
                assertThat(start.await(5, TimeUnit.SECONDS)).isTrue();
                return createAttempt.call();
            });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return new RaceOutcome(cancelFuture.get(30, TimeUnit.SECONDS), createFuture.get(30, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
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
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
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
            Thread.sleep(100);
        }
        throw new AssertionError("condition was not met within timeout");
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

    private record CancelAttempt(OrderView order, RuntimeException failure) {
        static CancelAttempt success(OrderView order) {
            return new CancelAttempt(order, null);
        }

        static CancelAttempt failure(RuntimeException failure) {
            return new CancelAttempt(null, failure);
        }
    }

    private record RaceOutcome(CancelAttempt cancelAttempt, AttemptResult createAttempt) {}
}
