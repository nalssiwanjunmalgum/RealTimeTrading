package com.example.trading.realtime.application;

import java.math.BigDecimal;
import java.time.Instant;

public record RealtimeQuoteUpdate(RealtimeEventType type, Long stockId, BigDecimal lastTradedPrice, Instant occurredAt) {

    public static RealtimeQuoteUpdate updated(Long stockId, BigDecimal lastTradedPrice, Instant occurredAt) {
        return new RealtimeQuoteUpdate(RealtimeEventType.QUOTE_UPDATED, stockId, lastTradedPrice, occurredAt);
    }
}
