package com.example.trading.common.observability;

import java.util.concurrent.TimeUnit;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class ConsumeMatchingMetrics {

    public static final String METRIC_CONSUME_LISTENER_TOTAL = "trading.consume.listener.total";
    public static final String METRIC_CONSUME_LISTENER_DURATION = "trading.consume.listener.duration";
    public static final String METRIC_CONSUME_DESERIALIZE_DURATION = "trading.consume.deserialize.duration";
    public static final String METRIC_CONSUME_ACK_DURATION = "trading.consume.ack.duration";
    public static final String METRIC_CONSUME_TX_DURATION = "trading.consume.tx.duration";
    public static final String METRIC_CONSUME_DEDUPE_INSERT_DURATION = "trading.consume.dedupe.insert.duration";
    public static final String METRIC_CONSUME_DEDUPE_DUPLICATES = "trading.consume.dedupe.duplicates";
    public static final String METRIC_CONSUME_MATCHING_CALL_DURATION = "trading.consume.matching.call.duration";
    public static final String METRIC_MATCHING_TOTAL_DURATION = "trading.matching.total.duration";
    public static final String METRIC_MATCHING_CANDIDATE_QUERY_DURATION = "trading.matching.candidate.query.duration";
    public static final String METRIC_MATCHING_LOCK_PAIR_DURATION = "trading.matching.lock.pair.duration";
    public static final String METRIC_MATCHING_SETTLE_DURATION = "trading.matching.settle.duration";
    public static final String METRIC_MATCHING_TRADES = "trading.matching.trades";

    private final MeterRegistry meterRegistry;

    public ConsumeMatchingMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void recordConsumeListenerTotal(String result, long durationNanos) {
        meterRegistry.counter(METRIC_CONSUME_LISTENER_TOTAL, "result", result).increment();
        meterRegistry.timer(METRIC_CONSUME_LISTENER_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordConsumeDeserializeDuration(long durationNanos) {
        meterRegistry.timer(METRIC_CONSUME_DESERIALIZE_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordConsumeAckDuration(long durationNanos) {
        meterRegistry.timer(METRIC_CONSUME_ACK_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordConsumeTxDuration(String result, long durationNanos) {
        meterRegistry.timer(METRIC_CONSUME_TX_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordConsumeDedupeInsertDuration(long durationNanos) {
        meterRegistry.timer(METRIC_CONSUME_DEDUPE_INSERT_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void incrementConsumeDedupeDuplicate() {
        meterRegistry.counter(METRIC_CONSUME_DEDUPE_DUPLICATES).increment();
    }

    public void recordConsumeMatchingCallDuration(String result, long durationNanos) {
        meterRegistry.timer(METRIC_CONSUME_MATCHING_CALL_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordMatchingTotalDuration(String result, long durationNanos) {
        meterRegistry.timer(METRIC_MATCHING_TOTAL_DURATION, "result", result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordMatchingCandidateQueryDuration(long durationNanos) {
        meterRegistry.timer(METRIC_MATCHING_CANDIDATE_QUERY_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordMatchingLockPairDuration(long durationNanos) {
        meterRegistry.timer(METRIC_MATCHING_LOCK_PAIR_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void recordMatchingSettleDuration(long durationNanos) {
        meterRegistry.timer(METRIC_MATCHING_SETTLE_DURATION)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void incrementMatchingTrades(long tradeCount) {
        if (tradeCount > 0) {
            meterRegistry.counter(METRIC_MATCHING_TRADES).increment(tradeCount);
        }
    }
}
