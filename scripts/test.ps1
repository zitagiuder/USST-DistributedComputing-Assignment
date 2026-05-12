$ErrorActionPreference = "Stop"

. (Join-Path $PSScriptRoot "rpc-demo-common.ps1")

[Console]::InputEncoding = [System.Text.Encoding]::UTF8
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$root = Split-Path -Parent $PSScriptRoot
$outTestDir = Join-Path $root "out-test"
$testSourceRoot = Join-Path $root "src\test\java"
$testResourcesRoot = Join-Path $root "src\test\resources"

Write-Host "== 自动化测试 ==" -ForegroundColor Cyan
Write-Host "[1/3] 编译主代码..." -ForegroundColor Cyan
& (Join-Path $PSScriptRoot "build.ps1")
if ($LASTEXITCODE -ne 0) {
    throw "主代码编译失败，退出码 $LASTEXITCODE"
}

if (-not (Test-Path $testSourceRoot)) {
    throw "未找到测试源码目录: $testSourceRoot"
}

$sources = Get-ChildItem -Path $testSourceRoot -Recurse -Filter *.java | ForEach-Object { $_.FullName }
if ($sources.Count -eq 0) {
    throw "测试源码目录中没有 Java 测试文件: $testSourceRoot"
}

if (Test-Path $outTestDir) {
    Remove-Item -Recurse -Force $outTestDir
}
New-Item -ItemType Directory -Path $outTestDir | Out-Null

Write-Host "[2/3] 编译测试代码..." -ForegroundColor Cyan
$java = Resolve-JavaCommand
$javaBinDir = Split-Path -Parent $java
$javac = Join-Path $javaBinDir "javac.exe"
if (-not (Test-Path $javac)) {
    $command = Get-Command javac -ErrorAction Stop
    $javac = $command.Source
}

& $javac --release 21 -encoding UTF-8 -cp (Join-Path $root "out") -d $outTestDir $sources
if ($LASTEXITCODE -ne 0) {
    throw "测试代码编译失败，退出码 $LASTEXITCODE"
}

if (Test-Path $testResourcesRoot) {
    Copy-Item -Path (Join-Path $testResourcesRoot "*") -Destination $outTestDir -Recurse -Force
}

Write-Host "[3/3] 运行测试用例..." -ForegroundColor Cyan
& $java "-Dfile.encoding=UTF-8" "-Dsun.stdout.encoding=UTF-8" "-Dsun.stderr.encoding=UTF-8" -ea -cp ((Join-Path $root "out") + ";" + $outTestDir) com.example.rpc.tests.FrameworkTestMain
if ($LASTEXITCODE -ne 0) {
    throw "自动化测试失败，退出码 $LASTEXITCODE"
}
