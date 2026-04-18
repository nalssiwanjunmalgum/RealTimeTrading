package com.example.trading.order.domain;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

public final class Order {

    private final Long id;
    private final Long userId;
    private final Long portfolioId;
    private final Long stockId;
    private final OrderSide side;
    private final OrderType orderType;
    private final BigDecimal limitPrice;
    private final long quantity;
    private long filledQuantity;
    private BigDecimal avgFilledPrice;
    private OrderStatus status;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant cancelledAt;

    public Order(
            Long id,
            Long userId,
            Long portfolioId,
            Long stockId,
            OrderSide side,
            OrderType orderType,
            BigDecimal limitPrice,
            long quantity,
            long filledQuantity,
            BigDecimal avgFilledPrice,
            OrderStatus status,
            Instant createdAt,
            Instant updatedAt,
            Instant cancelledAt) {
        this.id = id;
        this.userId = requirePositive(userId, "userId");
        this.portfolioId = requirePositive(portfolioId, "portfolioId");
        this.stockId = requirePositive(stockId, "stockId");
        this.side = Objects.requireNonNull(side, "side");
        this.orderType = Objects.requireNonNull(orderType, "orderType");
        this.limitPrice = validateLimitPrice(orderType, limitPrice);
        this.quantity = requirePositiveQuantity(quantity, "quantity");
        if (filledQuantity < 0 || filledQuantity > quantity) {
            throw new IllegalArgumentException("filledQuantity must be between zero and quantity");
        }
        this.filledQuantity = filledQuantity;
        this.avgFilledPrice = requireNonNegative(avgFilledPrice, "avgFilledPrice");
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.cancelledAt = cancelledAt;
        validateStatus(status, filledQuantity, quantity, cancelledAt);
    }

    public void fill(long executionQuantity, BigDecimal executionPrice, Instant changedAt) {
        requireTransitionTarget(OrderStatus.PARTIALLY_FILLED);
        long positiveExecutionQuantity = requirePositiveQuantity(executionQuantity, "executionQuantity");
        if (positiveExecutionQuantity > remainingQuantity()) {
            throw new DomainRuleViolationException("execution quantity exceeds remaining quantity");
        }
        BigDecimal price = requirePositive(executionPrice, "executionPrice");
        BigDecimal previousNotional = avgFilledPrice.multiply(BigDecimal.valueOf(filledQuantity));
        BigDecimal executionNotional = price.multiply(BigDecimal.valueOf(positiveExecutionQuantity));
        long newFilledQuantity = filledQuantity + positiveExecutionQuantity;
        avgFilledPrice = previousNotional
                .add(executionNotional)
                .divide(BigDecimal.valueOf(newFilledQuantity), 4, RoundingMode.HALF_UP);
        filledQuantity = newFilledQuantity;
        status = filledQuantity == quantity ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void cancel(Instant changedAt) {
        requireTransitionTarget(OrderStatus.CANCELLED);
        if (status != OrderStatus.OPEN && status != OrderStatus.PARTIALLY_FILLED) {
            throw new DomainRuleViolationException("only open or partially filled orders can be cancelled");
        }
        status = OrderStatus.CANCELLED;
        cancelledAt = Objects.requireNonNull(changedAt, "changedAt");
        updatedAt = changedAt;
    }

    public long remainingQuantity() {
        return quantity - filledQuantity;
    }

    private void requireTransitionTarget(OrderStatus target) {
        if (status == OrderStatus.FILLED || status == OrderStatus.CANCELLED) {
            throw new DomainRuleViolationException("order cannot transition from " + status + " to " + target);
        }
    }

    private static BigDecimal validateLimitPrice(OrderType orderType, BigDecimal limitPrice) {
        if (orderType == OrderType.LIMIT) {
            return requirePositive(limitPrice, "limitPrice");
        }
        if (limitPrice != null) {
            throw new IllegalArgumentException("market order limitPrice must be null");
        }
        return null;
    }

    private static void validateStatus(OrderStatus status, long filledQuantity, long quantity, Instant cancelledAt) {
        if (status == OrderStatus.OPEN && filledQuantity != 0) {
            throw new IllegalArgumentException("open order cannot have filled quantity");
        }
        if (status == OrderStatus.PARTIALLY_FILLED && (filledQuantity <= 0 || filledQuantity >= quantity)) {
            throw new IllegalArgumentException("partial fill status requires partial filled quantity");
        }
        if (status == OrderStatus.FILLED && filledQuantity != quantity) {
            throw new IllegalArgumentException("filled status requires full filled quantity");
        }
        if (status == OrderStatus.CANCELLED && cancelledAt == null) {
            throw new IllegalArgumentException("cancelled order requires cancelledAt");
        }
    }

    private static Long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }

    private static long requirePositiveQuantity(long value, String fieldName) {
        if (value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }

    private static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        BigDecimal checked = requireNonNegative(value, fieldName);
        if (checked.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return checked;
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

    public Long userId() {
        return userId;
    }

    public Long portfolioId() {
        return portfolioId;
    }

    public Long stockId() {
        return stockId;
    }

    public OrderSide side() {
        return side;
    }

    public OrderType orderType() {
        return orderType;
    }

    public BigDecimal limitPrice() {
        return limitPrice;
    }

    public long quantity() {
        return quantity;
    }

    public long filledQuantity() {
        return filledQuantity;
    }

    public BigDecimal avgFilledPrice() {
        return avgFilledPrice;
    }

    public OrderStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant cancelledAt() {
        return cancelledAt;
    }
}
