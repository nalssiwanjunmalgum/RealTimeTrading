# AOP 관측 애노테이션 적용 템플릿

## 목적

테스트 코드에 측정 보일러플레이트를 계속 추가하지 않고,
서비스 경계 메서드에 애노테이션으로 공통 지표를 남긴다.

## 기본 패턴

```java
@MeasuredOperation(metric = "trading.<domain>.duration", component = "<component-name>")
@CountedFailure(metric = "trading.<domain>.failures", component = "<component-name>")
public void doWork(...) {
    // business logic
}
```

## 네이밍 규칙

1. metric
- duration: `trading.<flow>.<stage>.duration`
- failures: `trading.<flow>.<stage>.failures`

2. component
- 서비스 경계 단위로 고정
- 예: `order-created-consumer-service`, `matching-service`

## 적용 위치 권장

1. consume 경계
- Kafka listener 내부 비즈니스 호출 메서드
- 예: `OrderCreatedConsumerService.consume`

2. matching 경계
- 매칭 트랜잭션 진입 메서드
- 예: `MatchingService.matchByOrderId`

3. publish 경계
- outbox -> broker dispatch 메서드
- 예: `KafkaOrderCreatedEventDispatcher.dispatch`

## 주의사항

1. 기존 상세 지표와 중복 허용
- 상세 분해 지표(`consume deserialize`, `matching lock pair`)는 기존 로직 유지
- AOP 지표는 경계 단위 상위 집계용

2. 예외 흐름 보존
- Aspect는 예외를 삼키지 않고 재던진다.
- 트랜잭션 rollback/에러 응답 계약을 변경하지 않는다.

3. 실패 이유 태그
- `PessimisticLockingFailureException` 계열은 classifier 기준(`deadlock`, `lock_timeout`) 분류
- 그 외 예외는 클래스명 기반 reason 태그 사용

## 테스트 체크리스트

1. 성공 호출 시 duration(result=success) 기록
2. 실패 호출 시 duration(result=error) 기록
3. 실패 호출 시 failures(reason=...) 카운터 증가
