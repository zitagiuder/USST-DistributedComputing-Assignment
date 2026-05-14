#!/usr/bin/env bash
set -euo pipefail

pkill -f "python_service_b.topic_demo_subscriber" >/dev/null 2>&1 || true
sleep 1

if pgrep -af "python_service_b.topic_demo_subscriber" >/dev/null 2>&1; then
  echo "warning: topic demo subscribers are still running"
  pgrep -af "python_service_b.topic_demo_subscriber"
  exit 1
fi

echo "topic demo subscribers stopped"
