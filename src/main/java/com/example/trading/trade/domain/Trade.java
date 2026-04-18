package com.example.trading.trade.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class Trade {

    private final Long id;
    private final Long buyOrderId;
    private final Long sellOrderId;
    private final Long stockId;
    private final BigDecimal tradePrice;
    private final long tradeQuantity;
    private final Instant executedAt;

    public Trade(
            Long id,
            Long buyOrderId,
            Long sellOrderId,
            Long stockId,
            BigDecimal tradePrice,
            long tradeQuantity,
            Instant executedAt) {
        this.id = id;
        this.buyOrderId = requirePositive(buyOrderId, "buyOrderId");
        this.sellOrderId = requirePositive(sellOrderId, "sellOrderId");
        this.stockId = requirePositive(stockId, "stockId");
        this.tradePrice = requirePositive(tradePrice, "tradePrice");
        if (tradeQuantity <= 0) {
            throw new IllegalArgumentException("tradeQuantity must be positive");
        }
        this.tradeQuantity = tradeQuantity;
        this.executedAt = Objects.requireNonNull(executedAt, "executedAt");
    }

    private static Long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }

    private static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        BigDecimal checked = Objects.requireNonNull(value, fieldName);
        if (checked.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return checked;
    }

    public Long id() {
        return id;
    }

    public Long buyOrderId() {
        return buyOrderId;
    }

    public Long sellOrderId() {
        return sellOrderId;
    }

    public Long stockId() {
        return stockId;
    }

    public BigDecimal tradePrice() {
        return tradePrice;
    }

    public long tradeQuantity() {
        return tradeQuantity;
    }

    public Instant executedAt() {
        return executedAt;
    }
}
