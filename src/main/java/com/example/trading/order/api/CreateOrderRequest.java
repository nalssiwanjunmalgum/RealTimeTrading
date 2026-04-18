package com.example.trading.order.api;

import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record CreateOrderRequest(
        @NotNull @Positive Long stockId,
        @NotNull OrderSide side,
        @NotNull OrderType orderType,
        @Positive BigDecimal limitPrice,
        @Positive long quantity) {}
