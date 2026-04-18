package com.example.trading.portfolio.api;

import com.example.trading.portfolio.application.PortfolioHoldingView;
import java.math.BigDecimal;
import java.time.Instant;

public record PortfolioHoldingResponse(
        Long stockId,
        String stockCode,
        String stockName,
        long quantity,
        long reservedQuantity,
        long sellableQuantity,
        BigDecimal averageBuyPrice,
        Instant updatedAt) {

    public static PortfolioHoldingResponse from(PortfolioHoldingView holding) {
        return new PortfolioHoldingResponse(
                holding.stockId(),
                holding.stockCode(),
                holding.stockName(),
                holding.quantity(),
                holding.reservedQuantity(),
                holding.sellableQuantity(),
                holding.averageBuyPrice(),
                holding.updatedAt());
    }
}
