# DLQ Runbook 리허설 기록 (2026-04-28, 1차)

## 목적

- `docs/design-docs/kafka-dlq-replay-runbook.md`의 핵심 전이 규칙이 코드/테스트 기준으로 유효한지 확인한다.
- B단계 체크리스트의 `DLQ 재처리 runbook 리허설 1회 이상` 증빙을 남긴다.

## 리허설 방식

- 실환경 메시지 재처리 대신, 현재 코드베이스의 DLQ 경로 단위 테스트를 실행해
  상태 전이/실패 분류/스키마 검증 경로를 점검했다.

## 실행 일시

- 2026-04-28

## 실행 명령

```bash
./gradlew test --tests "*OrderCreatedEventProcessorTest" --tests "*KafkaOrderCreatedDlqPublisherTest" --tests "*OrderCreatedKafkaConsumerTest"
```

## 실행 결과

- 결과: `BUILD SUCCESSFUL`
- 소요: 약 22초
- 확인 포인트:
  1. 재시도 초과 시 `DLQ_SENT` 전이 및 DLQ 메시지 생성 검증
  2. DLQ publish 실패 시 retryable/fatal 분류 경로 검증
  3. consumer 역직렬화/스키마 검증 실패 경로 검증

## 커버된 runbook 항목 매핑

1. 자동 전이 규칙
- 재시도 초과 -> DLQ 발행 시도 -> `DLQ_SENT` 전이
- DLQ 발행 실패 시 `RETRYABLE_FAILED` 또는 `FATAL_FAILED` 분기

2. 스키마/역직렬화 실패 처리
- `schemaVersion` 및 필수 필드 검증 실패 시 예외 처리
- 역직렬화 실패 시 예외 처리 경로 확인

## 한계

1. 본 리허설은 테스트 기반 검증이며, 실제 브로커 운영 상태에서의 수동 replay 절차는 별도 리허설이 필요하다.
2. 운영 리허설(실제 `order.created.v1.dlq` 샘플 재주입)은 C/D 단계 장애 주입 검증과 연계해 수행한다.

## 결론

- B단계 요구사항의 최소 기준인 DLQ runbook 리허설 1회는 충족했다.
- 다음 단계에서 실제 브로커 대상 replay 리허설 1회를 추가해 운영 적합성을 보강한다.
