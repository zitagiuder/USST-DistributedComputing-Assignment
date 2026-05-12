$ErrorActionPreference = "Stop"

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$root = Split-Path -Parent $PSScriptRoot
$outDir = Join-Path $root "out"

function Resolve-JavacCommand {
    if ($env:JAVA_HOME) {
        $javaHomeJavac = Join-Path $env:JAVA_HOME "bin\javac.exe"
        if (Test-Path $javaHomeJavac) {
            return $javaHomeJavac
        }
    }

    $installedJdk = Get-ChildItem -Path "C:\Program Files\Java" -Directory -Filter "jdk*" -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending |
        Select-Object -First 1
    if ($installedJdk) {
        $javacPath = Join-Path $installedJdk.FullName "bin\javac.exe"
        if (Test-Path $javacPath) {
            return $javacPath
        }
    }

    $command = Get-Command javac -ErrorAction Stop
    return $command.Source
}

if (Test-Path $outDir) {
    Remove-Item -Recurse -Force $outDir
}

New-Item -ItemType Directory -Path $outDir | Out-Null

$sources = Get-ChildItem -Path (Join-Path $root "src\main\java") -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$javac = Resolve-JavacCommand
& $javac --release 21 -encoding UTF-8 -d $outDir $sources

Copy-Item -Path (Join-Path $root "src\main\resources\*") -Destination $outDir -Recurse -Force

Write-Host "构建完成，输出目录: $outDir" -ForegroundColor Green
