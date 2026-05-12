#!/usr/bin/env bash
set -euo pipefail

cd "$(cd "$(dirname "$0")/.." && pwd)"

nohup java -cp out com.example.rpc.market.provider.ProviderMain out/provider-server-b.properties > provider-node-b.stdout.log 2> provider-node-b.stderr.log < /dev/null &
pid="$!"
echo "${pid}" > provider-node-b.pid
echo "provider_node_b_pid=${pid}"
sleep 1

ps -ef | grep '[c]om.example.rpc' || true
