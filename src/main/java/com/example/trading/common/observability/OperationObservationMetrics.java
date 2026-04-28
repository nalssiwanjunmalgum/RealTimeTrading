package com.example.trading.common.observability;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class OperationObservationMetrics {

    public static final String METRIC_FAILURE_REASON_TAG = "reason";
    public static final String METRIC_COMPONENT_TAG = "component";
    public static final String METRIC_RESULT_TAG = "result";

    private final MeterRegistry meterRegistry;
    private final ConcurrencyConflictClassifier concurrencyConflictClassifier;

    public OperationObservationMetrics(
            MeterRegistry meterRegistry, ConcurrencyConflictClassifier concurrencyConflictClassifier) {
        this.meterRegistry = meterRegistry;
        this.concurrencyConflictClassifier = concurrencyConflictClassifier;
    }

    public void recordDuration(String metric, String component, String result, long durationNanos) {
        meterRegistry.timer(metric, METRIC_COMPONENT_TAG, component, METRIC_RESULT_TAG, result)
                .record(durationNanos, TimeUnit.NANOSECONDS);
    }

    public void incrementFailure(String metric, String component, Throwable throwable) {
        meterRegistry.counter(metric, METRIC_COMPONENT_TAG, component, METRIC_FAILURE_REASON_TAG, classify(throwable))
                .increment();
    }

    private String classify(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof org.springframework.dao.PessimisticLockingFailureException conflict) {
                return concurrencyConflictClassifier.classify(conflict);
            }
            current = current.getCause();
        }
        return throwable.getClass().getSimpleName().toLowerCase(Locale.ROOT);
    }
}
