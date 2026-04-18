package com.example.trading.realtime.application;

import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@Primary
public class AfterCommitRealtimeUpdatePublisher implements RealtimeUpdatePublisher {

    private final RealtimeUpdatePublisher delegate;

    public AfterCommitRealtimeUpdatePublisher(WebSocketRealtimeUpdatePublisher delegate) {
        this.delegate = delegate;
    }

    @Override
    public void publishOrder(Long userId, RealtimeOrderUpdate update) {
        afterCommit(() -> delegate.publishOrder(userId, update));
    }

    @Override
    public void publishPortfolio(Long userId, RealtimePortfolioUpdate update) {
        afterCommit(() -> delegate.publishPortfolio(userId, update));
    }

    @Override
    public void publishQuote(RealtimeQuoteUpdate update) {
        afterCommit(() -> delegate.publishQuote(update));
    }

    @Override
    public void publishTrade(RealtimeTradeUpdate update) {
        afterCommit(() -> delegate.publishTrade(update));
    }

    private void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                action.run();
            }
        });
    }
}
