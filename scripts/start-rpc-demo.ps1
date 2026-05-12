param(
    [switch]$Build,

    [switch]$KeepAlive,

    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$ClientArgs
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "rpc-demo-common.ps1")

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

if ($ClientArgs.Count -eq 0) {
    $ClientArgs = @("demo")
}

Ensure-BuildOutput -ForceBuild:$Build
$java = Resolve-JavaCommand
$keepProcesses = $false

try {
    Write-Host "== 启动本机 RPC 后端 ==" -ForegroundColor Cyan
    Write-Host "清理旧的本机模拟进程..." -ForegroundColor DarkGray
    foreach ($name in @("provider-node-b", "provider-node-a", "registry")) {
        Stop-RpcDemoProcess -Name $name -Quiet | Out-Null
    }

    Write-Host "[1/3] 启动 Registry，端口 18080..." -ForegroundColor Cyan
    Start-RpcDemoJavaProcess `
        -Name "registry" `
        -JavaPath $java `
        -MainClass "com.example.rpc.framework.bootstrap.RegistryMain" `
        -MainArgs @("out\registry.properties") `
        -Port 18080
    Wait-RpcDemoPort -Name "registry" -Port 18080
    Write-Host "      Registry 已监听 127.0.0.1:18080" -ForegroundColor Green

    Write-Host "[2/3] 启动 Provider node-a，端口 19091..." -ForegroundColor Cyan
    Start-RpcDemoJavaProcess `
        -Name "provider-node-a" `
        -JavaPath $java `
        -MainClass "com.example.rpc.market.provider.ProviderMain" `
        -MainArgs @("out\provider-node-a.properties") `
        -Port 19091
    Wait-RpcDemoPort -Name "provider-node-a" -Port 19091
    Write-Host "      Provider node-a 已监听 127.0.0.1:19091" -ForegroundColor Green

    Write-Host "[3/3] 启动 Provider node-b，端口 19092..." -ForegroundColor Cyan
    Start-RpcDemoJavaProcess `
        -Name "provider-node-b" `
        -JavaPath $java `
        -MainClass "com.example.rpc.market.provider.ProviderMain" `
        -MainArgs @("out\provider-node-b.properties") `
        -Port 19092
    Wait-RpcDemoPort -Name "provider-node-b" -Port 19092
    Write-Host "      Provider node-b 已监听 127.0.0.1:19092" -ForegroundColor Green

    Write-Host "本机 RPC 后端已就绪。" -ForegroundColor Green
    Write-Host "== 运行 RPC 客户端演示 ==" -ForegroundColor Cyan
    & $java "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" "-Dsun.stderr.encoding=UTF-8" -cp out com.example.rpc.market.MarketApplicationMain out\app-rpc.properties @ClientArgs
    if ($LASTEXITCODE -ne 0) {
        throw "RPC 客户端演示失败，退出码 $LASTEXITCODE"
    }

    if ($KeepAlive) {
        $keepProcesses = $true
        Write-Host "Registry 和两个 Provider 将继续在后台运行。" -ForegroundColor Green
        Write-Host "停止命令: .\scripts\stop-rpc-demo.ps1" -ForegroundColor Yellow
    }
} finally {
    if (-not $keepProcesses) {
        Write-Host "演示结束，正在清理本机 RPC 后端..." -ForegroundColor DarkGray
        foreach ($name in @("provider-node-b", "provider-node-a", "registry")) {
            Stop-RpcDemoProcess -Name $name -Quiet | Out-Null
        }
    }
}
