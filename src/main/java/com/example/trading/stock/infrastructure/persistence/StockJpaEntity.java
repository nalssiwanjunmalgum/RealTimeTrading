package com.example.trading.stock.infrastructure.persistence;

import com.example.trading.stock.domain.TradingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "stocks")
public class StockJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stock_code", nullable = false, unique = true, length = 20)
    private String stockCode;

    @Column(name = "stock_name", nullable = false, length = 100)
    private String stockName;

    @Column(name = "last_traded_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal lastTradedPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "trading_status", nullable = false, length = 20)
    private TradingStatus tradingStatus;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StockJpaEntity() {}

    public StockJpaEntity(
            String stockCode,
            String stockName,
            BigDecimal lastTradedPrice,
            TradingStatus tradingStatus,
            Instant updatedAt) {
        this.stockCode = stockCode;
        this.stockName = stockName;
        this.lastTradedPrice = lastTradedPrice;
        this.tradingStatus = tradingStatus;
        this.updatedAt = updatedAt;
    }

    public Long getId() {
        return id;
    }

    public String getStockCode() {
        return stockCode;
    }

    public String getStockName() {
        return stockName;
    }

    public BigDecimal getLastTradedPrice() {
        return lastTradedPrice;
    }

    public TradingStatus getTradingStatus() {
        return tradingStatus;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void updateLastTradedPrice(BigDecimal lastTradedPrice, Instant changedAt) {
        if (lastTradedPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("lastTradedPrice must be positive");
        }
        this.lastTradedPrice = lastTradedPrice;
        this.updatedAt = changedAt;
    }
}
