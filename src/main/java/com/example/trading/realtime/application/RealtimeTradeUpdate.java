package com.example.trading.realtime.application;

import java.math.BigDecimal;
import java.time.Instant;

public record RealtimeTradeUpdate(
        RealtimeEventType type,
        Long tradeId,
        Long buyOrderId,
        Long sellOrderId,
        Long stockId,
        BigDecimal tradePrice,
        long tradeQuantity,
        Instant occurredAt) {

    public static RealtimeTradeUpdate created(
            Long tradeId, Long buyOrderId, Long sellOrderId, Long stockId, BigDecimal tradePrice, long tradeQuantity, Instant occurredAt) {
        return new RealtimeTradeUpdate(
                RealtimeEventType.TRADE_CREATED,
                tradeId,
                buyOrderId,
                sellOrderId,
                stockId,
                tradePrice,
                tradeQuantity,
                occurredAt);
    }
}
