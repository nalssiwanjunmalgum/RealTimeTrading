package com.example.trading.portfolio.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class PortfolioTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void reserveCashMovesAvailableCashToReservedCash() {
        Portfolio portfolio = new Portfolio(1L, 1L, money("10000"), money("0"), NOW, NOW);

        portfolio.reserveCash(money("2500"), NOW.plusSeconds(1));

        assertThat(portfolio.availableCash()).isEqualByComparingTo("7500");
        assertThat(portfolio.reservedCash()).isEqualByComparingTo("2500");
    }

    @Test
    void reserveCashRejectsInsufficientAvailableCash() {
        Portfolio portfolio = new Portfolio(1L, 1L, money("1000"), money("0"), NOW, NOW);

        assertThatThrownBy(() -> portfolio.reserveCash(money("1000.01"), NOW.plusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("available cash");
    }

    @Test
    void releaseReservedCashMovesReservedCashToAvailableCash() {
        Portfolio portfolio = new Portfolio(1L, 1L, money("7000"), money("3000"), NOW, NOW);

        portfolio.releaseReservedCash(money("1000"), NOW.plusSeconds(1));

        assertThat(portfolio.availableCash()).isEqualByComparingTo("8000");
        assertThat(portfolio.reservedCash()).isEqualByComparingTo("2000");
    }

    @Test
    void settleBuyConsumesUsedReservationAndReleasesUnusedReservation() {
        Portfolio portfolio = new Portfolio(1L, 1L, money("7000"), money("3000"), NOW, NOW);

        portfolio.settleBuy(money("2500"), money("500"), NOW.plusSeconds(1));

        assertThat(portfolio.availableCash()).isEqualByComparingTo("7500");
        assertThat(portfolio.reservedCash()).isEqualByComparingTo("0");
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
