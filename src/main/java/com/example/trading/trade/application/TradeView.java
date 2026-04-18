package com.example.trading.trade.application;

import java.math.BigDecimal;
import java.time.Instant;

public record TradeView(
        Long id, Long buyOrderId, Long sellOrderId, Long stockId, BigDecimal tradePrice, long tradeQuantity, Instant executedAt) {}
