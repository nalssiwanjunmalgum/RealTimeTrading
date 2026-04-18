package com.example.trading.portfolio.application;

import java.math.BigDecimal;
import java.time.Instant;

public record PortfolioHoldingView(
        Long stockId,
        String stockCode,
        String stockName,
        long quantity,
        long reservedQuantity,
        long sellableQuantity,
        BigDecimal averageBuyPrice,
        Instant updatedAt) {}
