package com.example.trading.portfolio.api;

import com.example.trading.portfolio.application.PortfolioView;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PortfolioResponse(
        Long id,
        Long userId,
        BigDecimal availableCash,
        BigDecimal reservedCash,
        Instant createdAt,
        Instant updatedAt,
        List<PortfolioHoldingResponse> holdings) {

    public static PortfolioResponse from(PortfolioView portfolio) {
        return new PortfolioResponse(
                portfolio.id(),
                portfolio.userId(),
                portfolio.availableCash(),
                portfolio.reservedCash(),
                portfolio.createdAt(),
                portfolio.updatedAt(),
                portfolio.holdings().stream().map(PortfolioHoldingResponse::from).toList());
    }
}
