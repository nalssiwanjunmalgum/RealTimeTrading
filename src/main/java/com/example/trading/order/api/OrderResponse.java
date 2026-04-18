package com.example.trading.order.api;

import com.example.trading.order.application.OrderView;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import java.math.BigDecimal;
import java.time.Instant;

public record OrderResponse(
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
        Instant cancelledAt) {

    public static OrderResponse from(OrderView order) {
        return new OrderResponse(
                order.id(),
                order.stockId(),
                order.side(),
                order.orderType(),
                order.limitPrice(),
                order.reservationPrice(),
                order.quantity(),
                order.filledQuantity(),
                order.remainingQuantity(),
                order.avgFilledPrice(),
                order.status(),
                order.createdAt(),
                order.updatedAt(),
                order.cancelledAt());
    }
}
