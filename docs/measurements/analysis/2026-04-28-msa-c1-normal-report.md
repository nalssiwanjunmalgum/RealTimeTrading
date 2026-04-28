# MSA 전환 가정 기반 비교 리포트 (NORMAL)

## 1. 실행 메타

- 실행 ID: `msa-c1-normal-20260428-220816`
- 실행 일시: `2026-04-28 22:10 (KST)`
- 작성자: `@hwangseonghun`
- 환경: `local (docker compose)`

## 2. 트래픽 가정 라벨

- 라벨: `NORMAL`
- 가정 설명: 일반 운영 구간에서의 멀티 종목 병행 유입
- 검증 질문: 정합성 유지 + Ingress/Drain 분리 관측이 가능한가?

## 3. 시나리오 정의

- 시나리오명: `multi-stock-parallel`
- 종목 패턴: `multi-stock`
- 동시성/요청량: `16 / 1000`
- 실행 시간: `warmup 5s + measure 30s`
- 반복 횟수: `1`

## 4. 관측 지표

- Ingress:
  - create success rate: `100%`
  - create p95/p99: `233ms / 317ms`
  - create throughput: `141.14 req/s`
- Drain:
  - outbox pending: `2200`
  - consume success/error: run 산출물에서 개별 카운트 미기록(요약 표는 summary 파일 참조)
  - consumer lag: 절대값 미수집(추세 기반 별도 수집 필요)
- 운영 진단:
  - deadlock/timeout/retry: `0/0/0`
- 정합성:
  - 우선순위/과체결/중복체결: `0/0/0`

## 5. 판정

- 판정: `WARN`
- 근거:
  - 정합성은 유지되고 p95/p99는 통과했으나,
  - outbox pending이 경고선(>=1500)을 초과(`2200`)

## 6. 병목 단계 추정

- 1차 병목 단계: `consume/matching`
- 근거: 접수 성공률/지연은 양호하나 pending backlog가 높음
- 확신도: `중`

## 7. 개선 액션

- 즉시 개선: consume concurrency, relay/publish 처리량 파라미터 비교 실험
- 다음 실행 변경 조건: listener concurrency 상향 A/B
- 재측정: 동일 `NORMAL` 가정 재실행

## 8. 참조 경로

- 원본 실행 결과: `docs/measurements/runs/msa-c1-normal-20260428-220816/2026-04-28-221005-step4-multi-stock-parallel-c16-r1.md`
