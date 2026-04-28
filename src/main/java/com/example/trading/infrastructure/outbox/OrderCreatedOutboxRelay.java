package com.example.trading.infrastructure.outbox;

import com.example.trading.common.runtime.ConditionalOnServiceRole;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaEntity;
import com.example.trading.infrastructure.outbox.persistence.OutboxEventJpaRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnServiceRole({"all", "order"})
public class OrderCreatedOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OrderCreatedOutboxRelay.class);

    private final OutboxEventJpaRepository outboxEvents;
    private final OrderCreatedEventProcessor processor;
    private final OutboxRelayMetrics relayMetrics;
    private final Clock clock;

    public OrderCreatedOutboxRelay(
            OutboxEventJpaRepository outboxEvents,
            OrderCreatedEventProcessor processor,
            OutboxRelayMetrics relayMetrics,
            Clock clock) {
        this.outboxEvents = outboxEvents;
        this.processor = processor;
        this.relayMetrics = relayMetrics;
        this.clock = clock;
    }

    @Scheduled(
            initialDelayString = "${trading.outbox.relay-initial-delay-ms:200}",
            fixedDelayString = "${trading.outbox.relay-fixed-delay-ms:200}")
    public void relayPendingEvents() {
        long startedAtNs = System.nanoTime();
        int candidateCount = 0;
        boolean failed = false;
        try {
            List<OutboxEventJpaEntity> relayCandidates = outboxEvents.findRelayCandidates(
                    Instant.now(clock), PageRequest.of(0, 50));
            candidateCount = relayCandidates.size();
            for (OutboxEventJpaEntity event : relayCandidates) {
                processor.process(event.getId());
            }
        } catch (RuntimeException exception) {
            failed = true;
            log.warn("outbox relay skipped due to transient error: {}", exception.getClass().getSimpleName());
        } finally {
            relayMetrics.recordRelayCycle(candidateCount, System.nanoTime() - startedAtNs, failed);
        }
    }
}
