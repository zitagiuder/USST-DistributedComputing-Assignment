$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "rpc-demo-common.ps1")

foreach ($name in @("provider-node-b", "provider-node-a", "registry")) {
    Stop-RpcDemoProcess -Name $name | Out-Null
}
