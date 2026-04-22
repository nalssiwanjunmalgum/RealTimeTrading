#!/usr/bin/env bash
set -euo pipefail

TOTAL_REQUESTS="${STEP4_TOTAL_REQUESTS:-1000}"
WARMUP_SECONDS="${STEP4_WARMUP_SECONDS:-30}"
MEASURE_SECONDS="${STEP4_MEASURE_SECONDS:-300}"
CONCURRENCY="${STEP4_CONCURRENCY:-16,32,64}"
REPEATS="${STEP4_REPEATS:-3}"
OUTPUT_DIR="${STEP4_OUTPUT_DIR:-docs/measurements/runs}"

echo "[step4] starting local dependencies"
docker compose up -d

echo "[step4] running measurement test"
./gradlew test \
  --tests "com.example.trading.order.application.Phase9Step4MeasurementMySqlTest.runStep4MeasurementAndWriteReports" \
  -Dstep4.measurement.enabled=true \
  -Dstep4.totalRequests="${TOTAL_REQUESTS}" \
  -Dstep4.warmupSeconds="${WARMUP_SECONDS}" \
  -Dstep4.measureSeconds="${MEASURE_SECONDS}" \
  -Dstep4.concurrency="${CONCURRENCY}" \
  -Dstep4.repeats="${REPEATS}" \
  -Dstep4.outputDir="${OUTPUT_DIR}" \
  -Dtrading.outbox.transport=in_memory

echo "[step4] completed. reports are in ${OUTPUT_DIR}"
