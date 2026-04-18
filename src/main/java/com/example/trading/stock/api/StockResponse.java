package com.example.trading.stock.api;

import com.example.trading.stock.application.StockView;
import com.example.trading.stock.domain.TradingStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record StockResponse(
        Long id,
        String stockCode,
        String stockName,
        BigDecimal lastTradedPrice,
        TradingStatus tradingStatus,
        Instant updatedAt) {

    public static StockResponse from(StockView stock) {
        return new StockResponse(
                stock.id(),
                stock.stockCode(),
                stock.stockName(),
                stock.lastTradedPrice(),
                stock.tradingStatus(),
                stock.updatedAt());
    }
}
