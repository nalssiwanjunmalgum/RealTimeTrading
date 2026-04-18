package com.example.trading.trade.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "trades")
public class TradeJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "buy_order_id", nullable = false)
    private Long buyOrderId;

    @Column(name = "sell_order_id", nullable = false)
    private Long sellOrderId;

    @Column(name = "stock_id", nullable = false)
    private Long stockId;

    @Column(name = "trade_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal tradePrice;

    @Column(name = "trade_quantity", nullable = false)
    private long tradeQuantity;

    @Column(name = "executed_at", nullable = false)
    private Instant executedAt;

    protected TradeJpaEntity() {}

    public TradeJpaEntity(
            Long buyOrderId, Long sellOrderId, Long stockId, BigDecimal tradePrice, long tradeQuantity, Instant executedAt) {
        this.buyOrderId = buyOrderId;
        this.sellOrderId = sellOrderId;
        this.stockId = stockId;
        this.tradePrice = tradePrice;
        this.tradeQuantity = tradeQuantity;
        this.executedAt = executedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getBuyOrderId() {
        return buyOrderId;
    }

    public Long getSellOrderId() {
        return sellOrderId;
    }

    public Long getStockId() {
        return stockId;
    }

    public BigDecimal getTradePrice() {
        return tradePrice;
    }

    public long getTradeQuantity() {
        return tradeQuantity;
    }

    public Instant getExecutedAt() {
        return executedAt;
    }
}
