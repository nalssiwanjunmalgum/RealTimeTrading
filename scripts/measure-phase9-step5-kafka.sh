#!/usr/bin/env bash
set -euo pipefail

TOTAL_REQUESTS="${STEP5_TOTAL_REQUESTS:-1000}"
WARMUP_SECONDS="${STEP5_WARMUP_SECONDS:-30}"
MEASURE_SECONDS="${STEP5_MEASURE_SECONDS:-300}"
CONCURRENCY="${STEP5_CONCURRENCY:-16,32,64}"
REPEATS="${STEP5_REPEATS:-3}"
OUTPUT_DIR="${STEP5_OUTPUT_DIR:-docs/measurements/runs/kafka}"
KAFKA_BOOTSTRAP_SERVERS="${STEP5_KAFKA_BOOTSTRAP_SERVERS:-localhost:9092}"
SCENARIOS="${STEP5_SCENARIOS:-same-stock-incoming,same-stock-incoming-sell,fill-cancel-race,partial-fill-chain,multi-stock-parallel,buy-sell-mixed-incoming}"

mkdir -p "${OUTPUT_DIR}"

echo "[step5-kafka] starting local dependencies"
docker compose up -d

RUN_ID="$(date +%Y%m%d%H%M%S)-$$"
IFS=',' read -r -a SCENARIO_LIST <<< "${SCENARIOS}"

echo "[step5-kafka] running measurement test (transport=kafka)"
for scenario in "${SCENARIO_LIST[@]}"; do
  IFS=',' read -r -a CONCURRENCY_LIST <<< "${CONCURRENCY}"
  for concurrency in "${CONCURRENCY_LIST[@]}"; do
    for ((repeat = 1; repeat <= REPEATS; repeat++)); do
      topic="order.created.step5.${scenario}.c${concurrency}.r${repeat}.${RUN_ID}"
      group="matching-step5-${scenario}-c${concurrency}-r${repeat}-${RUN_ID}"
      echo "[step5-kafka] scenario=${scenario} concurrency=${concurrency} repeat=${repeat} topic=${topic} group=${group}"
      ./gradlew test \
        --tests "com.example.trading.order.application.Phase9Step4MeasurementMySqlTest.runStep4MeasurementAndWriteReports" \
        -Dstep4.measurement.enabled=true \
        -Dstep4.scenarios="${scenario}" \
        -Dstep4.totalRequests="${TOTAL_REQUESTS}" \
        -Dstep4.warmupSeconds="${WARMUP_SECONDS}" \
        -Dstep4.measureSeconds="${MEASURE_SECONDS}" \
        -Dstep4.concurrency="${concurrency}" \
        -Dstep4.repeats=1 \
        -Dstep4.outputDir="${OUTPUT_DIR}" \
        -Dtrading.outbox.transport=kafka \
        -Dspring.kafka.bootstrap-servers="${KAFKA_BOOTSTRAP_SERVERS}" \
        -Dtrading.outbox.kafka.order-created-topic="${topic}" \
        -Dtrading.outbox.kafka.consumer-group="${group}"
    done
  done
done

echo "[step5-kafka] completed. reports are in ${OUTPUT_DIR}"
