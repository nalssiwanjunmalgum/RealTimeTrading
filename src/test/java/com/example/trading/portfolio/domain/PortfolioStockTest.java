package com.example.trading.portfolio.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PortfolioStockTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void reserveSharesIncreasesReservedQuantityOnlyWithinSellableQuantity() {
        PortfolioStock holding = new PortfolioStock(1L, 1L, 1L, 10, 2, money("100"), NOW);

        holding.reserve(8, NOW.plusSeconds(1));

        assertThat(holding.quantity()).isEqualTo(10);
        assertThat(holding.reservedQuantity()).isEqualTo(10);
        assertThat(holding.sellableQuantity()).isZero();
    }

    @Test
    void reserveSharesRejectsInsufficientSellableQuantity() {
        PortfolioStock holding = new PortfolioStock(1L, 1L, 1L, 10, 2, money("100"), NOW);

        assertThatThrownBy(() -> holding.reserve(9, NOW.plusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("sellable quantity");
    }

    @Test
    void settleSellRemovesReservedAndTotalQuantity() {
        PortfolioStock holding = new PortfolioStock(1L, 1L, 1L, 10, 4, money("100"), NOW);

        holding.settleSell(3, NOW.plusSeconds(1));

        assertThat(holding.quantity()).isEqualTo(7);
        assertThat(holding.reservedQuantity()).isEqualTo(1);
    }

    @Test
    void applyBuyRecalculatesAverageBuyPrice() {
        PortfolioStock holding = new PortfolioStock(1L, 1L, 1L, 10, 0, money("100"), NOW);

        holding.applyBuy(5, money("200"), NOW.plusSeconds(1));

        assertThat(holding.quantity()).isEqualTo(15);
        assertThat(holding.averageBuyPrice()).isEqualByComparingTo("133.3333");
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
