package com.example.trading.realtime.application;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

@Component
public class WebSocketRealtimeUpdatePublisher implements RealtimeUpdatePublisher {

    private final SimpMessagingTemplate messagingTemplate;

    public WebSocketRealtimeUpdatePublisher(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    @Override
    public void publishOrder(Long userId, RealtimeOrderUpdate update) {
        messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/orders", update);
    }

    @Override
    public void publishPortfolio(Long userId, RealtimePortfolioUpdate update) {
        messagingTemplate.convertAndSendToUser(userId.toString(), "/queue/portfolio", update);
    }

    @Override
    public void publishQuote(RealtimeQuoteUpdate update) {
        messagingTemplate.convertAndSend("/topic/stocks/" + update.stockId() + "/quotes", update);
    }

    @Override
    public void publishTrade(RealtimeTradeUpdate update) {
        messagingTemplate.convertAndSend("/topic/stocks/" + update.stockId() + "/trades", update);
    }
}
