package com.example.trading.common.observability;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.order.application.CreateOrderCommand;
import com.example.trading.order.application.OrderService;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderType;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class ConcurrencyConflictMetricsAspectMySqlTest {

    /*
     * 이 테스트는 H2가 아니라 실제 MySQL lock 동작을 사용한다.
     * 기대 효과는 운영에서 발생할 수 있는 lock timeout/deadlock을 주입하고,
     * AOP metric component가 reason tag를 분리해서 counter를 증가시키는지 검증하는 것이다.
     */
    private static final String METRIC_NAME = ConcurrencyConflictMetrics.METRIC_NAME;

    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("trading_metrics_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        /*
         * lock timeout 테스트가 오래 걸리지 않도록 MySQL 세션의 lock wait timeout을 1초로 낮춘다.
         * 이 설정은 테스트용 datasource에만 적용된다.
         */
        registry.add("spring.datasource.url", () -> MYSQL.getJdbcUrl()
                + (MYSQL.getJdbcUrl().contains("?") ? "&" : "?")
                + "sessionVariables=innodb_lock_wait_timeout=1");
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.datasource.driver-class-name", MYSQL::getDriverClassName);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("trading.auth.jwt-secret", () -> "test-secret-for-concurrency-metrics");
    }

    @Autowired
    private OrderService orderService;

    @Autowired
    private ConflictProbe conflictProbe;

    @Autowired
    private UserJpaRepository users;

    @Autowired
    private PortfolioJpaRepository portfolios;

    @Autowired
    private StockJpaRepository stocks;

    @Autowired
    private MeterRegistry meterRegistry;

    @Test
    void countsLockTimeoutConflicts() throws Exception {
        /*
         * 상황:
         * - 별도 트랜잭션이 portfolios row를 select ... for update로 잡고 대기한다.
         * - 현재 스레드는 OrderService.create()를 호출해 같은 portfolio row를 예약하려고 한다.
         *
         * 기대 효과:
         * - MySQL이 lock wait timeout을 발생시킨다.
         * - @CountConcurrencyConflict(component = "order.create") 경계에서
         *   trading.concurrency.conflicts{component="order.create", reason="lock_timeout"} counter가 1 증가한다.
         *
         * 현재 최신 실패 원인:
         * - MySQL lock timeout 예외는 발생한다.
         * - 그러나 line 105에서 기대한 order.create/lock_timeout counter가 1 증가하지 않고 0.0으로 남았다.
         * - 즉, OrderService.create() annotation/AOP boundary가 lock timeout 예외를 아직 metric으로 집계하지 못한다.
         */
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity("lock-timeout-user@example.com", "hash", "User", now, now));
        Long portfolioId = portfolios.save(new PortfolioJpaEntity(
                user.getId(), new BigDecimal("1000000.0000"), BigDecimal.ZERO, now, now)).getId();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "LTOUT", "Lock Timeout", new BigDecimal("100.0000"), TradingStatus.ACTIVE, now));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(1);
        double before = metricCount("order.create", "lock_timeout");

        Future<?> holder = executor.submit(() -> conflictProbe.holdPortfolioLock(portfolioId, locked, release));
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        try {
            Throwable failure = catchThrowable(() -> orderService.create(new CreateOrderCommand(
                    user.getId(), stock.getId(), OrderSide.BUY, OrderType.LIMIT, new BigDecimal("100.0000"), 1)));

            assertThat(failure).isInstanceOf(PessimisticLockingFailureException.class);
            assertThat(metricCount("order.create", "lock_timeout")).isEqualTo(before + 1.0);
        } finally {
            release.countDown();
            holder.get(10, TimeUnit.SECONDS);
            executor.shutdownNow();
        }
    }

    @Test
    void countsDeadlockConflicts() throws Exception {
        /*
         * 상황:
         * - 두 트랜잭션이 서로 다른 portfolio row를 먼저 잡는다.
         * - latch 이후 서로 상대가 잡은 row를 다시 lock 하려고 해서 MySQL deadlock을 유도한다.
         *
         * 기대 효과:
         * - MySQL이 한 트랜잭션을 deadlock victim으로 rollback한다.
         * - @CountConcurrencyConflict(component = "test.deadlock") 경계에서
         *   trading.concurrency.conflicts{component="test.deadlock", reason="deadlock"} counter가 증가한다.
         *
         * 최근 상태:
         * - 마지막 확인 기준 이 테스트는 통과했다.
         */
        Long firstPortfolioId = portfolio("deadlock-first@example.com").getId();
        Long secondPortfolioId = portfolio("deadlock-second@example.com").getId();
        CountDownLatch bothFirstRowsLocked = new CountDownLatch(2);
        CountDownLatch proceedToSecondLock = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        double before = metricCount("test.deadlock", "deadlock");

        try {
            Future<?> first = executor.submit(() ->
                    conflictProbe.deadlockOnPortfolioLocks(
                            firstPortfolioId, secondPortfolioId, bothFirstRowsLocked, proceedToSecondLock));
            Future<?> second = executor.submit(() ->
                    conflictProbe.deadlockOnPortfolioLocks(
                            secondPortfolioId, firstPortfolioId, bothFirstRowsLocked, proceedToSecondLock));

            assertThat(bothFirstRowsLocked.await(10, TimeUnit.SECONDS)).isTrue();
            proceedToSecondLock.countDown();

            List<Throwable> failures = failures(first, second);

            assertThat(failures).anyMatch(PessimisticLockingFailureException.class::isInstance);
            assertThat(metricCount("test.deadlock", "deadlock")).isGreaterThanOrEqualTo(before + 1.0);
        } finally {
            executor.shutdownNow();
        }
    }

    private PortfolioJpaEntity portfolio(String email) {
        Instant now = Instant.parse("2026-04-15T00:00:00Z");
        UserJpaEntity user = users.save(new UserJpaEntity(email, "hash", "User", now, now));
        return portfolios.save(new PortfolioJpaEntity(
                user.getId(), new BigDecimal("1000000.0000"), BigDecimal.ZERO, now, now));
    }

    private double metricCount(String component, String reason) {
        // Counter가 아직 생성되지 않았으면 0으로 간주해 before/after 비교를 단순하게 유지한다.
        var counter = meterRegistry.find(METRIC_NAME).tag("component", component).tag("reason", reason).counter();
        return counter == null ? 0.0 : counter.count();
    }

    private static Throwable catchThrowable(ThrowingRunnable runnable) {
        try {
            runnable.run();
            return null;
        } catch (Throwable throwable) {
            return throwable;
        }
    }

    private static List<Throwable> failures(Future<?> first, Future<?> second) throws Exception {
        List<Throwable> failures = new ArrayList<>();
        collectFailure(first, failures);
        collectFailure(second, failures);
        return failures;
    }

    private static void collectFailure(Future<?> future, List<Throwable> failures) throws Exception {
        try {
            future.get(30, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            failures.add(exception.getCause());
        }
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    @TestConfiguration
    static class ProbeConfiguration {

        @Bean
        ConflictProbe conflictProbe(JdbcTemplate jdbcTemplate) {
            return new ConflictProbe(jdbcTemplate);
        }
    }

    static class ConflictProbe {

        private final JdbcTemplate jdbcTemplate;

        ConflictProbe(JdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        @Transactional
        public void holdPortfolioLock(Long portfolioId, CountDownLatch locked, CountDownLatch release) {
            /*
             * lock timeout 주입용 holder transaction이다.
             * row lock을 잡은 뒤 release latch가 열릴 때까지 commit하지 않아 다른 transaction을 대기시킨다.
             */
            lockPortfolio(portfolioId);
            locked.countDown();
            await(release);
        }

        @Transactional
        @CountConcurrencyConflict(component = "test.deadlock")
        public void deadlockOnPortfolioLocks(
                Long firstPortfolioId,
                Long secondPortfolioId,
                CountDownLatch firstRowLocked,
                CountDownLatch proceedToSecondLock) {
            /*
             * deadlock 주입용 probe다.
             * T1: A lock -> B lock, T2: B lock -> A lock 순서를 만들면 MySQL이 deadlock을 감지한다.
             */
            lockPortfolio(firstPortfolioId);
            firstRowLocked.countDown();
            await(proceedToSecondLock);
            lockPortfolio(secondPortfolioId);
        }

        private void lockPortfolio(Long portfolioId) {
            jdbcTemplate.queryForObject("select id from portfolios where id = ? for update", Long.class, portfolioId);
        }

        private static void await(CountDownLatch latch) {
            try {
                if (!latch.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("timed out waiting for test latch");
                }
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("interrupted while waiting for test latch", exception);
            }
        }
    }
}
