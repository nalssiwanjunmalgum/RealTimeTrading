package com.example.trading.trade.domain;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TradeTest {

    @Test
    void tradeRejectsNonPositivePriceAndQuantity() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        assertThatThrownBy(() -> new Trade(1L, 1L, 2L, 1L, BigDecimal.ZERO, 10, now))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tradePrice");

        assertThatThrownBy(() -> new Trade(1L, 1L, 2L, 1L, new BigDecimal("100"), 0, now))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tradeQuantity");
    }
}
