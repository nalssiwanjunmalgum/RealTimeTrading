package com.example.trading.common.observability;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class OperationObservationAspect {

    private final OperationObservationMetrics metrics;

    public OperationObservationAspect(OperationObservationMetrics metrics) {
        this.metrics = metrics;
    }

    @Around("@annotation(com.example.trading.common.observability.MeasuredOperation) || "
            + "@annotation(com.example.trading.common.observability.CountedFailure)")
    public Object observe(ProceedingJoinPoint joinPoint) throws Throwable {
        Method method = targetMethod(joinPoint);
        MeasuredOperation measuredOperation = AnnotatedElementUtils.findMergedAnnotation(method, MeasuredOperation.class);
        CountedFailure countedFailure = AnnotatedElementUtils.findMergedAnnotation(method, CountedFailure.class);

        long startedAt = System.nanoTime();
        try {
            Object result = joinPoint.proceed();
            if (measuredOperation != null) {
                metrics.recordDuration(measuredOperation.metric(), measuredOperation.component(), "success", System.nanoTime() - startedAt);
            }
            return result;
        } catch (Throwable throwable) {
            if (measuredOperation != null) {
                metrics.recordDuration(measuredOperation.metric(), measuredOperation.component(), "error", System.nanoTime() - startedAt);
            }
            if (countedFailure != null) {
                metrics.incrementFailure(countedFailure.metric(), countedFailure.component(), throwable);
            }
            throw throwable;
        }
    }

    private static Method targetMethod(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        return AopUtils.getMostSpecificMethod(signature.getMethod(), joinPoint.getTarget().getClass());
    }
}
