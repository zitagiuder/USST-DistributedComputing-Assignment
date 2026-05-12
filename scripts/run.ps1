param(
    [Parameter(Mandatory = $true, Position = 0)]
    [string]$MainClass,

    [Parameter(Position = 1)]
    [string]$ClassPath = "out",

    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$RemainingArgs
)

$ErrorActionPreference = "Stop"

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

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

$java = Resolve-JavaCommand
& $java "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" "-Dsun.stderr.encoding=UTF-8" -cp $ClassPath $MainClass @RemainingArgs
