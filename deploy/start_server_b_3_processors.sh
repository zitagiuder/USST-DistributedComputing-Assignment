#!/usr/bin/env bash
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/campus-warning-system}"
VENV_DIR="${VENV_DIR:-$APP_DIR/.venv}"
ENV_FILE="${ENV_FILE:-/etc/campus-warning/server-b.env}"
PROCESSOR_COUNT=3
PROCESSOR_PREFIX="${PROCESSOR_PREFIX:-warning-b}"
BASE_HTTP_PORT="${BASE_HTTP_PORT:-3001}"
LOG_LEVEL="${LOG_LEVEL:-info}"
LOG_DIR="${LOG_DIR:-$APP_DIR/logs}"
FORCE_STOMP="${FORCE_STOMP:-1}"
TAIL_LOGS="${TAIL_LOGS:-1}"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

if [[ "$FORCE_STOMP" == "1" ]]; then
  export BROKER_MODE=stomp
  export BROKER_FALLBACK=0
fi

export BROKER_QUEUE_PREFETCH="${BROKER_QUEUE_PREFETCH:-1}"

cd "$APP_DIR"
mkdir -p "$LOG_DIR"

pids=()
tail_pid=""

cleanup() {
  echo "Stopping server B processors..."
  if [[ -n "$tail_pid" ]] && kill -0 "$tail_pid" >/dev/null 2>&1; then
    kill "$tail_pid" >/dev/null 2>&1 || true
  fi
  for pid in "${pids[@]}"; do
    if kill -0 "$pid" >/dev/null 2>&1; then
      kill "$pid" >/dev/null 2>&1 || true
    fi
  done
  wait || true
}

trap 'cleanup; exit 0' INT TERM

for index in $(seq 1 "$PROCESSOR_COUNT"); do
  port=$((BASE_HTTP_PORT + index - 1))
  processor_id="${PROCESSOR_PREFIX}-${index}"
  log_file="$LOG_DIR/${processor_id}.log"

  echo "Starting $processor_id on port $port, log: $log_file"
  WARNING_PROCESSOR_ID="$processor_id" \
  HTTP_PORT="$port" \
    "$VENV_DIR/bin/python" -m uvicorn python_service_b.main:app \
      --host 0.0.0.0 \
      --port "$port" \
      --log-level "$LOG_LEVEL" \
      >"$log_file" 2>&1 &

  pids+=("$!")
done

cat <<EOF
Started $PROCESSOR_COUNT server B warning processors.

Dashboards:
$(for index in $(seq 1 "$PROCESSOR_COUNT"); do port=$((BASE_HTTP_PORT + index - 1)); echo "  http://SERVER_B_IP:$port/"; done)

Watch processing distribution:
  tail -f $LOG_DIR/${PROCESSOR_PREFIX}-*.log

Press Ctrl+C to stop all processors.
EOF

if [[ "$TAIL_LOGS" == "1" ]]; then
  tail -n 0 -f "$LOG_DIR"/"${PROCESSOR_PREFIX}"-*.log &
  tail_pid="$!"
fi

while true; do
  for pid in "${pids[@]}"; do
    if ! kill -0 "$pid" >/dev/null 2>&1; then
      echo "A server B processor exited. Stopping the remaining processors." >&2
      cleanup
      exit 1
    fi
  done
  sleep 2
done
