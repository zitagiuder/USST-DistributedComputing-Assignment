#!/usr/bin/env bash
set -euo pipefail

cd "$(cd "$(dirname "$0")/.." && pwd)"

stop_pid_file() {
    local pid_file="$1"
    local name
    name="$(basename "$pid_file" .pid)"

    if [[ ! -f "$pid_file" ]]; then
        echo "skip ${name}: pid file missing"
        return 0
    fi

    local pid
    pid="$(tr -d '[:space:]' < "$pid_file")"
    if [[ -z "$pid" ]]; then
        echo "skip ${name}: pid file is empty"
        rm -f "$pid_file"
        return 0
    fi

    if kill -0 "$pid" 2>/dev/null; then
        kill "$pid" 2>/dev/null || true
        sleep 1
        if kill -0 "$pid" 2>/dev/null; then
            kill -9 "$pid" 2>/dev/null || true
        fi
        echo "stopped ${name} pid=${pid}"
    else
        echo "skip ${name}: process not running"
    fi

    rm -f "$pid_file"
}

if [[ $# -eq 0 ]]; then
    shopt -s nullglob
    pid_files=(./*.pid)
    shopt -u nullglob
    if [[ ${#pid_files[@]} -eq 0 ]]; then
        pkill -f '[c]om.example.rpc' || true
    else
        for pid_file in "${pid_files[@]}"; do
            stop_pid_file "$pid_file"
        done
    fi
else
    for name in "$@"; do
        stop_pid_file "./${name}.pid"
    done
fi

ps -ef | grep '[c]om.example.rpc' || true
