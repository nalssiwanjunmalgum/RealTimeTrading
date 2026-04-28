# S1(order-service) Split Role Smoke 증빙 (2026-04-28)

## 목적

- `trading.service.role=order` split 런타임에서 order 경계 빈이 정상 로딩되고,
  matching 경계 빈이 비활성화되는지 검증한다.

## 실행 명령

```bash
./gradlew test --tests "*OrderRoleSplitSmokeTest"
```

## 테스트 설정

- `trading.runtime.mode=split`
- `trading.service.role=order`
- `trading.outbox.transport=kafka`
- `spring.kafka.bootstrap-servers=localhost:9092,localhost:9094,localhost:9096`

## 검증 항목

1. order 경계 빈 로딩 확인
- `KafkaOrderCreatedEventDispatcher`
- `OrderCreatedEventProcessor`
- `OrderCreatedOutboxRelay`

2. matching 경계 빈 비활성화 확인
- `OrderCreatedKafkaConsumer` 없음
- `MatchingService` 없음

## 결과

- `BUILD SUCCESSFUL`
- split role=order 스캐폴딩이 의도대로 동작함을 확인

## 참조

- 테스트 코드: `src/test/java/com/example/trading/runtime/OrderRoleSplitSmokeTest.java`
- 체크리스트: `docs/design-docs/msa-s1-order-split-smoke-checklist.md`
