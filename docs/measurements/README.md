# 계측/부하 테스트 기록 폴더

## 목적

`phase-9` 4단계 잔여(경합/정합성 계측) 실행 시, 결과를 일관된 형식으로 누적 기록한다.

기록 대상:

- 시나리오별 성능 수치(`p95`, `p99`, `throughput`)
- 경합 예외 수치(`deadlock`, `lock timeout`, `retry`)
- 정합성 검증 결과(우선순위/과체결/중복체결)
- 임계치 충족 여부 및 재시도 정책 판단 근거

## 폴더 구성

- `templates/phase-9-step4-run-template.md`
  - 단일 실행(시나리오 1개 x 동시성 1레벨 x 반복 1회) 기록 템플릿
- `phase-9-step4-summary-template.md`
  - 전체 실행(6 시나리오 x 16/32/64 x 3회) 집계/판정 템플릿
- `templates/phase-9-step4-scenario-checklist-template.md`
  - 실행 전/중/후 체크리스트 템플릿
- `runs/`
  - 실측 결과 출력 폴더(자동 생성)

## 파일명 규칙(권장)

단일 실행 기록:

- `YYYY-MM-DD-HHMM-step4-<scenario>-c<concurrency>-r<repeat>.md`

집계/최종 판정:

- `YYYY-MM-DD-HHMM-step4-summary.md`

예시:

- `2026-04-20-1930-step4-same-stock-c32-r2.md`
- `2026-04-20-2230-step4-summary.md`

## 기준 임계치 (Phase 9 4단계 확정값)

- `deadlock count = 0`
- `lock timeout count <= 1 / 1000 requests`
- `p95 <= 300ms`
- `p99 <= 800ms`
- 우선순위 위반 `0`
- 과체결 `0`
- 중복체결 `0`

## 실행 명령

```bash
scripts/measure-phase9-step4.sh
```

실패 케이스만 재실행:

```bash
scripts/measure-phase9-step4-failed.sh
```

deadlock 런 분석 리포트 생성:

```bash
scripts/analyze-phase9-step4-deadlocks.sh
```

옵션(환경 변수):

- `STEP4_TOTAL_REQUESTS` (기본 1000)
- `STEP4_WARMUP_SECONDS` (기본 30)
- `STEP4_MEASURE_SECONDS` (기본 300)
- `STEP4_CONCURRENCY` (기본 `16,32,64`)
- `STEP4_REPEATS` (기본 3)
- `STEP4_OUTPUT_DIR` (기본 `docs/measurements/runs`)

## 실행 고정 조건 (Phase 9 4단계 확정값)

- `trading.outbox.transport=in_memory`
- 로컬 MySQL (`docker compose`)
- 시나리오: 동일 종목 경쟁 / 체결-취소 경쟁 / 부분체결 연쇄 경쟁 / 종목 분리 병행 처리
- 시나리오:
  - 동일 종목 다중 incoming 경쟁(BUY incoming)
  - 동일 종목 다중 incoming 반대 방향 경쟁(SELL incoming)
  - 체결 vs 취소 경쟁
  - 부분체결 연쇄 경쟁
  - 종목 분리 병행 처리
  - 동일 종목 BUY/SELL incoming 혼합 경쟁
- 동시성: `16/32/64`
- 반복: 각 조합 `3회`
- 시간: 워밍업 `30초`, 측정 `5분`
