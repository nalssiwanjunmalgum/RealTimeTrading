package com.example.trading.portfolio.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import com.example.trading.common.domain.DomainRuleViolationException;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "portfolios")
public class PortfolioJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, unique = true)
    private Long userId;

    @Column(name = "available_cash", nullable = false, precision = 19, scale = 4)
    private BigDecimal availableCash;

    @Column(name = "reserved_cash", nullable = false, precision = 19, scale = 4)
    private BigDecimal reservedCash;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PortfolioJpaEntity() {}

    public PortfolioJpaEntity(
            Long userId, BigDecimal availableCash, BigDecimal reservedCash, Instant createdAt, Instant updatedAt) {
        this.userId = userId;
        this.availableCash = availableCash;
        this.reservedCash = reservedCash;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public BigDecimal getAvailableCash() {
        return availableCash;
    }

    public BigDecimal getReservedCash() {
        return reservedCash;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void reserveCash(BigDecimal amount, Instant changedAt) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (availableCash.compareTo(amount) < 0) {
            throw new DomainRuleViolationException("available cash is insufficient");
        }
        availableCash = availableCash.subtract(amount);
        reservedCash = reservedCash.add(amount);
        updatedAt = changedAt;
    }

    public void releaseReservedCash(BigDecimal amount, Instant changedAt) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (reservedCash.compareTo(amount) < 0) {
            throw new DomainRuleViolationException("reserved cash is insufficient");
        }
        reservedCash = reservedCash.subtract(amount);
        availableCash = availableCash.add(amount);
        updatedAt = changedAt;
    }

    public void settleBuy(BigDecimal reservedAmountUsed, BigDecimal unusedReservation, Instant changedAt) {
        if (reservedAmountUsed.compareTo(BigDecimal.ZERO) < 0 || unusedReservation.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("settlement amounts must not be negative");
        }
        BigDecimal totalRelease = reservedAmountUsed.add(unusedReservation);
        if (reservedCash.compareTo(totalRelease) < 0) {
            throw new DomainRuleViolationException("reserved cash is insufficient");
        }
        reservedCash = reservedCash.subtract(totalRelease);
        availableCash = availableCash.add(unusedReservation);
        updatedAt = changedAt;
    }

    public void creditCash(BigDecimal amount, Instant changedAt) {
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        availableCash = availableCash.add(amount);
        updatedAt = changedAt;
    }
}
