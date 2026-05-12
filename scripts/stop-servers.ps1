param(
    [string]$ServerA = "10.100.164.32",

    [string]$ServerB = "10.100.164.33",

    [ValidateSet("registry", "provider-node-a", "provider-node-b")]
    [string[]]$Components
)

$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$runtimeDir = Join-Path $root ".runtime\deploy"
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

function Invoke-RemoteStop {
    param(
        [Parameter(Mandatory = $true)]
        [string]$TargetHost,

        [string[]]$Names
    )

    if (-not $Names -or $Names.Count -eq 0) {
        return
    }

    $componentArgs = $Names -join " "
    $remoteCommand = @(
        'cd /root/distributed_2 2>/dev/null || exit 0',
        "for name in $componentArgs; do",
        'pidfile="${name}.pid"',
        'if [ -f "$pidfile" ]; then',
        'pid="$(tr -d ''[:space:]'' < "$pidfile")',
        'if [ -n "$pid" ] && kill -0 "$pid" 2>/dev/null; then',
        'kill "$pid" 2>/dev/null || true',
        'sleep 1',
        'if kill -0 "$pid" 2>/dev/null; then kill -9 "$pid" 2>/dev/null || true; fi',
        'echo "stopped ${name} pid=${pid}"',
        'else',
        'echo "skip ${name}: process not running"',
        'fi',
        'rm -f "$pidfile"',
        'fi',
        'case "$name" in',
        'registry) pattern="[c]om.example.rpc.framework.bootstrap.RegistryMain.*registry-server-a.properties" ;;',
        'provider-node-a) pattern="[c]om.example.rpc.market.provider.ProviderMain.*provider-server-a.properties" ;;',
        'provider-node-b) pattern="[c]om.example.rpc.market.provider.ProviderMain.*provider-server-b.properties" ;;',
        '*) pattern="" ;;',
        'esac',
        'if [ -n "$pattern" ]; then pkill -f "$pattern" || true; fi',
        'done',
        'ps -ef | grep ''[c]om.example.rpc'' || true'
    ) -join "`n"
    Invoke-Ssh -TargetHost $TargetHost -Command $remoteCommand
}

New-AskPassFile

$targets = if ($Components -and $Components.Count -gt 0) {
    $Components
} else {
    @("registry", "provider-node-a", "provider-node-b")
}

$serverAComponents = @()
$serverBComponents = @()
foreach ($component in $targets) {
    switch ($component) {
        "registry" { $serverAComponents += $component }
        "provider-node-a" { $serverAComponents += $component }
        "provider-node-b" { $serverBComponents += $component }
    }
}

Invoke-RemoteStop -TargetHost $ServerA -Names $serverAComponents
Invoke-RemoteStop -TargetHost $ServerB -Names $serverBComponents

Write-Host "Remote RPC processes stopped."
