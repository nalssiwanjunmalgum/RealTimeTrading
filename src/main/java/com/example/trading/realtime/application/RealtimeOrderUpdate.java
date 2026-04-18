package com.example.trading.realtime.application;

import com.example.trading.order.application.OrderView;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import java.math.BigDecimal;
import java.time.Instant;

public record RealtimeOrderUpdate(
        RealtimeEventType type,
        Long orderId,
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
        Instant occurredAt) {

    public static RealtimeOrderUpdate from(RealtimeEventType type, OrderView order, Instant occurredAt) {
        return new RealtimeOrderUpdate(
                type,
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
                occurredAt);
    }
}
