# S2(matching-service) Split Role Smoke 증빙 (2026-04-28)

## 목적

- `trading.service.role=matching` split 런타임에서 matching 경계 빈이 정상 로딩되고,
  order relay 경계 빈이 비활성화되는지 검증한다.

## 실행 명령

```bash
./gradlew test --tests "*MatchingRoleSplitSmokeTest"
```

## 테스트 설정

- `trading.runtime.mode=split`
- `trading.service.role=matching`
- `trading.outbox.transport=kafka`
- `spring.kafka.bootstrap-servers=localhost:9092,localhost:9094,localhost:9096`

## 검증 항목

1. matching 경계 빈 로딩 확인
- `OrderCreatedKafkaConsumer`
- `OrderCreatedConsumerService`
- `MatchingService`

2. order relay 경계 빈 비활성화 확인
- `KafkaOrderCreatedEventDispatcher` 없음
- `OrderCreatedEventProcessor` 없음
- `OrderCreatedOutboxRelay` 없음

## 결과

- `BUILD SUCCESSFUL`
- split role=matching 스캐폴딩이 의도대로 동작함을 확인

## 참조

- 테스트 코드: `src/test/java/com/example/trading/runtime/MatchingRoleSplitSmokeTest.java`
- 실행 계획: `docs/exec-plans/active/phase-msa-transition-service-split-execution.md`
