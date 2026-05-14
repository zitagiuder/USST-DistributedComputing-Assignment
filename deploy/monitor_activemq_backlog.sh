#!/usr/bin/env bash
set -euo pipefail

BROKER_URL="${BROKER_URL:-http://127.0.0.1:8161}"
BROKER_USER="${BROKER_USER:-admin}"
BROKER_PASSWORD="${BROKER_PASSWORD:-admin}"
QUEUE_NAME="${QUEUE_NAME:-campus.sensor.alerts}"
QUEUE_BACKLOG_THRESHOLD="${QUEUE_BACKLOG_THRESHOLD:-100}"
INTERVAL_SECONDS="${INTERVAL_SECONDS:-5}"
ONCE="${ONCE:-0}"
ALERT_WEBHOOK_URL="${ALERT_WEBHOOK_URL:-}"

read_attr() {
  local attr="$1"
  local url="${BROKER_URL}/api/jolokia/read/org.apache.activemq:type=Broker,brokerName=localhost,destinationType=Queue,destinationName=${QUEUE_NAME}/${attr}"
  curl -fsS -u "${BROKER_USER}:${BROKER_PASSWORD}" -H "Origin: ${BROKER_URL}" "$url" \
    | sed -n 's/.*"value":\([0-9][0-9]*\).*/\1/p'
}

send_alert() {
  local message="$1"
  echo "$message"
  logger -t campus-warning-backlog "$message" || true

  if [[ -n "$ALERT_WEBHOOK_URL" ]]; then
    curl -fsS \
      -H "content-type: application/json" \
      -d "{\"text\":\"${message}\"}" \
      "$ALERT_WEBHOOK_URL" >/dev/null || true
  fi
}

while true; do
  queue_size="$(read_attr QueueSize)"
  consumer_count="$(read_attr ConsumerCount)"
  enqueue_count="$(read_attr EnqueueCount)"
  dequeue_count="$(read_attr DequeueCount)"
  now="$(date '+%F %T')"

  echo "${now} queue=${QUEUE_NAME} pending=${queue_size:-unknown} consumers=${consumer_count:-unknown} enqueued=${enqueue_count:-unknown} dequeued=${dequeue_count:-unknown}"

  if [[ -n "${queue_size:-}" && "$queue_size" -ge "$QUEUE_BACKLOG_THRESHOLD" ]]; then
    send_alert "ALERT queue=${QUEUE_NAME} pending=${queue_size} threshold=${QUEUE_BACKLOG_THRESHOLD} consumers=${consumer_count:-unknown}"
  fi

  if [[ "$ONCE" == "1" ]]; then
    break
  fi

  sleep "$INTERVAL_SECONDS"
done
