#!/usr/bin/env bash
set -euo pipefail

SUMMARY_FILE="${1:-}"
if [[ -z "${SUMMARY_FILE}" ]]; then
  SUMMARY_FILE="$(ls -1 docs/measurements/runs/*-step4-summary.md | sort | tail -n 1)"
fi

if [[ ! -f "${SUMMARY_FILE}" ]]; then
  echo "[rerun] summary file not found: ${SUMMARY_FILE}" >&2
  exit 1
fi

RERUN_REPEATS="${STEP4_RERUN_REPEATS:-1}"
TOTAL_REQUESTS="${STEP4_TOTAL_REQUESTS:-1000}"
WARMUP_SECONDS="${STEP4_WARMUP_SECONDS:-30}"
MEASURE_SECONDS="${STEP4_MEASURE_SECONDS:-300}"
OUTPUT_DIR="${STEP4_OUTPUT_DIR:-docs/measurements/reruns}"
DRY_RUN="${STEP4_DRY_RUN:-false}"
mkdir -p "${OUTPUT_DIR}"

echo "[rerun] source summary: ${SUMMARY_FILE}"
echo "[rerun] extracting failed scenario/concurrency pairs"

TARGETS_RAW="$(python3 - "${SUMMARY_FILE}" <<'PY'
import re,sys
summary=sys.argv[1]
mapping={
    "동일 종목 다중 incoming 경쟁":"same-stock-incoming",
    "동일 종목 다중 incoming 반대 방향 경쟁":"same-stock-incoming-sell",
    "체결 vs 취소 경쟁":"fill-cancel-race",
    "부분체결 연쇄 경쟁":"partial-fill-chain",
    "종목 분리 병행 처리":"multi-stock-parallel",
    "동일 종목 BUY/SELL incoming 혼합 경쟁":"buy-sell-mixed-incoming",
}
rows=[]
for line in open(summary,encoding='utf-8'):
    if not line.startswith("| "):
        continue
    cols=[c.strip() for c in line.strip().strip('|').split('|')]
    if len(cols) < 12:
        continue
    scenario_name=cols[0]
    if scenario_name in ("시나리오","---"):
        continue
    conc=cols[1]
    verdict=cols[11]
    if verdict != "FAIL":
        continue
    sid=mapping.get(scenario_name)
    if sid is None:
        continue
    rows.append((sid,conc))
unique=sorted(set(rows))
for sid,conc in unique:
    print(f"{sid}:{conc}")
PY
)"

TARGETS=()
while IFS= read -r line; do
  [[ -z "${line}" ]] && continue
  TARGETS+=("${line}")
done <<< "${TARGETS_RAW}"

if [[ ${#TARGETS[@]} -eq 0 ]]; then
  echo "[rerun] no failed targets found"
  exit 0
fi

echo "[rerun] targets: ${#TARGETS[@]}"
for target in "${TARGETS[@]}"; do
  scenario="${target%%:*}"
  concurrency="${target##*:}"
  echo "[rerun] scenario=${scenario} concurrency=${concurrency} repeats=${RERUN_REPEATS}"
  if [[ "${DRY_RUN}" == "true" ]]; then
    continue
  fi
  ./gradlew test \
    --tests "com.example.trading.order.application.Phase9Step4MeasurementMySqlTest.runStep4MeasurementAndWriteReports" \
    -Dstep4.measurement.enabled=true \
    -Dstep4.scenarios="${scenario}" \
    -Dstep4.totalRequests="${TOTAL_REQUESTS}" \
    -Dstep4.warmupSeconds="${WARMUP_SECONDS}" \
    -Dstep4.measureSeconds="${MEASURE_SECONDS}" \
    -Dstep4.concurrency="${concurrency}" \
    -Dstep4.repeats="${RERUN_REPEATS}" \
    -Dstep4.outputDir="${OUTPUT_DIR}" \
    -Dtrading.outbox.transport=in_memory
done

echo "[rerun] completed. reports are in ${OUTPUT_DIR}"
