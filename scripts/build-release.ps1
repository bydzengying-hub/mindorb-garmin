param(
    [string]$Version = "0.3.1",
    [string]$OrbWatchVersion = "0.2.0",
    [string]$NavWatchVersion = "0.1.0",
    [string]$Repo = "bydzengying-hub/mindorb-garmin",
    [switch]$PublishGitHub
)

$ErrorActionPreference = 'Stop'
$root = 'c:\Antigravity\project\energy meter'
$javaExe = Get-ChildItem 'C:\Users\H1\Tools\jdk-17' -Recurse -Filter 'java.exe' | Select-Object -First 1 -ExpandProperty FullName
$env:JAVA_HOME = Split-Path (Split-Path $javaExe -Parent) -Parent
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$env:PATH = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:PATH"

$sdkRoot = (Get-Content (Join-Path $env:APPDATA 'Garmin\ConnectIQ\current-sdk.cfg') -Raw).Trim()
$monkeyc = Join-Path $sdkRoot 'bin\monkeyc.bat'

$stageDir = Join-Path $env:TEMP "mindorb-release-v$Version"
if (Test-Path $stageDir) { Remove-Item -Recurse -Force $stageDir }
New-Item -ItemType Directory -Force -Path $stageDir | Out-Null

# 1. MindOrb Watch (PRG + IQ)
$orbDir = Join-Path $root 'watch-garmin'
$orbBin = Join-Path $orbDir 'bin'
New-Item -ItemType Directory -Force -Path $orbBin | Out-Null
$orbPrg = Join-Path $orbBin 'MindOrb.prg'
$orbIq = Join-Path $orbBin "MindOrb-v$OrbWatchVersion.iq"

Write-Host "1) Building MindOrb Watch (.prg + .iq)..." -ForegroundColor Cyan
& $monkeyc -d fr255s -f (Join-Path $orbDir 'monkey.jungle') -o $orbPrg -y (Join-Path $orbDir 'developer_key.der') -w -l 3
if ($LASTEXITCODE -ne 0) { throw "MindOrb.prg build failed ($LASTEXITCODE)" }
& $monkeyc -e -r -f (Join-Path $orbDir 'monkey.jungle') -o $orbIq -y (Join-Path $orbDir 'developer_key.der') -w -l 3
if ($LASTEXITCODE -ne 0) { throw "MindOrb.iq export failed ($LASTEXITCODE)" }

# 2. MindNav Watch (PRG + IQ)
$navDir = Join-Path $root 'watch-nav'
$navBin = Join-Path $navDir 'bin'
New-Item -ItemType Directory -Force -Path $navBin | Out-Null
$navPrg = Join-Path $navBin 'MindNav.prg'
$navIq = Join-Path $navBin "MindNav-v$NavWatchVersion.iq"

Write-Host "`n2) Building MindNav Watch (.prg + .iq)..." -ForegroundColor Cyan
& $monkeyc -d fr255s -f (Join-Path $navDir 'monkey.jungle') -o $navPrg -y (Join-Path $navDir 'developer_key.der') -w -l 3
if ($LASTEXITCODE -ne 0) { throw "MindNav.prg build failed ($LASTEXITCODE)" }
& $monkeyc -e -r -f (Join-Path $navDir 'monkey.jungle') -o $navIq -y (Join-Path $navDir 'developer_key.der') -w -l 3
if ($LASTEXITCODE -ne 0) { throw "MindNav.iq export failed ($LASTEXITCODE)" }

# 3. Android APK
Write-Host "`n3) Building Android APK..." -ForegroundColor Cyan
Push-Location (Join-Path $root 'phone-android')
try {
    .\gradlew.bat assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "gradlew assembleDebug failed ($LASTEXITCODE)" }
} finally {
    Pop-Location
}

$apkSrc = Join-Path $root 'phone-android\app\build\outputs\apk\debug\app-debug.apk'

$artifacts = @(
    @{ Src = $apkSrc; Dst = Join-Path $stageDir "MindOrb-v$Version.apk" },
    @{ Src = $orbPrg; Dst = Join-Path $stageDir "MindOrb-v$OrbWatchVersion-fr255s.prg" },
    @{ Src = $orbIq;  Dst = Join-Path $stageDir "MindOrb-v$OrbWatchVersion.iq" },
    @{ Src = $navPrg; Dst = Join-Path $stageDir "MindNav-v$NavWatchVersion-fr255s.prg" },
    @{ Src = $navIq;  Dst = Join-Path $stageDir "MindNav-v$NavWatchVersion.iq" }
)
foreach ($a in $artifacts) {
    Copy-Item $a.Src $a.Dst -Force
}

Write-Host "`n=== Release Artifacts Staged ===" -ForegroundColor Green
Get-ChildItem $stageDir | Select-Object Name, Length

if ($PublishGitHub) {
    $tag = "v$Version"
    $files = @($artifacts | ForEach-Object { $_.Dst })
    Write-Host "`n4) Publishing GitHub Release $tag to $Repo ..." -ForegroundColor Cyan
    & gh release create $tag @files --repo $Repo --title "MindOrb v$Version + MindNav v$NavWatchVersion" --notes "自动构建发布：Android APK + Garmin FR255S (.prg / .iq) 安装包。"
    if ($LASTEXITCODE -ne 0) { throw "gh release create failed ($LASTEXITCODE)" }
    Write-Host "Published: https://github.com/$Repo/releases/tag/$tag" -ForegroundColor Green
}
