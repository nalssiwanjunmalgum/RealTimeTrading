# MSA 전환 가정 기반 비교 리포트 (LIMIT)

## 1. 실행 메타

- 실행 ID: `msa-c1-limit-20260428-220816`
- 실행 일시: `2026-04-28 22:17 (KST)`
- 환경: `local (docker compose)`

## 2. 트래픽 가정 라벨

- 라벨: `LIMIT`
- 가정 설명: 안정 운영 범위를 넘겨 한계 지점을 탐색
- 검증 질문: 정합성은 유지되는가, 그리고 임계 초과는 어느 지표에서 먼저 나타나는가?

## 3. 시나리오 정의

- 시나리오명: `same-stock-incoming`
- 종목 패턴: `single-stock(hot key)`
- 동시성/요청량: `80 / 1000`
- 실행 시간: `warmup 5s + measure 30s`
- 반복 횟수: `1`

## 4. 관측 지표

- Ingress:
  - create success rate: `100%`
  - create p95/p99: `616ms / 679ms`
  - create throughput: `208.99 req/s`
- Drain:
  - outbox pending: `744`
  - consumer lag: 절대값 미수집(추세 기반 별도 수집 필요)
- 운영 진단:
  - deadlock/timeout/retry: `0/0/0`
- 정합성:
  - 우선순위/과체결/중복체결: `0/0/0`

## 5. 판정

- 판정: `WARN`
- 근거:
  - 정합성은 유지되나 p95가 크게 임계 초과(`616ms > 300ms`)
  - 접수 처리량은 증가했지만 사용자 체감 지연이 한계 구간으로 진입

## 6. 병목 단계 추정

- 1차 병목 단계: `matching`
- 근거: pending은 낮아도 지연이 급증(처리량 대비 lock/settle 구간 부담 추정)
- 확신도: `중`

## 7. 개선 액션

- 즉시 개선: matching 경계 계측 지표를 기준으로 lock/settle 집중 최적화
- 다음 실행 변경 조건: 트랜잭션 경계/락 전략 변경 1건 반영 후 재측정
- 재측정: 동일 `LIMIT` 가정 재실행

## 8. 참조 경로

- 원본 실행 결과: `docs/measurements/runs/msa-c1-limit-20260428-220816/2026-04-28-221745-step4-same-stock-incoming-c80-r1.md`
