package com.example.trading.trade.api;

import com.example.trading.trade.application.TradeView;
import java.math.BigDecimal;
import java.time.Instant;

public record TradeResponse(
        Long id, Long buyOrderId, Long sellOrderId, Long stockId, BigDecimal tradePrice, long tradeQuantity, Instant executedAt) {

    public static TradeResponse from(TradeView trade) {
        return new TradeResponse(
                trade.id(),
                trade.buyOrderId(),
                trade.sellOrderId(),
                trade.stockId(),
                trade.tradePrice(),
                trade.tradeQuantity(),
                trade.executedAt());
    }
}
