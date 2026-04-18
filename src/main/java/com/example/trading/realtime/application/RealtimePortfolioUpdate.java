package com.example.trading.realtime.application;

import java.time.Instant;

public record RealtimePortfolioUpdate(RealtimeEventType type, Long userId, Instant occurredAt) {

    public static RealtimePortfolioUpdate updated(Long userId, Instant occurredAt) {
        return new RealtimePortfolioUpdate(RealtimeEventType.PORTFOLIO_UPDATED, userId, occurredAt);
    }
}
