param(
    [int]$Port = 18765,
    [string]$Token = "mindorb-local-token"
)

$baseUrl = "http://127.0.0.1:$Port/api/v1"
$headers = @{
    "X-MindOrb-Token" = $Token
    "Content-Type"    = "application/json; charset=utf-8"
}

Write-Host "提示: 若手机已连 USB，可先运行: adb forward tcp:$Port tcp:$Port" -ForegroundColor Cyan

Write-Host "`n1) 测试 POST /telemetry ..." -ForegroundColor Yellow
$telemetryBody = @{
    bb        = 74
    stressAvg = 28
    stressMax = 42
    hr        = 69
    ts        = [int][double]::Parse((Get-Date -UFormat %s))
} | ConvertTo-Json
$res1 = Invoke-RestMethod -Uri "$baseUrl/telemetry" -Method Post -Headers $headers -Body $telemetryBody
$res1 | ConvertTo-Json -Depth 5

Write-Host "`n2) 测试 GET /status ..." -ForegroundColor Yellow
$res2 = Invoke-RestMethod -Uri "$baseUrl/status" -Method Get -Headers $headers
$res2 | ConvertTo-Json -Depth 5

Write-Host "`n3) 测试 POST /record/toggle (tag=flow) ..." -ForegroundColor Yellow
$tagBody = @{
    action = "tag"
    mode   = "flow"
    bb     = 74
    stress = 28
    hr     = 69
} | ConvertTo-Json
$res3 = Invoke-RestMethod -Uri "$baseUrl/record/toggle" -Method Post -Headers $headers -Body $tagBody
$res3 | ConvertTo-Json -Depth 5
