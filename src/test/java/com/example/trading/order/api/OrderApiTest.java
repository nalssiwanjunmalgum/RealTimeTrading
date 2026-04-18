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
        UserSession session = signup("buy-limit@example.com");
        StockJpaEntity stock = stock("BUY1", "Buy One", "100.0000");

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

        Long orderId = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        OrderJpaEntity order = orders.findById(orderId).orElseThrow();

        assertThat(portfolio.getAvailableCash()).isEqualByComparingTo("999000.0000");
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("1000.0000");
        assertThat(order.getUserId()).isEqualTo(session.userId());
    }

    @Test
    void createMarketBuyOrderUsesLastTradedPriceReservation() throws Exception {
        UserSession session = signup("buy-market@example.com");
        StockJpaEntity stock = stock("BUYM", "Buy Market", "125.5000");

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

        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("251.0000");
    }

    @Test
    void createBuyOrderRejectsInsufficientCash() throws Exception {
        UserSession session = signup("insufficient-cash@example.com");
        StockJpaEntity stock = stock("POOR", "Poor Corp", "100.0000");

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
        UserSession session = signup("sell-limit@example.com");
        StockJpaEntity stock = stock("SELL1", "Sell One", "100.0000");
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolio.getId(), stock.getId(), 20, 5, money("80.0000"), Instant.now()));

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

        PortfolioStockJpaEntity holding =
                portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()).orElseThrow();
        assertThat(holding.getQuantity()).isEqualTo(20);
        assertThat(holding.getReservedQuantity()).isEqualTo(15);
    }

    @Test
    void createSellOrderRejectsInsufficientSellableQuantity() throws Exception {
        UserSession session = signup("insufficient-shares@example.com");
        StockJpaEntity stock = stock("NOSH", "No Shares", "100.0000");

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
        UserSession session = signup("cancel-buy@example.com");
        StockJpaEntity stock = stock("CBUY", "Cancel Buy", "100.0000");
        Long orderId = createLimitBuy(session, stock, "100.0000", 3);

        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + session.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        assertThat(portfolio.getAvailableCash()).isEqualByComparingTo("1000000.0000");
        assertThat(portfolio.getReservedCash()).isEqualByComparingTo("0.0000");
        assertThat(orders.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void cancelSellOrderReleasesRemainingReservedShares() throws Exception {
        UserSession session = signup("cancel-sell@example.com");
        StockJpaEntity stock = stock("CSEL", "Cancel Sell", "100.0000");
        PortfolioJpaEntity portfolio = portfolios.findByUserId(session.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(portfolio.getId(), stock.getId(), 20, 0, money("80.0000"), Instant.now()));

        Long orderId = createLimitSell(session, stock, "110.0000", 7);

        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + session.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        PortfolioStockJpaEntity holding =
                portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()).orElseThrow();
        assertThat(holding.getReservedQuantity()).isZero();
    }

    @Test
    void cancelRejectsOtherUsersOrder() throws Exception {
        UserSession owner = signup("owner@example.com");
        UserSession other = signup("other@example.com");
        StockJpaEntity stock = stock("OWNR", "Owner Corp", "100.0000");
        Long orderId = createLimitBuy(owner, stock, "100.0000", 1);

        mockMvc.perform(post("/orders/{orderId}/cancel", orderId).header("Authorization", "Bearer " + other.token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void orderApiRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void crossingBuyOrderCreatesTradeAndReflectsPortfolios() throws Exception {
        UserSession seller = signup("seller-match@example.com");
        UserSession buyer = signup("buyer-match@example.com");
        StockJpaEntity stock = stock("MTCH", "Match Corp", "90.0000");
        PortfolioJpaEntity sellerPortfolio = portfolios.findByUserId(seller.userId()).orElseThrow();
        portfolioStocks.save(new PortfolioStockJpaEntity(
                sellerPortfolio.getId(), stock.getId(), 20, 0, money("70.0000"), Instant.now()));

        Long sellOrderId = createLimitSell(seller, stock, "100.0000", 10);
        Long buyOrderId = createLimitBuy(buyer, stock, "110.0000", 6);
        awaitUntil(() -> trades.findByParticipatingOrderIds(java.util.List.of(buyOrderId, sellOrderId)).size() == 1, 5000);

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
