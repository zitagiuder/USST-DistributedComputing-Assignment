#!/usr/bin/env bash
set -euo pipefail

APP_DIR="${APP_DIR:-/opt/campus-warning-system}"
LOG_DIR="${LOG_DIR:-$APP_DIR/logs}"
LAUNCHER_LOG="${LAUNCHER_LOG:-$LOG_DIR/three-processors-launcher.log}"

mkdir -p "$LOG_DIR"

pkill -f "uvicorn python_service_b.main:app" >/dev/null 2>&1 || true
systemctl stop campus-warning-fastapi.service >/dev/null 2>&1 || true

cd "$APP_DIR"
nohup env TAIL_LOGS=1 bash deploy/start_server_b_3_processors.sh >"$LAUNCHER_LOG" 2>&1 < /dev/null &

echo "started"
echo "$LAUNCHER_LOG"
