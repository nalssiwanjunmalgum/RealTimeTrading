package com.example.trading.common.observability;

import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class ConcurrencyConflictMetrics {

    /*
     * lock timeout, deadlock, lock acquisition failure를 같은 meter name 아래에서 집계한다.
     * component와 reason tag를 같이 붙여야 "어느 use case에서 어떤 충돌이 늘었는지" 분리해서 볼 수 있다.
     */
    public static final String METRIC_NAME = "trading.concurrency.conflicts";

    private final MeterRegistry meterRegistry;

    public ConcurrencyConflictMetrics(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    public void increment(String component, String reason) {
        // Counter는 누적 지표다. 예외는 그대로 상위로 던지고, 이 메서드는 관측값만 남긴다.
        meterRegistry.counter(METRIC_NAME, "component", component, "reason", reason).increment();
    }
}
