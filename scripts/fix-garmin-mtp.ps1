<#
.SYNOPSIS
    备份 WPD 注册表项并仅移除 LowerFilters 中的 360devm，解决 Garmin FR255S MTP Code 10 问题
#>

$isAdmin = ([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if (-not $isAdmin) {
    Write-Host "请以管理员身份运行此脚本（需点击 UAC 弹窗中的“是”）。" -ForegroundColor Red
    exit 1
}

$regPath = 'HKLM:\SYSTEM\CurrentControlSet\Control\Class\{eec5ad98-8080-425f-922a-dabf3de3f69a}'
$regNative = 'HKEY_LOCAL_MACHINE\SYSTEM\CurrentControlSet\Control\Class\{eec5ad98-8080-425f-922a-dabf3de3f69a}'
$backupPath = 'c:\Antigravity\project\energy meter\scripts\wpd-class-backup.reg'

Write-Host "1) 正在备份 WPD 类注册表项到: $backupPath" -ForegroundColor Cyan
reg.exe export "$regNative" "$backupPath" /y
if ($LASTEXITCODE -ne 0) {
    Write-Host "备份失败，已中止修改（未改动任何注册表项）。" -ForegroundColor Red
    exit 1
}

Write-Host "`n2) 修改前状态:" -ForegroundColor Yellow
$before = Get-ItemProperty $regPath
Write-Host ("   UpperFilters: " + ($before.UpperFilters -join ', '))
Write-Host ("   LowerFilters: " + ($before.LowerFilters -join ', '))

try {
    $currentLower = @($before.LowerFilters) | Where-Object { $_ -and $_ -ne '360devm' }
    if ($null -eq $before.LowerFilters) {
        Write-Host "`n未检测到 LowerFilters，无需修改。" -ForegroundColor Green
    } elseif ($currentLower.Count -eq 0) {
        Remove-ItemProperty -Path $regPath -Name 'LowerFilters' -ErrorAction Stop
        Write-Host "`n已移除 LowerFilters 中的 360devm（该项已清空）。" -ForegroundColor Green
    } else {
        Set-ItemProperty -Path $regPath -Name 'LowerFilters' -Value ([string[]]$currentLower) -Type MultiString -ErrorAction Stop
        Write-Host "`n已移除 LowerFilters 中的 360devm，保留其余项: $($currentLower -join ', ')" -ForegroundColor Green
    }
} catch {
    Write-Host "`n[修改被拦截] 错误信息: $_" -ForegroundColor Red
    Write-Host "如果提示拒绝访问，请先右键右下角 360 托盘图标暂时退出 360（或关闭 360 自我保护），再重新运行此脚本。" -ForegroundColor Yellow
    exit 1
}

Write-Host "`n3) 修改后状态:" -ForegroundColor Yellow
$after = Get-ItemProperty $regPath
Write-Host ("   UpperFilters: " + ($after.UpperFilters -join ', '))
Write-Host ("   LowerFilters: " + ($after.LowerFilters -join ', '))

Write-Host ""
$ans = Read-Host "是否现在重启电脑以使驱动生效？输入 Y 回车立即重启，其他键退出稍后手动重启"
if ($ans -eq 'Y' -or $ans -eq 'y') {
    Restart-Computer -Force
} else {
    Write-Host "未自动重启。请手动重启电脑后再插上 Forerunner 255S。" -ForegroundColor Cyan
}
