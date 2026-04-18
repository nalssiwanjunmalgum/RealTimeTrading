package com.example.trading.stock.application;

import com.example.trading.stock.domain.TradingStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record StockView(
        Long id,
        String stockCode,
        String stockName,
        BigDecimal lastTradedPrice,
        TradingStatus tradingStatus,
        Instant updatedAt) {}
