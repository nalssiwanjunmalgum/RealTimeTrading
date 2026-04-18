package com.example.trading.portfolio.domain;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class PortfolioStock {

    private final Long id;
    private final Long portfolioId;
    private final Long stockId;
    private long quantity;
    private long reservedQuantity;
    private BigDecimal averageBuyPrice;
    private Instant updatedAt;

    public PortfolioStock(
            Long id,
            Long portfolioId,
            Long stockId,
            long quantity,
            long reservedQuantity,
            BigDecimal averageBuyPrice,
            Instant updatedAt) {
        this.id = id;
        this.portfolioId = requirePositive(portfolioId, "portfolioId");
        this.stockId = requirePositive(stockId, "stockId");
        if (quantity < 0) {
            throw new IllegalArgumentException("quantity must not be negative");
        }
        if (reservedQuantity < 0) {
            throw new IllegalArgumentException("reservedQuantity must not be negative");
        }
        if (reservedQuantity > quantity) {
            throw new DomainRuleViolationException("reserved quantity must not exceed quantity");
        }
        this.quantity = quantity;
        this.reservedQuantity = reservedQuantity;
        this.averageBuyPrice = requireNonNegative(averageBuyPrice, "averageBuyPrice");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public void reserve(long quantityToReserve, Instant changedAt) {
        requirePositiveQuantity(quantityToReserve, "quantityToReserve");
        if (sellableQuantity() < quantityToReserve) {
            throw new DomainRuleViolationException("sellable quantity is insufficient");
        }
        reservedQuantity += quantityToReserve;
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void releaseReserved(long quantityToRelease, Instant changedAt) {
        requirePositiveQuantity(quantityToRelease, "quantityToRelease");
        if (reservedQuantity < quantityToRelease) {
            throw new DomainRuleViolationException("reserved quantity is insufficient");
        }
        reservedQuantity -= quantityToRelease;
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void settleSell(long soldQuantity, Instant changedAt) {
        requirePositiveQuantity(soldQuantity, "soldQuantity");
        if (reservedQuantity < soldQuantity) {
            throw new DomainRuleViolationException("reserved quantity is insufficient");
        }
        reservedQuantity -= soldQuantity;
        quantity -= soldQuantity;
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void applyBuy(long boughtQuantity, BigDecimal tradePrice, Instant changedAt) {
        requirePositiveQuantity(boughtQuantity, "boughtQuantity");
        BigDecimal price = requireNonNegative(tradePrice, "tradePrice");
        BigDecimal currentCost = averageBuyPrice.multiply(BigDecimal.valueOf(quantity));
        BigDecimal addedCost = price.multiply(BigDecimal.valueOf(boughtQuantity));
        long newQuantity = quantity + boughtQuantity;
        averageBuyPrice = currentCost.add(addedCost).divide(BigDecimal.valueOf(newQuantity), 4, java.math.RoundingMode.HALF_UP);
        quantity = newQuantity;
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public long sellableQuantity() {
        return quantity - reservedQuantity;
    }

    private static Long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }

    private static void requirePositiveQuantity(long value, String fieldName) {
        if (value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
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

    public Long portfolioId() {
        return portfolioId;
    }

    public Long stockId() {
        return stockId;
    }

    public long quantity() {
        return quantity;
    }

    public long reservedQuantity() {
        return reservedQuantity;
    }

    public BigDecimal averageBuyPrice() {
        return averageBuyPrice;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
