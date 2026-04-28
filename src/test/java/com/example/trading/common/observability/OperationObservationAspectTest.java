package com.example.trading.common.observability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.sql.SQLException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.dao.PessimisticLockingFailureException;

class OperationObservationAspectTest {

    private SimpleMeterRegistry meterRegistry;
    private ObservedTarget target;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        ConcurrencyConflictClassifier classifier = new ConcurrencyConflictClassifier();
        OperationObservationMetrics metrics = new OperationObservationMetrics(meterRegistry, classifier);
        OperationObservationAspect aspect = new OperationObservationAspect(metrics);
        AspectJProxyFactory proxyFactory = new AspectJProxyFactory(new ObservedTarget());
        proxyFactory.addAspect(aspect);
        target = proxyFactory.getProxy();
    }

    @Test
    void recordsSuccessDuration() {
        target.succeeds();

        Timer timer = meterRegistry.find("trading.operation.duration")
                .tag("component", "aspect-test")
                .tag("result", "success")
                .timer();

        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
    }

    @Test
    void recordsErrorDurationAndFailureReason() {
        assertThatThrownBy(() -> target.failsWithDeadlock())
                .isInstanceOf(PessimisticLockingFailureException.class);

        Timer timer = meterRegistry.find("trading.operation.duration")
                .tag("component", "aspect-test")
                .tag("result", "error")
                .timer();
        Counter counter = meterRegistry.find("trading.operation.failures")
                .tag("component", "aspect-test")
                .tag("reason", "deadlock")
                .counter();

        assertThat(timer).isNotNull();
        assertThat(timer.count()).isEqualTo(1);
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0d);
    }

    static class ObservedTarget {

        @MeasuredOperation(component = "aspect-test")
        @CountedFailure(component = "aspect-test")
        void succeeds() {}

        @MeasuredOperation(component = "aspect-test")
        @CountedFailure(component = "aspect-test")
        void failsWithDeadlock() {
            throw new PessimisticLockingFailureException(
                    "deadlock",
                    new SQLException("deadlock found when trying to get lock", "40001", 1213));
        }
    }
}
