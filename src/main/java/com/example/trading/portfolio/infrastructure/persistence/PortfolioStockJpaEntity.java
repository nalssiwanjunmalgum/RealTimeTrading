package com.example.trading.portfolio.infrastructure.persistence;

import com.example.trading.common.domain.DomainRuleViolationException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(
        name = "portfolio_stocks",
        uniqueConstraints = @UniqueConstraint(name = "uk_portfolio_stock", columnNames = {"portfolio_id", "stock_id"}))
public class PortfolioStockJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "portfolio_id", nullable = false)
    private Long portfolioId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(nullable = false)
    private long quantity;

    @Column(name = "reserved_quantity", nullable = false)
    private long reservedQuantity;

    @Column(name = "average_buy_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal averageBuyPrice;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PortfolioStockJpaEntity() {}

    public PortfolioStockJpaEntity(
            Long portfolioId,
            Long stockId,
            long quantity,
            long reservedQuantity,
            BigDecimal averageBuyPrice,
            Instant updatedAt) {
        this.portfolioId = portfolioId;
        this.stockId = stockId;
        this.quantity = quantity;
        this.reservedQuantity = reservedQuantity;
        this.averageBuyPrice = averageBuyPrice;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getPortfolioId() {
        return portfolioId;
    }

    public Long getStockId() {
        return stockId;
    }

    public long getQuantity() {
        return quantity;
    }

    public long getReservedQuantity() {
        return reservedQuantity;
    }

    public BigDecimal getAverageBuyPrice() {
        return averageBuyPrice;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getSellableQuantity() {
        return quantity - reservedQuantity;
    }

    public void reserve(long quantityToReserve, Instant changedAt) {
        if (quantityToReserve <= 0) {
            throw new IllegalArgumentException("quantityToReserve must be positive");
        }
        if (getSellableQuantity() < quantityToReserve) {
            throw new DomainRuleViolationException("sellable quantity is insufficient");
        }
        reservedQuantity += quantityToReserve;
        updatedAt = changedAt;
    }

    public void releaseReserved(long quantityToRelease, Instant changedAt) {
        if (quantityToRelease <= 0) {
            throw new IllegalArgumentException("quantityToRelease must be positive");
        }
        if (reservedQuantity < quantityToRelease) {
            throw new DomainRuleViolationException("reserved quantity is insufficient");
        }
        reservedQuantity -= quantityToRelease;
        updatedAt = changedAt;
    }

    public void settleSell(long soldQuantity, Instant changedAt) {
        if (soldQuantity <= 0) {
            throw new IllegalArgumentException("soldQuantity must be positive");
        }
        if (reservedQuantity < soldQuantity) {
            throw new DomainRuleViolationException("reserved quantity is insufficient");
        }
        reservedQuantity -= soldQuantity;
        quantity -= soldQuantity;
        updatedAt = changedAt;
    }

    public void applyBuy(long boughtQuantity, BigDecimal tradePrice, Instant changedAt) {
        if (boughtQuantity <= 0) {
            throw new IllegalArgumentException("boughtQuantity must be positive");
        }
        if (tradePrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("tradePrice must be positive");
        }
        BigDecimal currentCost = averageBuyPrice.multiply(BigDecimal.valueOf(quantity));
        BigDecimal addedCost = tradePrice.multiply(BigDecimal.valueOf(boughtQuantity));
        long newQuantity = quantity + boughtQuantity;
        averageBuyPrice = currentCost.add(addedCost).divide(BigDecimal.valueOf(newQuantity), 4, RoundingMode.HALF_UP);
        quantity = newQuantity;
        updatedAt = changedAt;
    }
}
