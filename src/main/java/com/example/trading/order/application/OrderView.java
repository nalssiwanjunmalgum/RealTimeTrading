package com.example.trading.order.application;

import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import java.math.BigDecimal;
import java.time.Instant;

public record OrderView(
        Long id,
        Long stockId,
        OrderSide side,
        OrderType orderType,
        BigDecimal limitPrice,
        BigDecimal reservationPrice,
        long quantity,
        long filledQuantity,
        long remainingQuantity,
        BigDecimal avgFilledPrice,
        OrderStatus status,
        Instant createdAt,
        Instant updatedAt,
        Instant cancelledAt) {}
