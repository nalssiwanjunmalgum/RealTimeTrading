package com.example.trading.realtime.application;

public interface RealtimeUpdatePublisher {

    void publishOrder(Long userId, RealtimeOrderUpdate update);

    void publishPortfolio(Long userId, RealtimePortfolioUpdate update);

    void publishQuote(RealtimeQuoteUpdate update);

    void publishTrade(RealtimeTradeUpdate update);
}
