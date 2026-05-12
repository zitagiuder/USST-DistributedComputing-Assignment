param(
    [string]$ServerA = "10.100.164.32",

    [string]$ServerB = "10.100.164.33",

    [string]$RemoteDir = "/root/distributed_2"
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$runtimeDir = Join-Path $root ".runtime\deploy"
$bundleDir = Join-Path $runtimeDir "bundle"
$askpassPath = Join-Path $runtimeDir "askpass.cmd"
$sshOptions = @(
    "-o", "StrictHostKeyChecking=no",
    "-o", "UserKnownHostsFile=NUL",
    "-o", "PreferredAuthentications=password",
    "-o", "PubkeyAuthentication=no"
)

function New-AskPassFile {
    if (-not (Test-Path $runtimeDir)) {
        New-Item -ItemType Directory -Path $runtimeDir -Force | Out-Null
    }
    $password = $env:RPC_DEPLOY_PASSWORD
    if ([string]::IsNullOrWhiteSpace($password)) {
        throw "Set RPC_DEPLOY_PASSWORD before running this script."
    }
    Set-Content -LiteralPath $askpassPath -Encoding ASCII -Value "@echo off`r`necho $password"
}

function Invoke-Ssh {
    param(
        [Parameter(Mandatory = $true)]
        [string]$TargetHost,

        [Parameter(Mandatory = $true)]
        [string]$Command
    )

    $env:SSH_ASKPASS = $askpassPath
    $env:SSH_ASKPASS_REQUIRE = "force"
    $env:DISPLAY = "codex"
    & ssh @sshOptions "root@$TargetHost" $Command
    if ($LASTEXITCODE -ne 0) {
        throw "ssh command failed on $TargetHost with exit code $LASTEXITCODE"
    }
}

function Invoke-Scp {
    param(
        [Parameter(Mandatory = $true)]
        [string]$TargetHost,

        [Parameter(Mandatory = $true)]
        [string]$Source,

        [Parameter(Mandatory = $true)]
        [string]$Destination
    )

    $env:SSH_ASKPASS = $askpassPath
    $env:SSH_ASKPASS_REQUIRE = "force"
    $env:DISPLAY = "codex"
    & scp @sshOptions -r $Source "root@${TargetHost}:$Destination"
    if ($LASTEXITCODE -ne 0) {
        throw "scp failed for $TargetHost with exit code $LASTEXITCODE"
    }
}

function Copy-DirectoryContent {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Source,

        [Parameter(Mandatory = $true)]
        [string]$Destination
    )

    if (-not (Test-Path $Destination)) {
        New-Item -ItemType Directory -Path $Destination -Force | Out-Null
    }
    Copy-Item -Path (Join-Path $Source "*") -Destination $Destination -Recurse -Force
}

function Set-TextUtf8NoBom {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path,

        [Parameter(Mandatory = $true)]
        [string]$Content
    )

    $encoding = New-Object System.Text.UTF8Encoding -ArgumentList $false
    [System.IO.File]::WriteAllText($Path, $Content, $encoding)
}

function Update-RemoteConfig {
    param(
        [Parameter(Mandatory = $true)]
        [string]$Path
    )

    $content = Get-Content -LiteralPath $Path -Raw
    $content = $content.Replace("SERVER_A_IP", $ServerA).Replace("SERVER_B_IP", $ServerB)
    Set-TextUtf8NoBom -Path $Path -Content $content
}

New-AskPassFile

Write-Host "Building project..."
& (Join-Path $PSScriptRoot "build.ps1")
if ($LASTEXITCODE -ne 0) {
    throw "build.ps1 failed with exit code $LASTEXITCODE"
}

foreach ($config in @(
    "out\registry-server-a.properties",
    "out\provider-server-a.properties",
    "out\provider-server-b.properties",
    "out\client-remote.properties"
)) {
    Update-RemoteConfig -Path (Join-Path $root $config)
}

if (Test-Path $bundleDir) {
    Remove-Item -LiteralPath $bundleDir -Recurse -Force
}
New-Item -ItemType Directory -Path $bundleDir -Force | Out-Null

Copy-DirectoryContent -Source (Join-Path $root "out") -Destination (Join-Path $bundleDir "out")
Copy-DirectoryContent -Source (Join-Path $root "scripts") -Destination (Join-Path $bundleDir "scripts")
Copy-Item -LiteralPath (Join-Path $root "README.md") -Destination $bundleDir -Force
Copy-Item -LiteralPath (Join-Path $root "pom.xml") -Destination $bundleDir -Force

foreach ($config in @(
    "out\registry-server-a.properties",
    "out\provider-server-a.properties",
    "out\provider-server-b.properties",
    "out\client-remote.properties"
)) {
    Update-RemoteConfig -Path (Join-Path $bundleDir $config)
}

Write-Host "Preparing remote directories..."
Invoke-Ssh -TargetHost $ServerA -Command "pkill -f '[c]om.example.rpc' || true; pkill -f '[r]emote-start-server' || true; rm -rf '$RemoteDir'; mkdir -p '$RemoteDir'"
Invoke-Ssh -TargetHost $ServerB -Command "pkill -f '[c]om.example.rpc' || true; pkill -f '[r]emote-start-server' || true; rm -rf '$RemoteDir'; mkdir -p '$RemoteDir'"

Write-Host "Uploading bundle to server A..."
Invoke-Scp -TargetHost $ServerA -Source (Join-Path $bundleDir "*") -Destination $RemoteDir
Write-Host "Uploading bundle to server B..."
Invoke-Scp -TargetHost $ServerB -Source (Join-Path $bundleDir "*") -Destination $RemoteDir

Write-Host "Starting Registry and provider node-a on server A..."
Invoke-Ssh -TargetHost $ServerA -Command "cd '$RemoteDir' && chmod +x scripts/remote-start-server-a.sh scripts/remote-stop.sh && scripts/remote-start-server-a.sh"

Write-Host "Starting provider node-b on server B..."
Invoke-Ssh -TargetHost $ServerB -Command "cd '$RemoteDir' && chmod +x scripts/remote-start-server-b.sh scripts/remote-stop.sh && scripts/remote-start-server-b.sh"

Start-Sleep -Seconds 3

Write-Host "Remote process status:"
Invoke-Ssh -TargetHost $ServerA -Command "jps -l | grep '[c]om.example.rpc' || true"
Invoke-Ssh -TargetHost $ServerB -Command "jps -l | grep '[c]om.example.rpc' || true"

Write-Host "Deployment finished."
Write-Host "Run local console with:"
Write-Host ".\scripts\start-rpc-console.ps1 -RpcConfig out\client-remote.properties"
