package com.example.trading.order.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class OrderTest {

    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void fillTransitionsOpenOrderToPartiallyFilledThenFilled() {
        Order order = openLimitOrder(10);

        order.fill(4, money("100"), NOW.plusSeconds(1));

        assertThat(order.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(order.filledQuantity()).isEqualTo(4);
        assertThat(order.remainingQuantity()).isEqualTo(6);
        assertThat(order.avgFilledPrice()).isEqualByComparingTo("100");

        order.fill(6, money("120"), NOW.plusSeconds(2));

        assertThat(order.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.filledQuantity()).isEqualTo(10);
        assertThat(order.remainingQuantity()).isZero();
        assertThat(order.avgFilledPrice()).isEqualByComparingTo("112");
    }

    @Test
    void fillRejectsExecutionQuantityGreaterThanRemainingQuantity() {
        Order order = openLimitOrder(10);

        assertThatThrownBy(() -> order.fill(11, money("100"), NOW.plusSeconds(1)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("remaining quantity");
    }

    @Test
    void cancelAllowsOpenOrPartiallyFilledOrder() {
        Order order = openLimitOrder(10);
        order.fill(4, money("100"), NOW.plusSeconds(1));

        order.cancel(NOW.plusSeconds(2));

        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.cancelledAt()).isEqualTo(NOW.plusSeconds(2));
        assertThat(order.remainingQuantity()).isEqualTo(6);
    }

    @Test
    void cancelRejectsFilledOrder() {
        Order order = openLimitOrder(10);
        order.fill(10, money("100"), NOW.plusSeconds(1));

        assertThatThrownBy(() -> order.cancel(NOW.plusSeconds(2)))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("FILLED");
    }

    @Test
    void marketOrderRejectsLimitPrice() {
        assertThatThrownBy(() -> new Order(
                        1L,
                        1L,
                        1L,
                        1L,
                        OrderSide.BUY,
                        OrderType.MARKET,
                        money("100"),
                        10,
                        0,
                        money("0"),
                        OrderStatus.OPEN,
                        NOW,
                        NOW,
                        null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("market order");
    }

    private static Order openLimitOrder(long quantity) {
        return new Order(
                1L,
                1L,
                1L,
                1L,
                OrderSide.BUY,
                OrderType.LIMIT,
                money("100"),
                quantity,
                0,
                money("0"),
                OrderStatus.OPEN,
                NOW,
                NOW,
                null);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
