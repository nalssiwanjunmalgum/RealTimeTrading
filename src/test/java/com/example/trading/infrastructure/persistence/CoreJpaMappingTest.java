package com.example.trading.infrastructure.persistence;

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
import com.example.trading.stock.domain.TradingStatus;
import com.example.trading.stock.infrastructure.persistence.StockJpaEntity;
import com.example.trading.stock.infrastructure.persistence.StockJpaRepository;
import com.example.trading.trade.infrastructure.persistence.TradeJpaEntity;
import com.example.trading.trade.infrastructure.persistence.TradeJpaRepository;
import com.example.trading.user.infrastructure.persistence.UserJpaEntity;
import com.example.trading.user.infrastructure.persistence.UserJpaRepository;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.TestPropertySource;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:h2:mem:corejpa;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate"
})
class CoreJpaMappingTest {

    @Autowired
    private UserJpaRepository users;

    @Autowired
    private PortfolioJpaRepository portfolios;

    @Autowired
    private StockJpaRepository stocks;

    @Autowired
    private PortfolioStockJpaRepository portfolioStocks;

    @Autowired
    private OrderJpaRepository orders;

    @Autowired
    private TradeJpaRepository trades;

    @Test
    void persistAndQueryCoreEntities() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        UserJpaEntity user = users.save(new UserJpaEntity("user@example.com", "hash", "User", now, now));
        PortfolioJpaEntity portfolio = portfolios.save(
                new PortfolioJpaEntity(user.getId(), money("1000000"), money("0"), now, now));
        StockJpaEntity stock = stocks.save(new StockJpaEntity("ABC", "ABC Corp", money("100"), TradingStatus.ACTIVE, now));
        PortfolioStockJpaEntity holding = portfolioStocks.save(
                new PortfolioStockJpaEntity(portfolio.getId(), stock.getId(), 100, 10, money("95"), now));
        OrderJpaEntity buyOrder = orders.save(new OrderJpaEntity(
                user.getId(),
                portfolio.getId(),
                stock.getId(),
                OrderSide.BUY,
                OrderType.LIMIT,
                money("100"),
                money("100"),
                10,
                0,
                10,
                money("0"),
                OrderStatus.OPEN,
                now,
                now,
                null));
        OrderJpaEntity sellOrder = orders.save(new OrderJpaEntity(
                user.getId(),
                portfolio.getId(),
                stock.getId(),
                OrderSide.SELL,
                OrderType.LIMIT,
                money("100"),
                null,
                10,
                0,
                10,
                money("0"),
                OrderStatus.OPEN,
                now,
                now,
                null));
        TradeJpaEntity trade = trades.save(
                new TradeJpaEntity(buyOrder.getId(), sellOrder.getId(), stock.getId(), money("100"), 10, now));

        assertThat(users.findByEmail("user@example.com")).isPresent();
        assertThat(portfolios.findByUserId(user.getId())).isPresent();
        assertThat(stocks.findByStockCode("ABC")).isPresent();
        assertThat(portfolioStocks.findByPortfolioIdAndStockId(portfolio.getId(), stock.getId()))
                .map(PortfolioStockJpaEntity::getId)
                .contains(holding.getId());
        assertThat(orders.findByUserIdOrderByCreatedAtDesc(user.getId())).hasSize(2);
        assertThat(trades.findByStockIdOrderByExecutedAtDesc(stock.getId()))
                .map(TradeJpaEntity::getId)
                .contains(trade.getId());
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
