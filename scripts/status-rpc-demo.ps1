param(
    [switch]$ShowLogs
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "rpc-demo-common.ps1")

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

function Get-RpcDemoComponents {
    return @(
        [PSCustomObject]@{ Name = "registry"; Role = "Registry"; Port = 18080 },
        [PSCustomObject]@{ Name = "provider-node-a"; Role = "Provider"; Port = 19091 },
        [PSCustomObject]@{ Name = "provider-node-b"; Role = "Provider"; Port = 19092 }
    )
}

function Get-ListeningProcessInfo {
    param(
        [Parameter(Mandatory = $true)]
        [int]$Port
    )

    try {
        $connection = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue |
            Select-Object -First 1
        if ($null -eq $connection) {
            return $null
        }
        $process = Get-Process -Id $connection.OwningProcess -ErrorAction SilentlyContinue
        return [PSCustomObject]@{
            Port = $Port
            Pid = $connection.OwningProcess
            ProcessName = if ($process) { $process.ProcessName } else { "" }
            LocalAddress = $connection.LocalAddress
        }
    } catch {
        return $null
    }
}

function Get-RecordedProcessState {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    $metadata = Get-RpcDemoProcessInfo -Name $Name
    if ($null -eq $metadata) {
        return [PSCustomObject]@{
            Metadata = $null
            Alive = $false
            MatchesRecordedProcess = $false
        }
    }

    $process = Get-Process -Id $metadata.pid -ErrorAction SilentlyContinue
    if ($null -eq $process) {
        return [PSCustomObject]@{
            Metadata = $metadata
            Alive = $false
            MatchesRecordedProcess = $false
        }
    }

    $matches = $false
    try {
        $matches = $process.StartTime.ToUniversalTime().ToString("o") -eq $metadata.startedAtUtc
    } catch {
        $matches = $false
    }

    return [PSCustomObject]@{
        Metadata = $metadata
        Alive = $true
        MatchesRecordedProcess = $matches
    }
}

function Get-LastLogLine {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path
    )

    if (-not (Test-Path $Path)) {
        return ""
    }

    $line = Get-Content -LiteralPath $Path -Encoding UTF8 -Tail 1 -ErrorAction SilentlyContinue
    if ($null -eq $line) {
        return ""
    }
    return [string]$line
}

$rows = foreach ($component in Get-RpcDemoComponents) {
    $recorded = Get-RecordedProcessState -Name $component.Name
    $listener = Get-ListeningProcessInfo -Port $component.Port
    $portOpen = Test-TcpPortOpen -Port $component.Port
    $stdoutPath = Get-RpcDemoStdoutPath -Name $component.Name
    $stderrPath = Get-RpcDemoStderrPath -Name $component.Name

    $status = if ($recorded.MatchesRecordedProcess -and $portOpen) {
        "managed-running"
    } elseif ($recorded.Alive) {
        "managed-process-no-port"
    } elseif ($portOpen) {
        "running-untracked"
    } elseif ($recorded.Metadata) {
        "stopped-stale-metadata"
    } else {
        "stopped"
    }

    [PSCustomObject]@{
        角色 = $component.Role
        名称 = $component.Name
        端口 = $component.Port
        状态 = switch ($status) {
            "managed-running" { "托管运行中" }
            "managed-process-no-port" { "进程存在但端口未监听" }
            "running-untracked" { "端口被非托管进程占用" }
            "stopped-stale-metadata" { "已停止但有残留记录" }
            "stopped" { "已停止" }
            default { $status }
        }
        监听 = $portOpen
        记录进程存活 = $recorded.Alive
        进程号 = if ($recorded.Alive) { $recorded.Metadata.pid } elseif ($listener) { $listener.Pid } elseif ($recorded.Metadata) { $recorded.Metadata.pid } else { "" }
        进程名 = if ($listener) { $listener.ProcessName } else { "" }
        最近标准输出 = Get-LastLogLine -Path $stdoutPath
        最近错误输出 = Get-LastLogLine -Path $stderrPath
        RawStatus = $status
    }
}

$rows | Select-Object 角色,名称,端口,状态,监听,记录进程存活,进程号,进程名,最近标准输出,最近错误输出 | Format-Table -AutoSize

$stale = $rows | Where-Object { $_.RawStatus -eq "stopped-stale-metadata" }
if ($stale) {
    Write-Host ""
    Write-Host "检测到残留运行记录。可执行 .\scripts\stop-rpc-demo.ps1 清理。" -ForegroundColor Yellow
}

if ($ShowLogs) {
    foreach ($component in Get-RpcDemoComponents) {
        Write-Host ""
        Write-Host "=== $($component.Name) 标准输出 ==="
        $stdoutPath = Get-RpcDemoStdoutPath -Name $component.Name
        if (Test-Path $stdoutPath) {
            Get-Content -LiteralPath $stdoutPath -Encoding UTF8 -Tail 20
        } else {
            Write-Host "(缺失)"
        }

        Write-Host "=== $($component.Name) 错误输出 ==="
        $stderrPath = Get-RpcDemoStderrPath -Name $component.Name
        if (Test-Path $stderrPath) {
            Get-Content -LiteralPath $stderrPath -Encoding UTF8 -Tail 20
        } else {
            Write-Host "(缺失)"
        }
    }
}
