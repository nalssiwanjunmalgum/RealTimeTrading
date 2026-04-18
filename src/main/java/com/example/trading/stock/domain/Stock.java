package com.example.trading.stock.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class Stock {

    private final Long id;
    private final String stockCode;
    private final String stockName;
    private BigDecimal lastTradedPrice;
    private TradingStatus tradingStatus;
    private Instant updatedAt;

    public Stock(
            Long id,
            String stockCode,
            String stockName,
            BigDecimal lastTradedPrice,
            TradingStatus tradingStatus,
            Instant updatedAt) {
        this.id = id;
        this.stockCode = requireText(stockCode, "stockCode");
        this.stockName = requireText(stockName, "stockName");
        this.lastTradedPrice = requireNonNegative(lastTradedPrice, "lastTradedPrice");
        this.tradingStatus = Objects.requireNonNull(tradingStatus, "tradingStatus");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public void updateLastTradedPrice(BigDecimal price, Instant changedAt) {
        lastTradedPrice = requireNonNegative(price, "price");
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void changeTradingStatus(TradingStatus status, Instant changedAt) {
        tradingStatus = Objects.requireNonNull(status, "status");
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    private static String requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        BigDecimal checked = Objects.requireNonNull(value, fieldName);
        if (checked.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException(fieldName + " must not be negative");
        }
        return checked;
    }

    public Long id() {
        return id;
    }

    public String stockCode() {
        return stockCode;
    }

    public String stockName() {
        return stockName;
    }

    public BigDecimal lastTradedPrice() {
        return lastTradedPrice;
    }

    public TradingStatus tradingStatus() {
        return tradingStatus;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
