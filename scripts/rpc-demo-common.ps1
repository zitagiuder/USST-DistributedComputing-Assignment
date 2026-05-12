$ErrorActionPreference = "Stop"

function Get-ProjectRoot {
    return Split-Path -Parent $PSScriptRoot
}

function Resolve-JavaCommand {
    if ($env:JAVA_HOME) {
        $javaHomeJava = Join-Path $env:JAVA_HOME "bin\java.exe"
        if (Test-Path $javaHomeJava) {
            return $javaHomeJava
        }
    }

    $installedJdk = Get-ChildItem -Path "C:\Program Files\Java" -Directory -Filter "jdk*" -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($installedJdk) {
        $javaPath = Join-Path $installedJdk.FullName "bin\java.exe"
        if (Test-Path $javaPath) {
            return $javaPath
        }
    }

    $command = Get-Command java -ErrorAction Stop
    return $command.Source
}

function Get-RpcDemoStateDirectory {
    $stateDir = Join-Path (Get-ProjectRoot) ".runtime\rpc-demo"
    if (-not (Test-Path $stateDir)) {
        New-Item -ItemType Directory -Path $stateDir -Force | Out-Null
    }
    return $stateDir
}

function Get-RpcDemoMetadataPath {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    return Join-Path (Get-RpcDemoStateDirectory) "$Name.json"
}

function Get-RpcDemoStdoutPath {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    return Join-Path (Get-RpcDemoStateDirectory) "$Name.stdout.log"
}

function Get-RpcDemoStderrPath {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    return Join-Path (Get-RpcDemoStateDirectory) "$Name.stderr.log"
}

function Get-RpcDemoProcessInfo {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    $metadataPath = Get-RpcDemoMetadataPath -Name $Name
    if (-not (Test-Path $metadataPath)) {
        return $null
    }

    return Get-Content -LiteralPath $metadataPath -Raw | ConvertFrom-Json
}

function Remove-RpcDemoProcessInfo {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    $metadataPath = Get-RpcDemoMetadataPath -Name $Name
    if (Test-Path $metadataPath) {
        Remove-Item -LiteralPath $metadataPath -Force
    }
}

function Save-RpcDemoProcessInfo {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,

        [Parameter(Mandatory = $true)]
        [System.Diagnostics.Process]$Process,

        [Parameter(Mandatory = $true)]
        [string]$MainClass,

        [Parameter(Mandatory = $true)]
        [string[]]$MainArgs,

        [Parameter(Mandatory = $true)]
        [int]$Port
    )

    $processStartTimeUtc = (Get-Process -Id $Process.Id -ErrorAction Stop).StartTime.ToUniversalTime().ToString("o")
    $info = [PSCustomObject]@{
        name = $Name
        pid = $Process.Id
        startedAtUtc = $processStartTimeUtc
        port = $Port
        mainClass = $MainClass
        mainArgs = $MainArgs
        stdoutLog = Get-RpcDemoStdoutPath -Name $Name
        stderrLog = Get-RpcDemoStderrPath -Name $Name
    }

    $info | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Get-RpcDemoMetadataPath -Name $Name)
    return $info
}

function Test-TcpPortOpen {
    param(
        [Parameter(Mandatory = $true)]
        [int]$Port
    )

    try {
        $listeners = [System.Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
        return $listeners.Port -contains $Port
    } catch {
        return $false
    }
}

function Wait-RpcDemoPort {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,

        [Parameter(Mandatory = $true)]
        [int]$Port,

        [int]$TimeoutSeconds = 10
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $processInfo = Get-RpcDemoProcessInfo -Name $Name
        if ($null -eq $processInfo) {
            break
        }

        $process = Get-Process -Id $processInfo.pid -ErrorAction SilentlyContinue
        if ($null -eq $process) {
            break
        }

        if (Test-TcpPortOpen -Port $Port) {
            return
        }

        Start-Sleep -Milliseconds 250
    }

    $details = Get-RpcDemoFailureDetails -Name $Name
    throw "Timed out waiting for $Name on port $Port.`n$details"
}

function Get-RpcDemoFailureDetails {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name
    )

    $stdoutPath = Get-RpcDemoStdoutPath -Name $Name
    $stderrPath = Get-RpcDemoStderrPath -Name $Name
    $stdoutTail = if (Test-Path $stdoutPath) {
        (Get-Content -LiteralPath $stdoutPath -Encoding UTF8 -Tail 20) -join [Environment]::NewLine
    } else {
        "(stdout log missing)"
    }
    $stderrTail = if (Test-Path $stderrPath) {
        (Get-Content -LiteralPath $stderrPath -Encoding UTF8 -Tail 20) -join [Environment]::NewLine
    } else {
        "(stderr log missing)"
    }

    return "stdout:`n$stdoutTail`n`nstderr:`n$stderrTail"
}

function Start-RpcDemoJavaProcess {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,

        [Parameter(Mandatory = $true)]
        [string]$JavaPath,

        [Parameter(Mandatory = $true)]
        [string]$MainClass,

        [Parameter(Mandatory = $true)]
        [string[]]$MainArgs,

        [Parameter(Mandatory = $true)]
        [int]$Port
    )

    $stdoutPath = Get-RpcDemoStdoutPath -Name $Name
    $stderrPath = Get-RpcDemoStderrPath -Name $Name
    $root = Get-ProjectRoot

    foreach ($path in @($stdoutPath, $stderrPath)) {
        if (Test-Path $path) {
            Remove-Item -LiteralPath $path -Force
        }
    }

    $argumentList = @("-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "-Dsun.stderr.encoding=UTF-8", "-cp", "out", $MainClass) + $MainArgs
    $process = Start-Process -FilePath $JavaPath `
        -ArgumentList $argumentList `
        -WorkingDirectory $root `
        -RedirectStandardOutput $stdoutPath `
        -RedirectStandardError $stderrPath `
        -WindowStyle Hidden `
        -PassThru

    Start-Sleep -Milliseconds 300
    if ($process.HasExited) {
        $details = Get-RpcDemoFailureDetails -Name $Name
        throw "$Name exited immediately with code $($process.ExitCode).`n$details"
    }

    Save-RpcDemoProcessInfo -Name $Name -Process $process -MainClass $MainClass -MainArgs $MainArgs -Port $Port | Out-Null
}

function Stop-RpcDemoProcess {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Name,

        [switch]$Quiet
    )

    $processInfo = Get-RpcDemoProcessInfo -Name $Name
    if ($null -eq $processInfo) {
        return $false
    }

    try {
        $process = Get-Process -Id $processInfo.pid -ErrorAction Stop
        $startTimeUtc = $process.StartTime.ToUniversalTime().ToString("o")
        if ($startTimeUtc -eq $processInfo.startedAtUtc) {
            Stop-Process -Id $process.Id -Force -ErrorAction Stop
            try {
                Wait-Process -Id $process.Id -Timeout 5 -ErrorAction SilentlyContinue
            } catch {
            }
            if (-not $Quiet) {
                Write-Host "已停止 $Name (PID $($process.Id))。" -ForegroundColor Green
            }
        }
    } catch {
        if (-not $Quiet) {
            Write-Host "跳过 $Name，记录的进程已经不在运行。" -ForegroundColor Yellow
        }
    } finally {
        Remove-RpcDemoProcessInfo -Name $Name
    }

    return $true
}

function Ensure-BuildOutput {
    param(
        [switch]$ForceBuild
    )

    $root = Get-ProjectRoot
    $requiredFiles = @(
        (Join-Path $root "out\com\example\rpc\framework\bootstrap\RegistryMain.class"),
        (Join-Path $root "out\com\example\rpc\market\provider\ProviderMain.class"),
        (Join-Path $root "out\com\example\rpc\market\MarketApplicationMain.class"),
        (Join-Path $root "out\com\example\rpc\market\client\MarketClientMain.class"),
        (Join-Path $root "out\com\example\rpc\market\console\MarketConsoleMain.class"),
        (Join-Path $root "out\app-local.properties"),
        (Join-Path $root "out\app-rpc.properties"),
        (Join-Path $root "out\client.properties"),
        (Join-Path $root "out\client-remote.properties"),
        (Join-Path $root "out\provider-node-a.properties"),
        (Join-Path $root "out\provider-node-b.properties"),
        (Join-Path $root "out\registry.properties")
    )

    $needsBuild = $ForceBuild.IsPresent
    if (-not $needsBuild) {
        foreach ($path in $requiredFiles) {
            if (-not (Test-Path $path)) {
                $needsBuild = $true
                break
            }
        }
    }

    if ($needsBuild) {
        & (Join-Path $PSScriptRoot "build.ps1")
    }
}
