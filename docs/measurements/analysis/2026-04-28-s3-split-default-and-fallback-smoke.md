# S3(split 기본화 + monolith fallback) Smoke 증빙 (2026-04-28)

## 목적

- `split` 기본 경로(`runtime.mode=split, service.role=all`)에서 핵심 경계 빈이 정상 로딩되는지 확인한다.
- `monolith` fallback(`runtime.mode=monolith, service.role=all`) 복귀 시 동일 경계가 정상 로딩되는지 확인한다.

## 실행 명령

```bash
./gradlew test --tests "*SplitModeAllRoleSmokeTest" --tests "*MonolithFallbackSmokeTest"
```

## 테스트 설정

1. split 기본 경로
- `trading.runtime.mode=split`
- `trading.service.role=all`
- `trading.outbox.transport=kafka`

2. monolith fallback 경로
- `trading.runtime.mode=monolith`
- `trading.service.role=all`
- `trading.outbox.transport=kafka`

## 검증 항목

1. split 경로에서 order/matching 경계 빈 동시 로딩
2. fallback 경로에서 동일 경계 빈 로딩 유지
3. 전환/복귀 과정에서 컨텍스트 로딩 실패 없음

## 결과

- `BUILD SUCCESSFUL`
- split 기본 경로 및 monolith fallback 경로 스모크 기준 통과

## 참조

- 테스트 코드:
  - `src/test/java/com/example/trading/runtime/SplitModeAllRoleSmokeTest.java`
  - `src/test/java/com/example/trading/runtime/MonolithFallbackSmokeTest.java`
- runbook:
  - `docs/design-docs/msa-split-runtime-toggle-and-fallback.md`
