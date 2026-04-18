package com.example.trading.common.observability;

import java.lang.reflect.Method;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrencyConflictMetricsAspect {

    private final ConcurrencyConflictClassifier classifier;
    private final ConcurrencyConflictMetrics metrics;

    public ConcurrencyConflictMetricsAspect(
            ConcurrencyConflictClassifier classifier, ConcurrencyConflictMetrics metrics) {
        this.classifier = classifier;
        this.metrics = metrics;
    }

    /*
     * 기대 효과:
     * - @CountConcurrencyConflict가 붙은 application boundary에서 pessimistic lock 계열 예외가 발생하면
     *   metric만 증가시키고 예외는 그대로 다시 던진다.
     * - API 응답 정책과 metric 집계를 분리해, 클라이언트 계약은 유지하면서 운영 관측값을 얻는다.
     *
     * 현재 주의점:
     * - transaction advice가 예외를 변환하거나 감싸더라도 cause chain에 남은 pessimistic lock 예외를 찾아 집계한다.
     * - annotation이 붙은 application boundary만 proxy 대상으로 삼아, 내부 repository 예외와 component tag를 섞지 않는다.
     */
    @Around("@annotation(com.example.trading.common.observability.CountConcurrencyConflict)")
    public Object countConcurrencyConflict(ProceedingJoinPoint joinPoint) throws Throwable {
        CountConcurrencyConflict countConcurrencyConflict = annotationOnTargetMethod(joinPoint);
        try {
            return joinPoint.proceed();
        } catch (Throwable exception) {
            /*
             * effect만 남기고 control flow는 바꾸지 않는다.
             * 여기서 예외를 삼키면 transaction rollback과 GlobalExceptionHandler의 409 매핑이 깨질 수 있다.
             */
            PessimisticLockingFailureException pessimisticLockingFailureException =
                    pessimisticLockingFailureException(exception);
            if (countConcurrencyConflict != null && pessimisticLockingFailureException != null) {
                metrics.increment(
                        countConcurrencyConflict.component(), classifier.classify(pessimisticLockingFailureException));
            }
            throw exception;
        }
    }

    private static PessimisticLockingFailureException pessimisticLockingFailureException(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof PessimisticLockingFailureException pessimisticLockingFailureException) {
                return pessimisticLockingFailureException;
            }
            current = current.getCause();
        }
        return null;
    }

    private static CountConcurrencyConflict annotationOnTargetMethod(ProceedingJoinPoint joinPoint) {
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        Method method = AopUtils.getMostSpecificMethod(signature.getMethod(), joinPoint.getTarget().getClass());
        CountConcurrencyConflict annotation =
                AnnotatedElementUtils.findMergedAnnotation(method, CountConcurrencyConflict.class);
        return annotation != null
                ? annotation
                : AnnotatedElementUtils.findMergedAnnotation(signature.getMethod(), CountConcurrencyConflict.class);
    }
}
