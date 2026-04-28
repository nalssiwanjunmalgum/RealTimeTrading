# MSA 전환 가정 기반 비교 리포트 템플릿

## 1. 실행 메타

- 실행 ID:
- 실행 일시:
- 작성자:
- 브랜치/커밋:
- 환경(로컬/스테이징):

## 2. 트래픽 가정 라벨 (필수)

- 라벨: `NORMAL | BURST | LIMIT`
- 가정 설명:
  - 예: "일반 운영 트래픽", "5분 버스트 유입", "한계 탐색 부하"
- 이번 실행에서 검증하려는 질문:

## 3. 시나리오 정의

- 시나리오명:
- 종목 패턴: `single-stock(hot key) | multi-stock`
- 동시성/요청량:
- 실행 시간:
- 반복 횟수:

## 4. 관측 지표 (Ingress / Drain 분리)

### 4.1 Ingress

- create success rate:
- create p95:
- create p99:
- create throughput:

### 4.2 Drain

- consume success/error:
- outbox pending(시작/최대/종료):
- consumer lag(증가 추세 지속 시간):
- matching 처리 시간(가능 시 분해):

### 4.3 운영 진단 지표 (Monolithic 기준 복원)

- deadlock count:
- lock timeout count:
- retry count:
- drain wait(ms):
- end-to-end elapsed(ms):

### 4.4 outbox/publish 실패 분해

- publish_ok:
- publish_retryable_failed:
- publish_fatal_failed:
- publish_dlq_dispatched:
- publish_avg_wait_ms:
- outbox status transitions:
  - status_published:
  - status_retryable_failed:
  - status_dlq_sent:
  - status_fatal_failed:

### 4.5 DB/인프라 요약 지표

- reads/req:
- writes/req:
- Com_select / Com_insert / Com_update / Com_delete:
- Com_commit / Com_rollback:
- Questions:

### 4.6 정합성 게이트

- 우선순위 위반:
- 과체결:
- 중복체결:

## 5. 판정 (PASS / WARN / HOLD)

- 판정:
- 근거:
  - `PASS`: 정합성 0 위반 + 지연/적체 기준 충족
  - `WARN`: 정합성은 유지되나 지연 또는 적체 경고 진입
  - `HOLD`: 정합성 위반 또는 심각 임계 진입

## 6. 병목 단계 추정

- 1차 병목 단계:
  - `주문 | relay | publish | consume | matching`
- 근거 지표:
- 확신도(상/중/하):

## 7. 개선 액션

- 이번 실행 기준 즉시 개선 항목:
- 다음 실행에서 바뀌는 조건(하나만):
- 재측정 계획(동일 가정 재실행 여부):

## 8. 가용선 확정 누적 메모 (추후 평가)

- 일반 트래픽 가용선 후보:
- Burst 가용선 후보:
- 회복시간/운영 여유도 메모:
- 확정 여부: `미확정 | 잠정 | 확정`

## 9. 참조 경로

- 원본 실행 결과:
- 관련 분석 문서:
- 관련 설계/체크리스트:
