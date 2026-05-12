param(
    [switch]$Build,

    [string]$RpcConfig = "out\client.properties",

    [string]$LocalConfig = "out\app-local.properties"
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "rpc-demo-common.ps1")

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

Ensure-BuildOutput -ForceBuild:$Build
$java = Resolve-JavaCommand
& $java "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" "-Dsun.stderr.encoding=UTF-8" -cp out com.example.rpc.market.console.MarketConsoleMain $RpcConfig $LocalConfig
