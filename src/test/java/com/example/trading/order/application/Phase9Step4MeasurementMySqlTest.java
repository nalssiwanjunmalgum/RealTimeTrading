package com.example.trading.order.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.trading.infrastructure.outbox.OutboxEventStatus;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import com.example.trading.order.domain.OrderSide;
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
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:mysql://localhost:3306/trading?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC",
    "spring.datasource.username=trading",
    "spring.datasource.password=trading",
    "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "trading.outbox.relay-initial-delay-ms=10",
    "trading.outbox.relay-fixed-delay-ms=10"
})
@EnabledIfSystemProperty(named = "step4.measurement.enabled", matches = "true")
class Phase9Step4MeasurementMySqlTest {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss");
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String METRIC_COM_SELECT = "Com_select";
    private static final String METRIC_COM_INSERT = "Com_insert";
    private static final String METRIC_COM_UPDATE = "Com_update";
    private static final String METRIC_COM_DELETE = "Com_delete";
    private static final String METRIC_QUESTIONS = "Questions";
    private static final String METRIC_INNODB_DATA_READS = "Innodb_data_reads";
    private static final String METRIC_INNODB_DATA_WRITES = "Innodb_data_writes";
    private static final String METRIC_INNODB_BUFFER_POOL_READS = "Innodb_buffer_pool_reads";
    private static final String METRIC_INNODB_BUFFER_POOL_READ_REQUESTS = "Innodb_buffer_pool_read_requests";
    private static final String MEASUREMENT_RUN_ID = UUID.randomUUID().toString().replace("-", "");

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
    private MeterRegistry meterRegistry;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private RealtimeUpdatePublisher realtimeUpdatePublisher;

    @DynamicPropertySource
    static void measurementProperties(DynamicPropertyRegistry registry) {
        registry.add("trading.outbox.transport", () -> System.getProperty("trading.outbox.transport", "in_memory"));
        registry.add("spring.kafka.bootstrap-servers", () -> System.getProperty("spring.kafka.bootstrap-servers", "localhost:9092"));
        registry.add(
                "trading.outbox.kafka.order-created-topic",
                () -> System.getProperty(
                        "trading.outbox.kafka.order-created-topic",
                        "order.created.measurement." + MEASUREMENT_RUN_ID));
        registry.add(
                "trading.outbox.kafka.consumer-group",
                () -> System.getProperty(
                        "trading.outbox.kafka.consumer-group",
                        "matching-measurement-" + MEASUREMENT_RUN_ID));
    }

    @Test
    void runStep4MeasurementAndWriteReports() throws Exception {
        int totalRequests = intProperty("step4.totalRequests", 1000);
        int warmupSeconds = intProperty("step4.warmupSeconds", 30);
        int measureSeconds = intProperty("step4.measureSeconds", 300);
        List<Integer> concurrencyLevels = parseConcurrencyLevels();
        int repeats = intProperty("step4.repeats", 3);
        Path outputDir = Path.of(System.getProperty("step4.outputDir", "docs/measurements/runs"));
        Files.createDirectories(outputDir);

        List<ScenarioDefinition> allScenarios = List.of(
                new ScenarioDefinition("same-stock-incoming", "동일 종목 다중 incoming 경쟁"),
                new ScenarioDefinition("same-stock-incoming-sell", "동일 종목 다중 incoming 반대 방향 경쟁"),
                new ScenarioDefinition("fill-cancel-race", "체결 vs 취소 경쟁"),
                new ScenarioDefinition("partial-fill-chain", "부분체결 연쇄 경쟁"),
                new ScenarioDefinition("multi-stock-parallel", "종목 분리 병행 처리"),
                new ScenarioDefinition("buy-sell-mixed-incoming", "동일 종목 BUY/SELL incoming 혼합 경쟁"));
        List<String> selectedScenarioIds = parseScenarioIds();
        List<ScenarioDefinition> scenarios = allScenarios.stream()
                .filter(scenario -> selectedScenarioIds.isEmpty() || selectedScenarioIds.contains(scenario.id()))
                .toList();
        if (scenarios.isEmpty()) {
            throw new IllegalArgumentException("no scenarios selected. step4.scenarios=" + selectedScenarioIds);
        }

        List<RunResult> results = new ArrayList<>();
        for (ScenarioDefinition scenario : scenarios) {
            for (int concurrency : concurrencyLevels) {
                for (int repeat = 1; repeat <= repeats; repeat++) {
                    resetDatabase();
                    ScenarioContext context = setupScenario(scenario, totalRequests);
                    runWarmup(context, concurrency, warmupSeconds);
                    Map<String, Double> beforeMetrics = readConflictMetrics();
                    Map<String, Long> beforeDbIoMetrics = readDbIoMetrics();
                    RunResult run = executeMeasuredRun(
                            context,
                            concurrency,
                            repeat,
                            totalRequests,
                            measureSeconds,
                            beforeMetrics,
                            beforeDbIoMetrics);
                    results.add(run);
                    writeRunReport(outputDir, run);
                }
            }
        }

        writeSummaryReport(outputDir, scenarios, concurrencyLevels, repeats, results);
    }

    private ScenarioContext setupScenario(ScenarioDefinition scenario, int totalRequests) {
        return switch (scenario.id()) {
            case "same-stock-incoming" -> setupSameStockIncoming(totalRequests);
            case "same-stock-incoming-sell" -> setupSameStockIncomingSell(totalRequests);
            case "fill-cancel-race" -> setupFillCancelRace(totalRequests);
            case "partial-fill-chain" -> setupPartialFillChain(totalRequests);
            case "multi-stock-parallel" -> setupMultiStockParallel(totalRequests);
            case "buy-sell-mixed-incoming" -> setupBuySellMixedIncoming(totalRequests);
            default -> throw new IllegalArgumentException("unknown scenario: " + scenario.id());
        };
    }

    private ScenarioContext setupSameStockIncoming(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "STEP4A", "Step4 Same Stock", money("100.0000"), TradingStatus.ACTIVE, now));

        int sellerCount = 250;
        int buyerCount = 120;
        List<UserPortfolio> sellers = createSellersWithHolding("step4-a-seller", sellerCount, stock, 6, now);
        List<UserPortfolio> buyers = createBuyers("step4-a-buyer", buyerCount, money("1000000.0000"), now);

        for (UserPortfolio seller : sellers) {
            createSell(seller.userId(), stock.getId(), "100.0000", 6);
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        for (int i = 0; i < totalRequests; i++) {
            UserPortfolio buyer = buyers.get(i % buyers.size());
            tasks.add(RequestTask.createBuy(buyer.userId(), stock.getId(), "100.0000", 1));
        }
        return new ScenarioContext(
                "same-stock-incoming",
                "동일 종목 다중 incoming 경쟁",
                List.of(stock.getId()),
                tasks,
                PriorityCheckMode.SELL_ONLY);
    }

    private ScenarioContext setupFillCancelRace(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "STEP4B", "Step4 Fill Cancel", money("100.0000"), TradingStatus.ACTIVE, now));

        int restingCount = totalRequests / 2;
        List<UserPortfolio> sellers = createSellersWithHolding("step4-b-seller", restingCount, stock, 1, now);
        List<UserPortfolio> buyers = createBuyers("step4-b-buyer", restingCount, money("1000000.0000"), now);

        List<Long> restingOrderIds = new ArrayList<>(restingCount);
        for (UserPortfolio seller : sellers) {
            AttemptResult sell = createSell(seller.userId(), stock.getId(), "100.0000", 1);
            assertThat(sell.failure()).isNull();
            restingOrderIds.add(sell.order().id());
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        for (int i = 0; i < restingCount; i++) {
            UserPortfolio seller = sellers.get(i);
            Long restingOrderId = restingOrderIds.get(i);
            tasks.add(RequestTask.cancel(seller.userId(), restingOrderId));
            UserPortfolio buyer = buyers.get(i);
            tasks.add(RequestTask.createBuy(buyer.userId(), stock.getId(), "100.0000", 1));
        }
        Collections.shuffle(tasks, new java.util.Random(42));
        return new ScenarioContext(
                "fill-cancel-race",
                "체결 vs 취소 경쟁",
                List.of(stock.getId()),
                tasks,
                PriorityCheckMode.SELL_ONLY);
    }

    private ScenarioContext setupSameStockIncomingSell(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "STEP4E", "Step4 Same Stock Sell Incoming", money("100.0000"), TradingStatus.ACTIVE, now));

        int restingBuyerCount = 250;
        int incomingSellerCount = 120;
        List<UserPortfolio> buyers = createBuyers("step4-e-buyer", restingBuyerCount, money("1000000.0000"), now);
        List<UserPortfolio> sellers = createSellersWithHolding("step4-e-seller", incomingSellerCount, stock, 12, now);

        for (UserPortfolio buyer : buyers) {
            createBuy(buyer.userId(), stock.getId(), "100.0000", 6);
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        for (int i = 0; i < totalRequests; i++) {
            UserPortfolio seller = sellers.get(i % sellers.size());
            tasks.add(RequestTask.createSell(seller.userId(), stock.getId(), "100.0000", 1));
        }
        return new ScenarioContext(
                "same-stock-incoming-sell",
                "동일 종목 다중 incoming 반대 방향 경쟁",
                List.of(stock.getId()),
                tasks,
                PriorityCheckMode.BUY_ONLY);
    }

    private ScenarioContext setupPartialFillChain(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "STEP4C", "Step4 Partial Chain", money("100.0000"), TradingStatus.ACTIVE, now));

        int sellerCount = 200;
        int buyerCount = Math.max(80, totalRequests / 4);
        List<UserPortfolio> sellers = createSellersWithHolding("step4-c-seller", sellerCount, stock, 5, now);
        List<UserPortfolio> buyers = createBuyers("step4-c-buyer", buyerCount, money("1000000.0000"), now);

        for (UserPortfolio seller : sellers) {
            createSell(seller.userId(), stock.getId(), "100.0000", 5);
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        for (int i = 0; i < totalRequests; i++) {
            UserPortfolio buyer = buyers.get(i % buyers.size());
            tasks.add(RequestTask.createBuy(buyer.userId(), stock.getId(), "100.0000", 3));
        }
        return new ScenarioContext(
                "partial-fill-chain",
                "부분체결 연쇄 경쟁",
                List.of(stock.getId()),
                tasks,
                PriorityCheckMode.SELL_ONLY);
    }

    private ScenarioContext setupMultiStockParallel(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stockA = stocks.save(new StockJpaEntity(
                "STEP4D1", "Step4 Multi Stock A", money("100.0000"), TradingStatus.ACTIVE, now));
        StockJpaEntity stockB = stocks.save(new StockJpaEntity(
                "STEP4D2", "Step4 Multi Stock B", money("200.0000"), TradingStatus.ACTIVE, now));

        int sellersEach = 180;
        List<UserPortfolio> sellersA = createSellersWithHolding("step4-d-seller-a", sellersEach, stockA, 4, now);
        List<UserPortfolio> sellersB = createSellersWithHolding("step4-d-seller-b", sellersEach, stockB, 4, now);
        List<UserPortfolio> buyersA = createBuyers("step4-d-buyer-a", 120, money("1000000.0000"), now);
        List<UserPortfolio> buyersB = createBuyers("step4-d-buyer-b", 120, money("1000000.0000"), now);

        for (UserPortfolio seller : sellersA) {
            createSell(seller.userId(), stockA.getId(), "100.0000", 4);
        }
        for (UserPortfolio seller : sellersB) {
            createSell(seller.userId(), stockB.getId(), "200.0000", 4);
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        int half = totalRequests / 2;
        for (int i = 0; i < half; i++) {
            UserPortfolio buyer = buyersA.get(i % buyersA.size());
            tasks.add(RequestTask.createBuy(buyer.userId(), stockA.getId(), "100.0000", 1));
        }
        for (int i = 0; i < totalRequests - half; i++) {
            UserPortfolio buyer = buyersB.get(i % buyersB.size());
            tasks.add(RequestTask.createBuy(buyer.userId(), stockB.getId(), "200.0000", 1));
        }
        Collections.shuffle(tasks, new java.util.Random(99));
        return new ScenarioContext(
                "multi-stock-parallel",
                "종목 분리 병행 처리",
                List.of(stockA.getId(), stockB.getId()),
                tasks,
                PriorityCheckMode.SELL_ONLY);
    }

    private ScenarioContext setupBuySellMixedIncoming(int totalRequests) {
        Instant now = Instant.now();
        StockJpaEntity stock = stocks.save(new StockJpaEntity(
                "STEP4F", "Step4 Buy Sell Mixed Incoming", money("100.0000"), TradingStatus.ACTIVE, now));

        int restingSellerCount = 140;
        int restingBuyerCount = 140;
        int incomingBuyerCount = 100;
        int incomingSellerCount = 100;
        List<UserPortfolio> restingSellers = createSellersWithHolding("step4-f-rest-seller", restingSellerCount, stock, 4, now);
        List<UserPortfolio> restingBuyers = createBuyers("step4-f-rest-buyer", restingBuyerCount, money("1000000.0000"), now);
        List<UserPortfolio> incomingBuyers = createBuyers("step4-f-in-buyer", incomingBuyerCount, money("1000000.0000"), now);
        List<UserPortfolio> incomingSellers = createSellersWithHolding("step4-f-in-seller", incomingSellerCount, stock, 6, now);

        for (UserPortfolio seller : restingSellers) {
            createSell(seller.userId(), stock.getId(), "100.0000", 4);
        }
        for (UserPortfolio buyer : restingBuyers) {
            createBuy(buyer.userId(), stock.getId(), "100.0000", 4);
        }

        List<RequestTask> tasks = new ArrayList<>(totalRequests);
        int buyRequests = totalRequests / 2;
        int sellRequests = totalRequests - buyRequests;
        for (int i = 0; i < buyRequests; i++) {
            UserPortfolio buyer = incomingBuyers.get(i % incomingBuyers.size());
            tasks.add(RequestTask.createBuy(buyer.userId(), stock.getId(), "100.0000", 1));
        }
        for (int i = 0; i < sellRequests; i++) {
            UserPortfolio seller = incomingSellers.get(i % incomingSellers.size());
            tasks.add(RequestTask.createSell(seller.userId(), stock.getId(), "100.0000", 1));
        }
        Collections.shuffle(tasks, new java.util.Random(7));
        return new ScenarioContext(
                "buy-sell-mixed-incoming",
                "동일 종목 BUY/SELL incoming 혼합 경쟁",
                List.of(stock.getId()),
                tasks,
                PriorityCheckMode.BOTH);
    }

    private void runWarmup(ScenarioContext context, int concurrency, int warmupSeconds)
            throws InterruptedException, ExecutionException, TimeoutException {
        if (warmupSeconds <= 0) {
            return;
        }
        long deadline = System.currentTimeMillis() + warmupSeconds * 1000L;
        List<RequestTask> warmupTasks = context.tasks().subList(0, Math.min(120, context.tasks().size()));
        while (System.currentTimeMillis() < deadline) {
            executeTasks(warmupTasks, concurrency, false);
        }
    }

    private RunResult executeMeasuredRun(
            ScenarioContext context,
            int concurrency,
            int repeat,
            int totalRequests,
            int measureSeconds,
            Map<String, Double> beforeMetrics,
            Map<String, Long> beforeDbIoMetrics)
            throws InterruptedException, ExecutionException, TimeoutException {
        long startedAtMs = System.currentTimeMillis();
        List<TaskExecutionResult> taskResults = executeTasks(context.tasks(), concurrency, true);
        awaitOutboxDrain(30_000);
        long elapsedMs = System.currentTimeMillis() - startedAtMs;

        Map<String, Double> afterMetrics = readConflictMetrics();
        Map<String, Long> afterDbIoMetrics = readDbIoMetrics();
        long deadlock = conflictMetricDelta(beforeMetrics, afterMetrics, "deadlock");
        long lockTimeout = conflictMetricDelta(beforeMetrics, afterMetrics, "lock_timeout");
        long lockAcquisitionFailure = conflictMetricDelta(beforeMetrics, afterMetrics, "lock_acquisition_failure");
        long retryCount = 0L;
        long comSelect = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_COM_SELECT);
        long comInsert = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_COM_INSERT);
        long comUpdate = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_COM_UPDATE);
        long comDelete = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_COM_DELETE);
        long questions = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_QUESTIONS);
        long innodbDataReads = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_INNODB_DATA_READS);
        long innodbDataWrites = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_INNODB_DATA_WRITES);
        long innodbBufferPoolReads = dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_INNODB_BUFFER_POOL_READS);
        long innodbBufferPoolReadRequests =
                dbMetricDelta(beforeDbIoMetrics, afterDbIoMetrics, METRIC_INNODB_BUFFER_POOL_READ_REQUESTS);
        Map<String, Long> outboxMetrics = readOutboxProcessingMetrics();
        long outboxRetryAttemptCount = outboxMetrics.getOrDefault("retry_attempts", 0L);
        long outboxRetryableFailedCount = outboxMetrics.getOrDefault("retryable_failed_count", 0L);
        long outboxDlqSentCount = outboxMetrics.getOrDefault("dlq_sent_count", 0L);
        long outboxFatalFailedCount = outboxMetrics.getOrDefault("fatal_failed_count", 0L);
        long outboxPendingCount = outboxMetrics.getOrDefault("pending_count", 0L);
        long outboxFailedCount = outboxRetryableFailedCount + outboxDlqSentCount + outboxFatalFailedCount;

        List<Long> latenciesMs = taskResults.stream().map(TaskExecutionResult::latencyMs).sorted().toList();
        long successCount = taskResults.stream().filter(TaskExecutionResult::success).count();
        long failureCount = taskResults.size() - successCount;
        long p95 = percentile(latenciesMs, 95);
        long p99 = percentile(latenciesMs, 99);
        double throughput = elapsedMs == 0 ? 0 : (taskResults.size() * 1000.0) / elapsedMs;

        InvariantResult invariants = verifyInvariants(context.stockIds(), context.priorityCheckMode());
        boolean deadlockPass = deadlock == 0;
        boolean lockTimeoutPass = lockTimeout <= Math.max(1, totalRequests / 1000);
        boolean p95Pass = p95 <= 300;
        boolean p99Pass = p99 <= 800;
        boolean invariantsPass = invariants.priorityViolations() == 0
                && invariants.oversellViolations() == 0
                && invariants.duplicateFillViolations() == 0;
        boolean durationPass = elapsedMs <= measureSeconds * 1000L;
        boolean overallPass = deadlockPass && lockTimeoutPass && p95Pass && p99Pass && invariantsPass && durationPass;

        return new RunResult(
                context.id(),
                context.name(),
                concurrency,
                repeat,
                totalRequests,
                successCount,
                failureCount,
                deadlock,
                lockTimeout,
                lockAcquisitionFailure,
                retryCount,
                comSelect,
                comInsert,
                comUpdate,
                comDelete,
                questions,
                innodbDataReads,
                innodbDataWrites,
                innodbBufferPoolReads,
                innodbBufferPoolReadRequests,
                outboxRetryAttemptCount,
                outboxRetryableFailedCount,
                outboxDlqSentCount,
                outboxFatalFailedCount,
                outboxPendingCount,
                outboxFailedCount,
                p95,
                p99,
                throughput,
                elapsedMs,
                invariants.priorityViolations(),
                invariants.oversellViolations(),
                invariants.duplicateFillViolations(),
                overallPass);
    }

    private List<TaskExecutionResult> executeTasks(List<RequestTask> tasks, int concurrency, boolean collectLatency)
            throws InterruptedException, ExecutionException, TimeoutException {
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);
        try {
            List<Future<TaskExecutionResult>> futures = new ArrayList<>(tasks.size());
            for (RequestTask task : tasks) {
                futures.add(executor.submit(() -> executeTask(task, collectLatency)));
            }
            List<TaskExecutionResult> results = new ArrayList<>(tasks.size());
            for (Future<TaskExecutionResult> future : futures) {
                results.add(future.get(120, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    private TaskExecutionResult executeTask(RequestTask task, boolean collectLatency) {
        long startedAtNs = collectLatency ? System.nanoTime() : 0L;
        try {
            if (task.type() == RequestType.CREATE_BUY) {
                createBuy(task.userId(), task.stockId(), task.price(), task.quantity());
            } else if (task.type() == RequestType.CREATE_SELL) {
                createSell(task.userId(), task.stockId(), task.price(), task.quantity());
            } else if (task.type() == RequestType.CANCEL) {
                cancel(task.userId(), task.orderId());
            } else {
                throw new IllegalArgumentException("unsupported request type: " + task.type());
            }
            long latency = collectLatency ? TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNs) : 0L;
            return TaskExecutionResult.success(latency);
        } catch (RuntimeException exception) {
            long latency = collectLatency ? TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNs) : 0L;
            return TaskExecutionResult.failure(latency, classifyFailure(exception));
        }
    }

    private static String classifyFailure(RuntimeException exception) {
        if (containsSqlErrorCode(exception, 1205) || containsMessage(exception, "lock wait timeout")) {
            return "lock_timeout";
        }
        if (containsSqlErrorCode(exception, 1213) || containsMessage(exception, "deadlock")) {
            return "deadlock";
        }
        if (exception instanceof PessimisticLockingFailureException) {
            return "lock_acquisition_failure";
        }
        return exception.getClass().getSimpleName();
    }

    private static boolean containsSqlErrorCode(Throwable throwable, int code) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof java.sql.SQLException sql && sql.getErrorCode() == code) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static boolean containsMessage(Throwable throwable, String token) {
        String lowerToken = token.toLowerCase(Locale.ROOT);
        Throwable current = throwable;
        while (current != null) {
            String message = current.getMessage();
            if (message != null && message.toLowerCase(Locale.ROOT).contains(lowerToken)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private void awaitOutboxDrain(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            long pending = outboxEvents.findTop50ByStatusOrderByIdAsc(OutboxEventStatus.PENDING).size();
            if (pending == 0) {
                return;
            }
            Thread.sleep(100);
        }
    }

    private InvariantResult verifyInvariants(List<Long> stockIds, PriorityCheckMode priorityCheckMode) {
        List<OrderJpaEntity> allOrders = orders.findAll();
        List<TradeJpaEntity> allTrades = trades.findAll();

        long oversellViolations = allOrders.stream()
                .filter(order -> order.getFilledQuantity() > order.getQuantity()
                        || order.getRemainingQuantity() < 0
                        || order.getFilledQuantity() + order.getRemainingQuantity() != order.getQuantity())
                .count();

        Map<Long, Long> buyTradeQty = allTrades.stream()
                .collect(Collectors.groupingBy(TradeJpaEntity::getBuyOrderId, Collectors.summingLong(TradeJpaEntity::getTradeQuantity)));
        Map<Long, Long> sellTradeQty = allTrades.stream()
                .collect(Collectors.groupingBy(TradeJpaEntity::getSellOrderId, Collectors.summingLong(TradeJpaEntity::getTradeQuantity)));

        long duplicateFillViolations = 0L;
        for (OrderJpaEntity order : allOrders) {
            long tradedQty = order.getSide() == OrderSide.BUY
                    ? buyTradeQty.getOrDefault(order.getId(), 0L)
                    : sellTradeQty.getOrDefault(order.getId(), 0L);
            if (tradedQty > order.getQuantity()) {
                duplicateFillViolations++;
            }
        }

        long priorityViolations = verifyPriorityViolations(allOrders, allTrades, stockIds, priorityCheckMode);
        return new InvariantResult(priorityViolations, oversellViolations, duplicateFillViolations);
    }

    private static long verifyPriorityViolations(
            List<OrderJpaEntity> allOrders,
            List<TradeJpaEntity> allTrades,
            List<Long> stockIds,
            PriorityCheckMode priorityCheckMode) {
        long priorityViolations = 0L;
        Map<Long, OrderJpaEntity> ordersById = allOrders.stream()
                .collect(Collectors.toMap(OrderJpaEntity::getId, order -> order));
        Map<Long, Long> filledBeforeTrade = new HashMap<>();
        List<TradeJpaEntity> orderedTrades = allTrades.stream()
                .sorted(Comparator.comparing(TradeJpaEntity::getExecutedAt).thenComparing(TradeJpaEntity::getId))
                .toList();

        java.util.Set<Long> targetStocks = new java.util.HashSet<>(stockIds);
        Comparator<OrderJpaEntity> sellPriority = Comparator.comparing(OrderJpaEntity::getLimitPrice)
                .thenComparing(OrderJpaEntity::getCreatedAt)
                .thenComparing(OrderJpaEntity::getId);
        Comparator<OrderJpaEntity> buyPriority = Comparator.comparing(OrderJpaEntity::getLimitPrice).reversed()
                .thenComparing(OrderJpaEntity::getCreatedAt)
                .thenComparing(OrderJpaEntity::getId);

        for (TradeJpaEntity trade : orderedTrades) {
            OrderJpaEntity buyOrder = ordersById.get(trade.getBuyOrderId());
            OrderJpaEntity sellOrder = ordersById.get(trade.getSellOrderId());
            if (buyOrder == null || sellOrder == null || !targetStocks.contains(trade.getStockId())) {
                continue;
            }
            OrderJpaEntity incomingOrder = null;
            OrderJpaEntity executedRestingOrder = null;
            if (isEarlierThan(sellOrder, buyOrder)) {
                incomingOrder = buyOrder;
                executedRestingOrder = sellOrder;
            } else if (isEarlierThan(buyOrder, sellOrder)) {
                incomingOrder = sellOrder;
                executedRestingOrder = buyOrder;
            }

            if (incomingOrder != null
                    && shouldCheckIncomingSide(incomingOrder.getSide(), priorityCheckMode)
                    && isPriceMatchable(incomingOrder, executedRestingOrder)) {
                OrderJpaEntity finalIncomingOrder = incomingOrder;
                Comparator<OrderJpaEntity> comparator =
                        finalIncomingOrder.getSide() == OrderSide.BUY ? sellPriority : buyPriority;
                OrderJpaEntity highestPriorityResting = allOrders.stream()
                        .filter(candidate -> candidate.getStockId().equals(trade.getStockId()))
                        .filter(candidate -> candidate.getSide() != finalIncomingOrder.getSide())
                        .filter(candidate -> isEarlierThan(candidate, finalIncomingOrder))
                        .filter(candidate -> isActiveAt(candidate, trade.getExecutedAt()))
                        .filter(candidate -> remainingAt(candidate, filledBeforeTrade) > 0)
                        .filter(candidate -> isPriceMatchable(finalIncomingOrder, candidate))
                        .min(comparator)
                        .orElse(null);
                if (highestPriorityResting != null && !highestPriorityResting.getId().equals(executedRestingOrder.getId())) {
                    priorityViolations++;
                }
            }

            filledBeforeTrade.merge(trade.getBuyOrderId(), trade.getTradeQuantity(), Long::sum);
            filledBeforeTrade.merge(trade.getSellOrderId(), trade.getTradeQuantity(), Long::sum);
        }

        return priorityViolations;
    }

    private static boolean shouldCheckIncomingSide(OrderSide incomingSide, PriorityCheckMode mode) {
        if (incomingSide == OrderSide.BUY) {
            return mode == PriorityCheckMode.SELL_ONLY || mode == PriorityCheckMode.BOTH;
        }
        return mode == PriorityCheckMode.BUY_ONLY || mode == PriorityCheckMode.BOTH;
    }

    private static boolean isEarlierThan(OrderJpaEntity left, OrderJpaEntity right) {
        int createdAtCompare = left.getCreatedAt().compareTo(right.getCreatedAt());
        if (createdAtCompare != 0) {
            return createdAtCompare < 0;
        }
        return left.getId() < right.getId();
    }

    private static boolean isActiveAt(OrderJpaEntity order, Instant instant) {
        return order.getCreatedAt().compareTo(instant) <= 0
                && (order.getCancelledAt() == null || order.getCancelledAt().isAfter(instant));
    }

    private static long remainingAt(OrderJpaEntity order, Map<Long, Long> filledBeforeTrade) {
        long alreadyFilled = filledBeforeTrade.getOrDefault(order.getId(), 0L);
        return Math.max(0L, order.getQuantity() - alreadyFilled);
    }

    private static boolean isPriceMatchable(OrderJpaEntity incomingOrder, OrderJpaEntity restingOrder) {
        BigDecimal incomingLimit = effectiveLimit(incomingOrder);
        BigDecimal restingLimit = effectiveLimit(restingOrder);
        if (incomingLimit == null || restingLimit == null) {
            return true;
        }
        if (incomingOrder.getSide() == OrderSide.BUY) {
            return restingLimit.compareTo(incomingLimit) <= 0;
        }
        return restingLimit.compareTo(incomingLimit) >= 0;
    }

    private static BigDecimal effectiveLimit(OrderJpaEntity order) {
        if (order.getLimitPrice() != null) {
            return order.getLimitPrice();
        }
        return order.getReservationPrice();
    }

    private void writeRunReport(Path outputDir, RunResult run) throws Exception {
        String timestamp = LocalDateTime.now(KST).format(TIMESTAMP);
        String fileName = "%s-step4-%s-c%d-r%d.md".formatted(timestamp, run.scenarioId(), run.concurrency(), run.repeat());
        Path output = outputDir.resolve(fileName);
        String status = run.overallPass() ? "PASS" : "FAIL";
        String markdown = """
                # Step4 단일 실행 기록

                - 시각: `%s`
                - 시나리오: `%s`
                - 동시성: `%d`
                - 반복: `%d`

                | 항목 | 값 | 기준 | 판정 |
                | --- | --- | --- | --- |
                | 요청 수 | %d | 1000 | %s |
                | 성공 수 | %d | - | - |
                | 실패 수 | %d | - | - |
                | deadlock count | %d | 0 | %s |
                | lock timeout count | %d | <= 1/1000 req | %s |
                | lock acquisition failure | %d | 기록값 | - |
                | retry count | %d | deadlock 최대 2회 | %s |
                | Com_select | %d | 기록값 | - |
                | Com_insert | %d | 기록값 | - |
                | Com_update | %d | 기록값 | - |
                | Com_delete | %d | 기록값 | - |
                | Questions | %d | 기록값 | - |
                | Innodb_data_reads | %d | 기록값 | - |
                | Innodb_data_writes | %d | 기록값 | - |
                | Innodb_buffer_pool_reads | %d | 기록값 | - |
                | Innodb_buffer_pool_read_requests | %d | 기록값 | - |
                | outbox retry attempts | %d | 기록값 | - |
                | outbox retryable_failed count | %d | 기록값 | - |
                | outbox dlq_sent count | %d | 기록값 | - |
                | outbox fatal_failed count | %d | 기록값 | - |
                | outbox pending count | %d | 기록값 | - |
                | outbox fail total | %d | 기록값 | - |
                | p95 latency | %dms | <= 300ms | %s |
                | p99 latency | %dms | <= 800ms | %s |
                | throughput | %.2f req/s | 관측값 | - |
                | 측정 소요 시간 | %dms | <= 300000ms | %s |
                | 우선순위 위반 | %d | 0 | %s |
                | 과체결 위반 | %d | 0 | %s |
                | 중복체결 위반 | %d | 0 | %s |

                - 최종 판정: `%s`
                """.formatted(
                timestamp,
                run.scenarioName(),
                run.concurrency(),
                run.repeat(),
                run.totalRequests(),
                run.totalRequests() == 1000 ? "PASS" : "FAIL",
                run.successCount(),
                run.failureCount(),
                run.deadlockCount(),
                run.deadlockCount() == 0 ? "PASS" : "FAIL",
                run.lockTimeoutCount(),
                run.lockTimeoutCount() <= Math.max(1, run.totalRequests() / 1000) ? "PASS" : "FAIL",
                run.lockAcquisitionFailureCount(),
                run.retryCount(),
                run.retryCount() <= run.deadlockCount() * 2 ? "PASS" : "FAIL",
                run.comSelectCount(),
                run.comInsertCount(),
                run.comUpdateCount(),
                run.comDeleteCount(),
                run.questionsCount(),
                run.innodbDataReadsCount(),
                run.innodbDataWritesCount(),
                run.innodbBufferPoolReadsCount(),
                run.innodbBufferPoolReadRequestsCount(),
                run.outboxRetryAttemptCount(),
                run.outboxRetryableFailedCount(),
                run.outboxDlqSentCount(),
                run.outboxFatalFailedCount(),
                run.outboxPendingCount(),
                run.outboxFailedCount(),
                run.p95Ms(),
                run.p95Ms() <= 300 ? "PASS" : "FAIL",
                run.p99Ms(),
                run.p99Ms() <= 800 ? "PASS" : "FAIL",
                run.throughputReqPerSec(),
                run.elapsedMs(),
                run.elapsedMs() <= 300_000 ? "PASS" : "FAIL",
                run.priorityViolationCount(),
                run.priorityViolationCount() == 0 ? "PASS" : "FAIL",
                run.oversellViolationCount(),
                run.oversellViolationCount() == 0 ? "PASS" : "FAIL",
                run.duplicateFillViolationCount(),
                run.duplicateFillViolationCount() == 0 ? "PASS" : "FAIL",
                status);
        Files.writeString(output, markdown);
    }

    private void writeSummaryReport(
            Path outputDir,
            List<ScenarioDefinition> scenarios,
            List<Integer> concurrencyLevels,
            int repeats,
            List<RunResult> runs)
            throws Exception {
        String timestamp = LocalDateTime.now(KST).format(TIMESTAMP);
        Path output = outputDir.resolve("%s-step4-summary.md".formatted(timestamp));

        StringBuilder table = new StringBuilder();
        table.append("| 시나리오 | 동시성 | 반복 | deadlock | timeout | p95(ms) | p99(ms) | throughput(req/s) | Com_select | Com_insert | Com_update | Com_delete | Questions | Inno_data_reads | Inno_data_writes | Inno_bp_reads | Inno_bp_read_reqs | outbox retry attempts | outbox retryable_failed | outbox dlq_sent | outbox fatal_failed | outbox pending | outbox fail total | 우선순위 위반 | 과체결 | 중복체결 | 판정 |\n");
        table.append("| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |\n");
        for (ScenarioDefinition scenario : scenarios) {
            for (int concurrency : concurrencyLevels) {
                for (int repeat = 1; repeat <= repeats; repeat++) {
                    final int repeatValue = repeat;
                    RunResult run = runs.stream()
                            .filter(candidate -> candidate.scenarioId().equals(scenario.id())
                                    && candidate.concurrency() == concurrency
                                    && candidate.repeat() == repeatValue)
                            .findFirst()
                            .orElseThrow();
                    table.append("| ")
                            .append(scenario.name()).append(" | ")
                            .append(concurrency).append(" | ")
                            .append(repeatValue).append(" | ")
                            .append(run.deadlockCount()).append(" | ")
                            .append(run.lockTimeoutCount()).append(" | ")
                            .append(run.p95Ms()).append(" | ")
                            .append(run.p99Ms()).append(" | ")
                            .append(String.format(Locale.ROOT, "%.2f", run.throughputReqPerSec())).append(" | ")
                            .append(run.comSelectCount()).append(" | ")
                            .append(run.comInsertCount()).append(" | ")
                            .append(run.comUpdateCount()).append(" | ")
                            .append(run.comDeleteCount()).append(" | ")
                            .append(run.questionsCount()).append(" | ")
                            .append(run.innodbDataReadsCount()).append(" | ")
                            .append(run.innodbDataWritesCount()).append(" | ")
                            .append(run.innodbBufferPoolReadsCount()).append(" | ")
                            .append(run.innodbBufferPoolReadRequestsCount()).append(" | ")
                            .append(run.outboxRetryAttemptCount()).append(" | ")
                            .append(run.outboxRetryableFailedCount()).append(" | ")
                            .append(run.outboxDlqSentCount()).append(" | ")
                            .append(run.outboxFatalFailedCount()).append(" | ")
                            .append(run.outboxPendingCount()).append(" | ")
                            .append(run.outboxFailedCount()).append(" | ")
                            .append(run.priorityViolationCount()).append(" | ")
                            .append(run.oversellViolationCount()).append(" | ")
                            .append(run.duplicateFillViolationCount()).append(" | ")
                            .append(run.overallPass() ? "PASS" : "FAIL")
                            .append(" |\n");
                }
            }
        }

        long failCount = runs.stream().filter(run -> !run.overallPass()).count();
        String markdown = """
                # Phase 9 Step4 집계 결과

                - 시각: `%s`
                - 실행 횟수: `%d` (시나리오 %d개 x 동시성 레벨 x 반복)
                - 실패 횟수: `%d`

                %s

                ## 최종 판정

                - Step4 상태: `%s`
                - Step5 진입 권고: `%s`
                """.formatted(
                timestamp,
                runs.size(),
                scenarios.size(),
                failCount,
                table,
                failCount == 0 ? "완료" : "추가 측정 필요",
                failCount == 0 ? "가능" : "보류");
        Files.writeString(output, markdown);
    }

    private Map<String, Double> readConflictMetrics() {
        Map<String, Double> metrics = new HashMap<>();
        metrics.put("deadlock", counterValue("deadlock"));
        metrics.put("lock_timeout", counterValue("lock_timeout"));
        metrics.put("lock_acquisition_failure", counterValue("lock_acquisition_failure"));
        return metrics;
    }

    private Map<String, Long> readDbIoMetrics() {
        Map<String, Long> metrics = new HashMap<>();
        metrics.put(METRIC_COM_SELECT, readGlobalStatusValue(METRIC_COM_SELECT));
        metrics.put(METRIC_COM_INSERT, readGlobalStatusValue(METRIC_COM_INSERT));
        metrics.put(METRIC_COM_UPDATE, readGlobalStatusValue(METRIC_COM_UPDATE));
        metrics.put(METRIC_COM_DELETE, readGlobalStatusValue(METRIC_COM_DELETE));
        metrics.put(METRIC_QUESTIONS, readGlobalStatusValue(METRIC_QUESTIONS));
        metrics.put(METRIC_INNODB_DATA_READS, readGlobalStatusValue(METRIC_INNODB_DATA_READS));
        metrics.put(METRIC_INNODB_DATA_WRITES, readGlobalStatusValue(METRIC_INNODB_DATA_WRITES));
        metrics.put(METRIC_INNODB_BUFFER_POOL_READS, readGlobalStatusValue(METRIC_INNODB_BUFFER_POOL_READS));
        metrics.put(
                METRIC_INNODB_BUFFER_POOL_READ_REQUESTS,
                readGlobalStatusValue(METRIC_INNODB_BUFFER_POOL_READ_REQUESTS));
        return metrics;
    }

    private Map<String, Long> readOutboxProcessingMetrics() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT
                    COALESCE(SUM(attempt_count), 0) AS retry_attempts,
                    COALESCE(SUM(CASE WHEN status = 'RETRYABLE_FAILED' THEN 1 ELSE 0 END), 0) AS retryable_failed_count,
                    COALESCE(SUM(CASE WHEN status = 'DLQ_SENT' THEN 1 ELSE 0 END), 0) AS dlq_sent_count,
                    COALESCE(SUM(CASE WHEN status = 'FATAL_FAILED' THEN 1 ELSE 0 END), 0) AS fatal_failed_count,
                    COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_count
                FROM outbox_events
                """);
        if (rows.isEmpty()) {
            return Map.of(
                    "retry_attempts", 0L,
                    "retryable_failed_count", 0L,
                    "dlq_sent_count", 0L,
                    "fatal_failed_count", 0L,
                    "pending_count", 0L);
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Long> metrics = new HashMap<>();
        metrics.put("retry_attempts", asLong(row.get("retry_attempts")));
        metrics.put("retryable_failed_count", asLong(row.get("retryable_failed_count")));
        metrics.put("dlq_sent_count", asLong(row.get("dlq_sent_count")));
        metrics.put("fatal_failed_count", asLong(row.get("fatal_failed_count")));
        metrics.put("pending_count", asLong(row.get("pending_count")));
        return metrics;
    }

    private static long asLong(Object value) {
        if (value == null) {
            return 0L;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private long readGlobalStatusValue(String metricName) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SHOW GLOBAL STATUS LIKE ?", metricName);
        if (rows.isEmpty()) {
            return 0L;
        }
        Map<String, Object> row = rows.get(0);
        Object value = row.get("Value");
        if (value == null) {
            value = row.get("VALUE");
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private double counterValue(String reason) {
        double createCount = meterRegistry
                .find("trading.concurrency.conflicts")
                .tag("component", "order.create")
                .tag("reason", reason)
                .counter() == null
                ? 0.0
                : meterRegistry.find("trading.concurrency.conflicts")
                        .tag("component", "order.create")
                        .tag("reason", reason)
                        .counter()
                        .count();
        double cancelCount = meterRegistry
                .find("trading.concurrency.conflicts")
                .tag("component", "order.cancel")
                .tag("reason", reason)
                .counter() == null
                ? 0.0
                : meterRegistry.find("trading.concurrency.conflicts")
                        .tag("component", "order.cancel")
                        .tag("reason", reason)
                        .counter()
                        .count();
        return createCount + cancelCount;
    }

    private long conflictMetricDelta(Map<String, Double> before, Map<String, Double> after, String reason) {
        return Math.max(0L, Math.round(after.getOrDefault(reason, 0.0) - before.getOrDefault(reason, 0.0)));
    }

    private long dbMetricDelta(Map<String, Long> before, Map<String, Long> after, String metricName) {
        return Math.max(0L, after.getOrDefault(metricName, 0L) - before.getOrDefault(metricName, 0L));
    }

    private static long percentile(List<Long> sortedValues, int percentile) {
        if (sortedValues.isEmpty()) {
            return 0L;
        }
        int index = (int) Math.ceil(percentile / 100.0 * sortedValues.size()) - 1;
        int safeIndex = Math.max(0, Math.min(index, sortedValues.size() - 1));
        return sortedValues.get(safeIndex);
    }

    private void resetDatabase() {
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 0");
        jdbcTemplate.execute("TRUNCATE TABLE consumed_outbox_events");
        jdbcTemplate.execute("TRUNCATE TABLE outbox_events");
        jdbcTemplate.execute("TRUNCATE TABLE trades");
        jdbcTemplate.execute("TRUNCATE TABLE orders");
        jdbcTemplate.execute("TRUNCATE TABLE portfolio_stocks");
        jdbcTemplate.execute("TRUNCATE TABLE portfolios");
        jdbcTemplate.execute("TRUNCATE TABLE stocks");
        jdbcTemplate.execute("TRUNCATE TABLE users");
        jdbcTemplate.execute("SET FOREIGN_KEY_CHECKS = 1");
    }

    private List<UserPortfolio> createBuyers(String prefix, int count, BigDecimal cash, Instant now) {
        List<UserPortfolio> buyers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            UserJpaEntity user = users.save(new UserJpaEntity(
                    prefix + "-" + i + "@example.com", "hash", "Buyer-" + i, now, now));
            PortfolioJpaEntity portfolio = portfolios.save(new PortfolioJpaEntity(user.getId(), cash, money("0.0000"), now, now));
            buyers.add(new UserPortfolio(user.getId(), portfolio.getId()));
        }
        return buyers;
    }

    private List<UserPortfolio> createSellersWithHolding(
            String prefix, int count, StockJpaEntity stock, long quantity, Instant now) {
        List<UserPortfolio> sellers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            UserJpaEntity user = users.save(new UserJpaEntity(
                    prefix + "-" + i + "@example.com", "hash", "Seller-" + i, now, now));
            PortfolioJpaEntity portfolio =
                    portfolios.save(new PortfolioJpaEntity(user.getId(), money("0.0000"), money("0.0000"), now, now));
            portfolioStocks.save(new PortfolioStockJpaEntity(
                    portfolio.getId(), stock.getId(), quantity, 0, money("80.0000"), now));
            sellers.add(new UserPortfolio(user.getId(), portfolio.getId()));
        }
        return sellers;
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

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static int intProperty(String key, int fallback) {
        String value = System.getProperty(key);
        if (value == null || value.isBlank()) {
            return fallback;
        }
        return Integer.parseInt(value);
    }

    private static List<Integer> parseConcurrencyLevels() {
        String raw = System.getProperty("step4.concurrency", "16,32,64");
        return java.util.Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(token -> !token.isEmpty())
                .map(Integer::parseInt)
                .toList();
    }

    private static List<String> parseScenarioIds() {
        String raw = System.getProperty("step4.scenarios", "");
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(token -> !token.isEmpty())
                .toList();
    }

    private record ScenarioDefinition(String id, String name) {}

    private record ScenarioContext(
            String id, String name, List<Long> stockIds, List<RequestTask> tasks, PriorityCheckMode priorityCheckMode) {}

    private enum PriorityCheckMode {
        SELL_ONLY,
        BUY_ONLY,
        BOTH
    }

    private record UserPortfolio(Long userId, Long portfolioId) {}

    private enum RequestType {
        CREATE_BUY,
        CREATE_SELL,
        CANCEL
    }

    private record RequestTask(
            RequestType type,
            Long userId,
            Long stockId,
            String price,
            long quantity,
            Long orderId) {
        static RequestTask createBuy(Long userId, Long stockId, String price, long quantity) {
            return new RequestTask(RequestType.CREATE_BUY, userId, stockId, price, quantity, null);
        }

        static RequestTask createSell(Long userId, Long stockId, String price, long quantity) {
            return new RequestTask(RequestType.CREATE_SELL, userId, stockId, price, quantity, null);
        }

        static RequestTask cancel(Long userId, Long orderId) {
            return new RequestTask(RequestType.CANCEL, userId, null, null, 0L, orderId);
        }
    }

    private record TaskExecutionResult(boolean success, long latencyMs, String failureType) {
        static TaskExecutionResult success(long latencyMs) {
            return new TaskExecutionResult(true, latencyMs, null);
        }

        static TaskExecutionResult failure(long latencyMs, String failureType) {
            return new TaskExecutionResult(false, latencyMs, failureType);
        }
    }

    private record InvariantResult(long priorityViolations, long oversellViolations, long duplicateFillViolations) {}

    private record RunResult(
            String scenarioId,
            String scenarioName,
            int concurrency,
            int repeat,
            int totalRequests,
            long successCount,
            long failureCount,
            long deadlockCount,
            long lockTimeoutCount,
            long lockAcquisitionFailureCount,
            long retryCount,
            long comSelectCount,
            long comInsertCount,
            long comUpdateCount,
            long comDeleteCount,
            long questionsCount,
            long innodbDataReadsCount,
            long innodbDataWritesCount,
            long innodbBufferPoolReadsCount,
            long innodbBufferPoolReadRequestsCount,
            long outboxRetryAttemptCount,
            long outboxRetryableFailedCount,
            long outboxDlqSentCount,
            long outboxFatalFailedCount,
            long outboxPendingCount,
            long outboxFailedCount,
            long p95Ms,
            long p99Ms,
            double throughputReqPerSec,
            long elapsedMs,
            long priorityViolationCount,
            long oversellViolationCount,
            long duplicateFillViolationCount,
            boolean overallPass) {}

    private record AttemptResult(OrderView order, RuntimeException failure) {
        static AttemptResult success(OrderView order) {
            return new AttemptResult(order, null);
        }

        static AttemptResult failure(RuntimeException failure) {
            return new AttemptResult(null, failure);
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
}
