package com.example.trading.order.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.infrastructure.persistence.OrderJpaEntity;
import com.example.trading.order.infrastructure.persistence.OrderJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioJpaRepository;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaEntity;
import com.example.trading.portfolio.infrastructure.persistence.PortfolioStockJpaRepository;
import com.example.trading.realtime.application.RealtimeQuoteUpdate;
import com.example.trading.realtime.application.RealtimeTradeUpdate;
import com.example.trading.realtime.application.RealtimeUpdatePublisher;
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:orderapi;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.flyway.enabled=true",
    "trading.auth.jwt-secret=test-secret-for-order-api"
})
class OrderApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    void createBuyLimitOrderReservesCashForAuthenticatedUser() throws Exception {
        // 상황: 인증 사용자가 지정가 매수 주문을 생성한다.
        UserSession session = signup("buy-limit@example.com");
        StockJpaEntity stock = stock("BUY1", "Buy One", "100.0000");

        // 실행: 주문 생성 API를 호출한다. 요청의 userId는 무시되고 인증 사용자 기준으로 처리되어야 한다.
        MvcResult result = mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": 999999,
                                  "stockId": %d,
                                  "side": "BUY",
                                  "orderType": "LIMIT",
                                  "limitPrice": 100.0000,
                                  "quantity": 10
                                }
                                """
                                .formatted(stock.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.side").value("BUY"))
                .andExpect(jsonPath("$.orderType").value("LIMIT"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.quantity").value(10))
                .andExpect(jsonPath("$.remainingQuantity").value(10))
                .andExpect(jsonPath("$.reservationPrice").value(100.0000))
                .andReturn();

        // 검증: 예약 현금이 증가하고 주문 소유자가 인증 사용자로 고정된다.
        Long orderId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        OrderJpaEntity order = orders.findById(orderId).orElseThrow();

        assertThat(portfolio.getAvailableCash()).isEqualByComparingTo("999000.0000");
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("1000.0000");
        assertThat(order.getUserId()).isEqualTo(session.userId());
    }

    @Test
    void createMarketBuyOrderUsesLastTradedPriceReservation() throws Exception {
        // 상황: 시장가 매수 주문은 생성 시점의 마지막 체결가를 예약 기준으로 사용한다.
        UserSession session = signup("buy-market@example.com");
        StockJpaEntity stock = stock("BUYM", "Buy Market", "125.5000");

        // 실행: 시장가 매수 주문을 생성한다.
        mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "BUY",
                                  "orderType": "MARKET",
                                  "quantity": 2
                                }
                                """
                                .formatted(stock.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reservationPrice").value(125.5000));

        // 검증: 예약 현금이 lastTradedPrice * quantity 만큼 증가한다.
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("251.0000");
    }

    @Test
    void createBuyOrderRejectsInsufficientCash() throws Exception {
        // 상황: 가용 현금을 초과하는 매수 주문은 거부되어야 한다.
        UserSession session = signup("insufficient-cash@example.com");
        StockJpaEntity stock = stock("POOR", "Poor Corp", "100.0000");

        // 실행 + 검증: 주문 생성이 DOMAIN_RULE_VIOLATION으로 실패한다.
        mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "BUY",
                                  "orderType": "LIMIT",
                                  "limitPrice": 1000001.0000,
                                  "quantity": 1
                                }
                                """
                                .formatted(stock.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOMAIN_RULE_VIOLATION"));
    }

    @Test
    void createSellOrderReservesShares() throws Exception {
        // 상황: 보유 수량이 있는 사용자가 지정가 매도 주문을 생성한다.
        UserSession session = signup("sell-limit@example.com");
        StockJpaEntity stock = stock("SELL1", "Sell One", "100.0000");
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolio.getId(), stock.getId(), 20, 5, money("80.0000"), Instant.now()));

        // 실행: 매도 주문 생성 API를 호출한다.
        mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "SELL",
                                  "orderType": "LIMIT",
                                  "limitPrice": 110.0000,
                                  "quantity": 10
                                }
                                """
                                .formatted(stock.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.side").value("SELL"));

        // 검증: reservedQuantity가 주문 수량만큼 증가한다.
        PortfolioStockJpaEntity holding =
                portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()).orElseThrow();
        assertThat(holding.getQuantity()).isEqualTo(20);
        assertThat(holding.getReservedQuantity()).isEqualTo(15);
    }

    @Test
    void createSellOrderRejectsInsufficientSellableQuantity() throws Exception {
        // 상황: 매도 가능 수량이 없으면 매도 주문은 거부되어야 한다.
        UserSession session = signup("insufficient-shares@example.com");
        StockJpaEntity stock = stock("NOSH", "No Shares", "100.0000");

        // 실행 + 검증: 주문 생성이 DOMAIN_RULE_VIOLATION으로 실패한다.
        mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "SELL",
                                  "orderType": "LIMIT",
                                  "limitPrice": 110.0000,
                                  "quantity": 1
                                }
                                """
                                .formatted(stock.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOMAIN_RULE_VIOLATION"));
    }

    @Test
    void cancelBuyOrderReleasesRemainingReservedCash() throws Exception {
        // 상황: 미체결 잔량이 있는 매수 주문을 취소한다.
        UserSession session = signup("cancel-buy@example.com");
        StockJpaEntity stock = stock("CBUY", "Cancel Buy", "100.0000");
        Long orderId = createLimitBuy(session, stock, "100.0000", 3);

        // 실행: 취소 API를 호출한다.
        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + session.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // 검증: 예약 현금이 전부 해제되고 주문 상태가 CANCELLED가 된다.
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        assertThat(portfolio.getAvailableCash()).isEqualByComparingTo("1000000.0000");
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("0.0000");
        assertThat(orders.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancelSellOrderReleasesRemainingReservedShares() throws Exception {
        // 상황: 미체결 잔량이 있는 매도 주문을 취소한다.
        UserSession session = signup("cancel-sell@example.com");
        StockJpaEntity stock = stock("CSEL", "Cancel Sell", "100.0000");
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolio.getId(), stock.getId(), 20, 0, money("80.0000"), Instant.now()));

        Long orderId = createLimitSell(session, stock, "110.0000", 7);

        // 실행: 취소 API를 호출한다.
        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + session.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // 검증: reservedQuantity가 0으로 복구된다.
        PortfolioStockJpaEntity holding =
                portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()).orElseThrow();
        assertThat(holding.getReservedQuantity()).isZero();
    }

    @Test
    void cancelRejectsOtherUsersOrder() throws Exception {
        // 상황: 다른 사용자의 주문을 취소하려고 한다.
        UserSession owner = signup("owner@example.com");
        UserSession other = signup("other@example.com");
        StockJpaEntity stock = stock("OWNR", "Owner Corp", "100.0000");
        Long orderId = createLimitBuy(owner, stock, "100.0000", 1);

        // 실행 + 검증: 소유자가 아니므로 NOT_FOUND를 반환한다.
        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void orderApiRequiresAuthentication() throws Exception {
        // 검증: 인증 없이 주문 API를 호출하면 401을 반환한다.
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossingBuyOrderCreatesTradeAndReflectsPortfolios() throws Exception {
        // 상황: 기존 매도 주문과 신규 매수 주문이 교차되어 체결 가능한 상태다.
        UserSession seller = signup("seller-match@example.com");
        UserSession buyer = signup("buyer-match@example.com");
        StockJpaEntity stock = stock("MTCH", "Match Corp", "90.0000");
        PortfolioJpaEntity sellerPortfolio = portfolios.findByUserId(seller.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 20, 0, money("70.0000"), Instant.now()));

        Long sellOrderId = createLimitSell(seller, stock, "100.0000", 10);
        Long buyOrderId = createLimitBuy(buyer, stock, "110.0000", 6);
        // 실행: 비동기 체결 완료까지 대기한다.
        awaitUntil(() -> trades.findByParticipatingOrderIds(java.util.List.of(buyOrderId, sellOrderId)).size() == 1, 5000);

        // 검증: 주문 상태, 포트폴리오, 보유 종목, 마지막 체결가, 조회 API 결과가 일관돼야 한다.
        OrderJpaEntity sellOrder = orders.findById(sellOrderId).orElseThrow();
        OrderJpaEntity buyOrder = orders.findById(buyOrderId).orElseThrow();
        PortfolioJpaEntity buyerPortfolio = portfolios.findByUserId(buyer.userId()).orElseThrow();
        PortfolioJpaEntity refreshedSellerPortfolio = portfolios.findByUserId(seller.userId()).orElseThrow();
        PortfolioStockJpaEntity sellerHolding =
                portfolioStocks.findByPortfolioIdAndStockId(sellerPortfolio.getId(), stock.getId()).orElseThrow();
        PortfolioStockJpaEntity buyerHolding =
                portfolioStocks.findByPortfolioIdAndStockId(buyerPortfolio.getId(), stock.getId()).orElseThrow();

        assertThat(sellOrder.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(sellOrder.getFilledQuantity()).isEqualTo(6);
        assertThat(sellOrder.getRemainingQuantity()).isEqualTo(4);
        assertThat(buyOrder.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(buyOrder.getFilledQuantity()).isEqualTo(6);
        assertThat(buyerPortfolio.getAvailableCash()).isEqualByComparingTo("999400.0000");
        assertThat(buyerPortfolio.getReservedCash()).isEqualByComparingTo("0.0000");
        assertThat(refreshedSellerPortfolio.getAvailableCash()).isEqualByComparingTo("1000600.0000");
        assertThat(sellerHolding.getQuantity()).isEqualTo(14);
        assertThat(sellerHolding.getReservedQuantity()).isEqualTo(4);
        assertThat(buyerHolding.getQuantity()).isEqualTo(6);
        assertThat(buyerHolding.getAverageBuyPrice()).isEqualByComparingTo("100.0000");
        assertThat(stocks.findById(stock.getId()).orElseThrow().getLastTradedPrice()).isEqualByComparingTo("100.0000");

        mockMvc.perform(get("/orders").header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(buyOrderId))
                .andExpect(jsonPath("$[0].status").value("FILLED"));

        mockMvc.perform(get("/orders/{orderId}", buyOrderId).header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(buyOrderId))
                .andExpect(jsonPath("$.avgFilledPrice").value(100.0000));

        mockMvc.perform(get("/orders/{orderId}", sellOrderId).header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/portfolio").header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableCash").value(999400.0000))
                .andExpect(jsonPath("$.reservedCash").value(0.0000))
                .andExpect(jsonPath("$.holdings[0].stockCode").value("MTCH"))
                .andExpect(jsonPath("$.holdings[0].quantity").value(6));

        mockMvc.perform(get("/trades").header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].buyOrderId").value(buyOrderId))
                .andExpect(jsonPath("$[0].sellOrderId").value(sellOrderId))
                .andExpect(jsonPath("$[0].tradePrice").value(100.0000))
                .andExpect(jsonPath("$[0].tradeQuantity").value(6));

        verify(realtimeUpdatePublisher, atLeastOnce()).publishOrder(eq(buyer.userId()), any());
        verify(realtimeUpdatePublisher, atLeastOnce()).publishOrder(eq(seller.userId()), any());
        verify(realtimeUpdatePublisher, atLeastOnce()).publishPortfolio(eq(buyer.userId()), any());
        verify(realtimeUpdatePublisher, atLeastOnce()).publishPortfolio(eq(seller.userId()), any());
        verify(realtimeUpdatePublisher, atLeastOnce()).publishQuote(any(RealtimeQuoteUpdate.class));
        verify(realtimeUpdatePublisher, atLeastOnce()).publishTrade(any(RealtimeTradeUpdate.class));
    }

    @Test
    void buyIncomingMatchesLowestSellPriceThenEarliestSellOrder() throws Exception {
        // 상황: 같은 종목에 여러 SELL 후보가 있고, BUY incoming이 순차적으로 들어온다.
        UserSession sellOld = signup("sell-old-priority@example.com");
        UserSession sellBest = signup("sell-best-priority@example.com");
        UserSession sellNew = signup("sell-new-priority@example.com");
        UserSession buyer = signup("buy-priority@example.com");
        StockJpaEntity stock = stock("BPRI", "Buy Priority", "100.0000");

        PortfolioJpaEntity sellOldPortfolio = portfolios.findByUserId(sellOld.userId()).orElseThrow();
        PortfolioJpaEntity sellBestPortfolio = portfolios.findByUserId(sellBest.userId()).orElseThrow();
        PortfolioJpaEntity sellNewPortfolio = portfolios.findByUserId(sellNew.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellOldPortfolio.getId(), stock.getId(), 1, 0, money("80.0000"), Instant.now()));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellBestPortfolio.getId(), stock.getId(), 1, 0, money("80.0000"), Instant.now()));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellNewPortfolio.getId(), stock.getId(), 1, 0, money("80.0000"), Instant.now()));

        Long sellOldOrderId = createLimitSell(sellOld, stock, "100.0000", 1);
        Long sellBestOrderId = createLimitSell(sellBest, stock, "99.0000", 1);
        Long sellNewOrderId = createLimitSell(sellNew, stock, "100.0000", 1);

        // 실행 1: 첫 BUY incoming 체결 결과를 확인한다.
        Long firstBuyOrderId = createLimitBuy(buyer, stock, "110.0000", 1);
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(
                                firstBuyOrderId, sellOldOrderId, sellBestOrderId, sellNewOrderId))
                        .size()
                        == 1,
                5000);
        List<com.example.trading.trade.infrastructure.persistence.TradeJpaEntity> firstTrades =
                trades.findByParticipatingOrderIds(List.of(firstBuyOrderId, sellOldOrderId, sellBestOrderId, sellNewOrderId));
        assertThat(firstTrades).hasSize(1);
        assertThat(firstTrades.get(0).getSellOrderId()).isEqualTo(sellBestOrderId);
        assertThat(firstTrades.get(0).getTradePrice()).isEqualByComparingTo("99.0000");

        // 실행 2: 두 번째 BUY incoming 체결 결과를 확인한다.
        Long secondBuyOrderId = createLimitBuy(buyer, stock, "110.0000", 1);
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(
                                firstBuyOrderId, secondBuyOrderId, sellOldOrderId, sellBestOrderId, sellNewOrderId))
                        .size()
                        == 2,
                5000);
        List<com.example.trading.trade.infrastructure.persistence.TradeJpaEntity> allTrades =
                trades.findByParticipatingOrderIds(List.of(
                        firstBuyOrderId, secondBuyOrderId, sellOldOrderId, sellBestOrderId, sellNewOrderId));
        assertThat(allTrades).hasSize(2);
        assertThat(allTrades)
                .filteredOn(trade -> trade.getSellOrderId().equals(sellOldOrderId))
                .hasSize(1);
        // 검증: 동일 가격 SELL 후보 중에서는 먼저 생성된 주문(sellOld)이 우선 체결된다.
        assertThat(allTrades)
                .filteredOn(trade -> trade.getSellOrderId().equals(sellNewOrderId))
                .isEmpty();
    }

    @Test
    void buyIncomingSplitsAcrossPriceLevelsBySellPricePriority() throws Exception {
        // 상황: BUY 5주가 들어올 때 SELL 호가가 99원 4주, 100원 4주로 나뉘어 있다.
        // 목적: 가격 우선 원칙에 따라 99원 4주를 먼저 체결하고 부족분 1주를 100원에서 체결해야 한다.
        UserSession sellAt99 = signup("sell-99-split@example.com");
        UserSession sellAt100 = signup("sell-100-split@example.com");
        UserSession buyer = signup("buy-split@example.com");
        StockJpaEntity stock = stock("BSPL", "Buy Split", "100.0000");

        PortfolioJpaEntity sellAt99Portfolio = portfolios.findByUserId(sellAt99.userId()).orElseThrow();
        PortfolioJpaEntity sellAt100Portfolio = portfolios.findByUserId(sellAt100.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellAt99Portfolio.getId(), stock.getId(), 4, 0, money("80.0000"), Instant.now()));
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellAt100Portfolio.getId(), stock.getId(), 4, 0, money("80.0000"), Instant.now()));

        Long sell99OrderId = createLimitSell(sellAt99, stock, "99.0000", 4);
        Long sell100OrderId = createLimitSell(sellAt100, stock, "100.0000", 4);

        Long buyOrderId = createLimitBuy(buyer, stock, "100.0000", 5);
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(buyOrderId, sell99OrderId, sell100OrderId)).size() == 2,
                5000);

        List<com.example.trading.trade.infrastructure.persistence.TradeJpaEntity> matchedTrades =
                trades.findByParticipatingOrderIds(List.of(buyOrderId, sell99OrderId, sell100OrderId));
        assertThat(matchedTrades).hasSize(2);
        assertThat(matchedTrades)
                .filteredOn(trade -> trade.getSellOrderId().equals(sell99OrderId))
                .singleElement()
                .satisfies(trade -> {
                    assertThat(trade.getTradePrice()).isEqualByComparingTo("99.0000");
                    assertThat(trade.getTradeQuantity()).isEqualTo(4);
                });
        assertThat(matchedTrades)
                .filteredOn(trade -> trade.getSellOrderId().equals(sell100OrderId))
                .singleElement()
                .satisfies(trade -> {
                    assertThat(trade.getTradePrice()).isEqualByComparingTo("100.0000");
                    assertThat(trade.getTradeQuantity()).isEqualTo(1);
                });

        OrderJpaEntity sell99Order = orders.findById(sell99OrderId).orElseThrow();
        OrderJpaEntity sell100Order = orders.findById(sell100OrderId).orElseThrow();
        OrderJpaEntity buyOrder = orders.findById(buyOrderId).orElseThrow();
        assertThat(sell99Order.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(sell99Order.getRemainingQuantity()).isZero();
        assertThat(sell100Order.getStatus()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(sell100Order.getFilledQuantity()).isEqualTo(1);
        assertThat(sell100Order.getRemainingQuantity()).isEqualTo(3);
        assertThat(buyOrder.getStatus()).isEqualTo(OrderStatus.FILLED);
        assertThat(buyOrder.getRemainingQuantity()).isZero();
    }

    @Test
    void sellIncomingMatchesHighestBuyPriceThenEarliestBuyOrder() throws Exception {
        // 상황: 같은 종목에 여러 BUY 후보가 있고, SELL incoming이 순차적으로 들어온다.
        UserSession buyOld = signup("buy-old-priority@example.com");
        UserSession buyBest = signup("buy-best-priority@example.com");
        UserSession buyNew = signup("buy-new-priority@example.com");
        UserSession seller = signup("sell-priority@example.com");
        StockJpaEntity stock = stock("SPRI", "Sell Priority", "100.0000");

        PortfolioJpaEntity sellerPortfolio = portfolios.findByUserId(seller.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 2, 0, money("80.0000"), Instant.now()));

        Long buyOldOrderId = createLimitBuy(buyOld, stock, "100.0000", 1);
        Long buyBestOrderId = createLimitBuy(buyBest, stock, "101.0000", 1);
        Long buyNewOrderId = createLimitBuy(buyNew, stock, "100.0000", 1);

        // 실행 1: 첫 SELL incoming 체결 결과를 확인한다.
        Long firstSellOrderId = createLimitSell(seller, stock, "90.0000", 1);
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(
                                firstSellOrderId, buyOldOrderId, buyBestOrderId, buyNewOrderId))
                        .size()
                        == 1,
                5000);
        List<com.example.trading.trade.infrastructure.persistence.TradeJpaEntity> firstTrades =
                trades.findByParticipatingOrderIds(List.of(firstSellOrderId, buyOldOrderId, buyBestOrderId, buyNewOrderId));
        assertThat(firstTrades).hasSize(1);
        assertThat(firstTrades.get(0).getBuyOrderId()).isEqualTo(buyBestOrderId);
        assertThat(firstTrades.get(0).getTradePrice()).isEqualByComparingTo("101.0000");

        // 실행 2: 두 번째 SELL incoming 체결 결과를 확인한다.
        Long secondSellOrderId = createLimitSell(seller, stock, "90.0000", 1);
        awaitUntil(
                () -> trades.findByParticipatingOrderIds(List.of(
                                firstSellOrderId, secondSellOrderId, buyOldOrderId, buyBestOrderId, buyNewOrderId))
                        .size()
                        == 2,
                5000);
        List<com.example.trading.trade.infrastructure.persistence.TradeJpaEntity> allTrades =
                trades.findByParticipatingOrderIds(List.of(
                        firstSellOrderId, secondSellOrderId, buyOldOrderId, buyBestOrderId, buyNewOrderId));
        assertThat(allTrades).hasSize(2);
        assertThat(allTrades)
                .filteredOn(trade -> trade.getBuyOrderId().equals(buyOldOrderId))
                .hasSize(1);
        // 검증: 동일 가격 BUY 후보 중에서는 먼저 생성된 주문(buyOld)이 우선 체결된다.
        assertThat(allTrades)
                .filteredOn(trade -> trade.getBuyOrderId().equals(buyNewOrderId))
                .isEmpty();
    }

    private Long createLimitBuy(UserSession session, StockJpaEntity stock, String price, long quantity) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "BUY",
                                  "orderType": "LIMIT",
                                  "limitPrice": %s,
                                  "quantity": %d
                                }
                                """
                                .formatted(stock.getId(), price, quantity)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private Long createLimitSell(UserSession session, StockJpaEntity stock, String price, long quantity) throws Exception {
        MvcResult result = mockMvc.perform(post("/orders")
                        .header("Authorization", "Bearer " + session.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "stockId": %d,
                                  "side": "SELL",
                                  "orderType": "LIMIT",
                                  "limitPrice": %s,
                                  "quantity": %d
                                }
                                """
                                .formatted(stock.getId(), price, quantity)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private UserSession signup(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "password123",
                                  "name": "Test User"
                                }
                                """
                                .formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();

        var response = objectMapper.readTree(result.getResponse().getContentAsString());
        return new UserSession(response.get("userId").asLong(), response.get("accessToken").asText());
    }

    private StockJpaEntity stock(String code, String name, String lastTradedPrice) {
        return stocks.save(new StockJpaEntity(code, name, money(lastTradedPrice), TradingStatus.ACTIVE, Instant.now()));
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

    private record UserSession(Long userId, String token) {}
}
