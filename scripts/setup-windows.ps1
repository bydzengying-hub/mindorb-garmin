<#
.SYNOPSIS
    MindOrb 心力球 Windows 本地开发环境检查与引导脚本
#>

Write-Host "=== MindOrb (FR255S + Android) 开发环境检测 ===" -ForegroundColor Cyan

$tools = @(
    @{ Name = "Java (JDK 17)"; Cmd = "java"; WingetId = "EclipseAdoptium.Temurin.17.JDK" },
    @{ Name = "VS Code"; Cmd = "code"; WingetId = "Microsoft.VisualStudioCode" },
    @{ Name = "ADB / Android Tools"; Cmd = "adb"; WingetId = "Google.AndroidStudio" }
)

foreach ($t in $tools) {
    $found = Get-Command $t.Cmd -ErrorAction SilentlyContinue
    if ($found) {
        Write-Host "[OK] $($t.Name): $($found.Source)" -ForegroundColor Green
    } else {
        Write-Host "[MISSING] $($t.Name)" -ForegroundColor Yellow
        Write-Host "   推荐安装命令: winget install $($t.WingetId)" -ForegroundColor Gray
    }
}

$ciqPath = Join-Path $env:APPDATA "Garmin\ConnectIQ"
if (Test-Path $ciqPath) {
    Write-Host "[OK] Garmin Connect IQ 目录存在: $ciqPath" -ForegroundColor Green
} else {
    Write-Host "[MISSING] Garmin Connect IQ SDK 未检测到" -ForegroundColor Yellow
    Write-Host "   1. 下载并运行 Connect IQ SDK Manager: https://developer.garmin.com/connect-iq/sdk/" -ForegroundColor Gray
    Write-Host "   2. 登录 Garmin 开发者账号后，下载最新 SDK 并设为 Active" -ForegroundColor Gray
    Write-Host "   3. 在 Devices 页面下载 Forerunner 255S (fr255s)" -ForegroundColor Gray
}

Write-Host ""
Write-Host "=== 下一步侧载指引 ===" -ForegroundColor Cyan
Write-Host "1. VS Code 安装官方 'Monkey C' 插件并打开 watch-garmin\ 目录"
Write-Host "2. Ctrl+Shift+P -> 'Monkey C: Generate a Developer Key' 生成 developer_key.der"
Write-Host "3. Ctrl+Shift+P -> 'Monkey C: Build for Device' 选择 fr255s 生成 MindOrb.prg"
Write-Host "4. 用数据线连上 FR255S，将 MindOrb.prg 复制到手表盘符下的 GARMIN\APPS\ 目录即可免商店运行"
Write-Host "5. 用 Android Studio 打开 phone-android\ 目录并点击 Run 安装到 Android 手机"
