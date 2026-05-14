#!/usr/bin/env bash
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/campus-warning-system}"
VENV_DIR="${VENV_DIR:-$APP_DIR/.venv}"
ENV_FILE="${ENV_FILE:-/etc/campus-warning/server-b.env}"
LOG_DIR="${LOG_DIR:-$APP_DIR/logs}"
TOPIC_DESTINATION="${TOPIC_DESTINATION:-/topic/campus.sensor.alerts}"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

export BROKER_MODE=stomp
export BROKER_FALLBACK=0

cd "$APP_DIR"
mkdir -p "$LOG_DIR"

pkill -f "python_service_b.topic_demo_subscriber" >/dev/null 2>&1 || true

start_subscriber() {
  local role="$1"
  local log_file="$LOG_DIR/topic-demo-${role}.log"

  : > "$log_file"
  TOPIC_DESTINATION="$TOPIC_DESTINATION" \
    "$VENV_DIR/bin/python" -m python_service_b.topic_demo_subscriber "$role" \
      --destination "$TOPIC_DESTINATION" \
      > "$log_file" 2>&1 &

  echo "$role subscriber pid=$! log=$log_file"
}

start_subscriber sms
start_subscriber gate

sleep 2

echo "Topic demo subscribers are ready."
echo "Topic: $TOPIC_DESTINATION"
echo "Logs:"
echo "  $LOG_DIR/topic-demo-sms.log"
echo "  $LOG_DIR/topic-demo-gate.log"
