package com.example.trading.realtime.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class WebSocketRealtimeUpdatePublisherTest {

    private final SimpMessagingTemplate messagingTemplate = mock(SimpMessagingTemplate.class);
    private final WebSocketRealtimeUpdatePublisher publisher = new WebSocketRealtimeUpdatePublisher(messagingTemplate);

    @Test
    void publishPortfolioSendsUserQueueMessage() {
        RealtimePortfolioUpdate update = RealtimePortfolioUpdate.updated(1L, Instant.parse("2026-01-01T00:00:00Z"));

        publisher.publishPortfolio(1L, update);

        verify(messagingTemplate).convertAndSendToUser("1", "/queue/portfolio", update);
    }

    @Test
    void publishQuoteAndTradeSendStockTopicMessages() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        RealtimeQuoteUpdate quote = RealtimeQuoteUpdate.updated(10L, new BigDecimal("100.0000"), now);
        RealtimeTradeUpdate trade = RealtimeTradeUpdate.created(1L, 2L, 3L, 10L, new BigDecimal("100.0000"), 5, now);

        publisher.publishQuote(quote);
        publisher.publishTrade(trade);

        verify(messagingTemplate).convertAndSend("/topic/stocks/10/quotes", quote);
        verify(messagingTemplate).convertAndSend("/topic/stocks/10/trades", trade);
    }
}
