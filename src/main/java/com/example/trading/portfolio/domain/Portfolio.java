package com.example.trading.portfolio.domain;

import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

public final class Portfolio {

    private final Long id;
    private final Long userId;
    private BigDecimal availableCash;
    private BigDecimal reservedCash;
    private final Instant createdAt;
    private Instant updatedAt;

    public Portfolio(
            Long id,
            Long userId,
            BigDecimal availableCash,
            BigDecimal reservedCash,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.userId = requirePositive(userId, "userId");
        this.availableCash = requireNonNegative(availableCash, "availableCash");
        this.reservedCash = requireNonNegative(reservedCash, "reservedCash");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public void reserveCash(BigDecimal amount, Instant changedAt) {
        BigDecimal positiveAmount = requirePositive(amount, "amount");
        if (availableCash.compareTo(positiveAmount) < 0) {
            throw new DomainRuleViolationException("available cash is insufficient");
        }
        availableCash = availableCash.subtract(positiveAmount);
        reservedCash = reservedCash.add(positiveAmount);
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void releaseReservedCash(BigDecimal amount, Instant changedAt) {
        BigDecimal positiveAmount = requirePositive(amount, "amount");
        if (reservedCash.compareTo(positiveAmount) < 0) {
            throw new DomainRuleViolationException("reserved cash is insufficient");
        }
        reservedCash = reservedCash.subtract(positiveAmount);
        availableCash = availableCash.add(positiveAmount);
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void settleBuy(BigDecimal reservedAmountUsed, BigDecimal unusedReservation, Instant changedAt) {
        BigDecimal used = requirePositiveOrZero(reservedAmountUsed, "reservedAmountUsed");
        BigDecimal unused = requirePositiveOrZero(unusedReservation, "unusedReservation");
        BigDecimal totalRelease = used.add(unused);
        if (reservedCash.compareTo(totalRelease) < 0) {
            throw new DomainRuleViolationException("reserved cash is insufficient");
        }
        reservedCash = reservedCash.subtract(totalRelease);
        availableCash = availableCash.add(unused);
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    public void creditCash(BigDecimal amount, Instant changedAt) {
        availableCash = availableCash.add(requirePositive(amount, "amount"));
        updatedAt = Objects.requireNonNull(changedAt, "changedAt");
    }

    private static Long requirePositive(Long value, String fieldName) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return value;
    }

    private static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        BigDecimal checked = requirePositiveOrZero(value, fieldName);
        if (checked.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(fieldName + " must be positive");
        }
        return checked;
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String fieldName) {
        BigDecimal checked = requirePositiveOrZero(value, fieldName);
        return checked;
    }

    private static BigDecimal requirePositiveOrZero(BigDecimal value, String fieldName) {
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

    public BigDecimal availableCash() {
        return availableCash;
    }

    public BigDecimal reservedCash() {
        return reservedCash;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
