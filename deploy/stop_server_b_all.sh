#!/usr/bin/env bash
set -euo pipefail

systemctl stop campus-warning-fastapi.service >/dev/null 2>&1 || true

pkill -f "deploy/start_server_b_3_processors.sh" >/dev/null 2>&1 || true
pkill -f "tail -n 0 -f .*/warning-b-.*\\.log" >/dev/null 2>&1 || true
pkill -f "uvicorn python_service_b.main:app" >/dev/null 2>&1 || true

sleep 1

if pgrep -af "uvicorn python_service_b.main:app" >/dev/null 2>&1; then
  echo "warning: some server B processors are still running"
  pgrep -af "uvicorn python_service_b.main:app"
  exit 1
fi

echo "server B warning processors stopped"
