package com.example.trading.portfolio.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record PortfolioView(
        Long id,
        Long userId,
        BigDecimal availableCash,
        BigDecimal reservedCash,
        Instant createdAt,
        Instant updatedAt,
        List<PortfolioHoldingView> holdings) {}
