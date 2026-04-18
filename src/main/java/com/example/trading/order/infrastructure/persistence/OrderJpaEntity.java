package com.example.trading.order.infrastructure.persistence;

import com.example.trading.common.domain.DomainRuleViolationException;
import com.example.trading.order.domain.OrderSide;
import com.example.trading.order.domain.OrderStatus;
import com.example.trading.order.domain.OrderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "orders")
public class OrderJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "portfolio_id", nullable = false)
    private Long portfolioId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private OrderSide side;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", nullable = false, length = 10)
    private OrderType orderType;

    @Column(name = "limit_price", precision = 19, scale = 4)
    private BigDecimal limitPrice;

    @Column(name = "reservation_price", precision = 19, scale = 4)
    private BigDecimal reservationPrice;

    @Column(nullable = false)
    private long quantity;

    @Column(name = "filled_quantity", nullable = false)
    private long filledQuantity;

    @Column(name = "remaining_quantity", nullable = false)
    private long remainingQuantity;

    @Column(name = "avg_filled_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal avgFilledPrice;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    protected OrderJpaEntity() {}

    public OrderJpaEntity(
            Long userId,
            Long portfolioId,
            Long stockId,
            OrderSide side,
            OrderType orderType,
            BigDecimal limitPrice,
            BigDecimal reservationPrice,
            long quantity,
            long filledQuantity,
            long remainingQuantity,
            BigDecimal avgFilledPrice,
            OrderStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant cancelledAt) {
        this.userId = userId;
        this.portfolioId = portfolioId;
        this.stockId = stockId;
        this.side = side;
        this.orderType = orderType;
        this.limitPrice = limitPrice;
        this.reservationPrice = reservationPrice;
        this.quantity = quantity;
        this.filledQuantity = filledQuantity;
        this.remainingQuantity = remainingQuantity;
        this.avgFilledPrice = avgFilledPrice;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.cancelledAt = cancelledAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getPortfolioId() {
        return portfolioId;
    }

    public Long getStockId() {
        return stockId;
    }

    public OrderSide getSide() {
        return side;
    }

    public OrderType getOrderType() {
        return orderType;
    }

    public BigDecimal getLimitPrice() {
        return limitPrice;
    }

    public BigDecimal getReservationPrice() {
        return reservationPrice;
    }

    public long getQuantity() {
        return quantity;
    }

    public long getFilledQuantity() {
        return filledQuantity;
    }

    public long getRemainingQuantity() {
        return remainingQuantity;
    }

    public BigDecimal getAvgFilledPrice() {
        return avgFilledPrice;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public void cancel(Instant changedAt) {
        if (status != OrderStatus.OPEN && status != OrderStatus.PARTIALLY_FILLED) {
            throw new DomainRuleViolationException("only open or partially filled orders can be cancelled");
        }
        status = OrderStatus.CANCELLED;
        cancelledAt = changedAt;
        updatedAt = changedAt;
    }

    public void fill(long executionQuantity, BigDecimal executionPrice, Instant changedAt) {
        if (status == OrderStatus.FILLED || status == OrderStatus.CANCELLED) {
            throw new DomainRuleViolationException("order cannot be filled from " + status);
        }
        if (executionQuantity <= 0) {
            throw new IllegalArgumentException("executionQuantity must be positive");
        }
        if (executionQuantity > remainingQuantity) {
            throw new DomainRuleViolationException("execution quantity exceeds remaining quantity");
        }
        if (executionPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("executionPrice must be positive");
        }

        BigDecimal previousNotional = avgFilledPrice.multiply(BigDecimal.valueOf(filledQuantity));
        BigDecimal executionNotional = executionPrice.multiply(BigDecimal.valueOf(executionQuantity));
        filledQuantity += executionQuantity;
        remainingQuantity -= executionQuantity;
        avgFilledPrice = previousNotional
                .add(executionNotional)
                .divide(BigDecimal.valueOf(filledQuantity), 4, RoundingMode.HALF_UP);
        status = remainingQuantity == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
        updatedAt = changedAt;
    }
}
