package com.example.trading.infrastructure.outbox;

import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.example.trading.matching.application.MatchingService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(prefix = "trading.outbox", name = "transport", havingValue = "in_memory", matchIfMissing = true)
@ConditionalOnServiceRole({"all", "matching"})
public class InMemoryOrderCreatedEventDispatcher implements OrderCreatedEventDispatcher {

    private final MatchingService matchingService;

    public InMemoryOrderCreatedEventDispatcher(MatchingService matchingService) {
        this.matchingService = matchingService;
    }

    @Override
    public void dispatch(Long outboxEventId, Long orderId, Long stockId) {
        matchingService.matchByOrderId(orderId);
    }
}
