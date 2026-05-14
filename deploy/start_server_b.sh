#!/usr/bin/env bash
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/campus-warning-system}"
VENV_DIR="${VENV_DIR:-$APP_DIR/.venv}"
ENV_FILE="${ENV_FILE:-/etc/campus-warning/server-b.env}"
HTTP_PORT="${HTTP_PORT:-3001}"
LOG_LEVEL="${LOG_LEVEL:-info}"

if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

cd "$APP_DIR"
exec "$VENV_DIR/bin/python" -m uvicorn python_service_b.main:app --host 0.0.0.0 --port "$HTTP_PORT" --log-level "$LOG_LEVEL"
