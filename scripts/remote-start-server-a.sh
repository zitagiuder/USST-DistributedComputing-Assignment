#!/usr/bin/env bash
set -euo pipefail

cd "$(cd "$(dirname "$0")/.." && pwd)"

start_component() {
    local name="$1"
    shift
    nohup "$@" > "${name}.stdout.log" 2> "${name}.stderr.log" < /dev/null &
    local pid="$!"
    echo "${pid}" > "${name}.pid"
    echo "${name}_pid=${pid}"
}

start_component registry java -cp out com.example.rpc.framework.bootstrap.RegistryMain out/registry-server-a.properties
sleep 2
start_component provider-node-a java -cp out com.example.rpc.market.provider.ProviderMain out/provider-server-a.properties
sleep 1

ps -ef | grep '[c]om.example.rpc' || true
