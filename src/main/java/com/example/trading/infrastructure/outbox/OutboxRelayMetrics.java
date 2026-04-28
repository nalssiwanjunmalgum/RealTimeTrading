package com.example.trading.infrastructure.outbox;

import java.util.concurrent.TimeUnit;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class OutboxRelayMetrics {

    public static final String METRIC_RELAY_CYCLES = "trading.outbox.relay.cycles";
    public static final String METRIC_RELAY_CANDIDATES = "trading.outbox.relay.candidates.total";
    public static final String METRIC_RELAY_CYCLE_DURATION = "trading.outbox.relay.cycle.duration";
    public static final String METRIC_PUBLISH_DISPATCH = "trading.outbox.publish.dispatch";
    public static final String METRIC_PUBLISH_DISPATCH_DURATION = "trading.outbox.publish.dispatch.duration";
    public static final String METRIC_STATUS_TRANSITIONS = "trading.outbox.status.transitions";

    private final MeterRegistry meterRegistry;

    public OutboxRelayMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void recordRelayCycle(int candidateCount, long durationNanos, boolean failed) {
        String result = failed ? "error" : "success";
        meterRegistry.counter(METRIC_RELAY_CYCLES, "result", result).increment();
        meterRegistry.counter(METRIC_RELAY_CANDIDATES, "result", result).increment(candidateCount);
        meterRegistry.timer(METRIC_RELAY_CYCLE_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordPublishDispatch(String result, long durationNanos) {
        meterRegistry.counter(METRIC_PUBLISH_DISPATCH, "result", result).increment();
        meterRegistry.timer(METRIC_PUBLISH_DISPATCH_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordStatusTransition(String status) {
        meterRegistry.counter(METRIC_STATUS_TRANSITIONS, "status", status).increment();
    }
}
