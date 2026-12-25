# 补充冒烟：登录态详情 collected、收藏计数、标签词搜索、越权/审核状态边界、auditor 隐式授权、未登录 401
# 配合 8088 本地后端；用 pwsh 7 运行（powershell.exe 5.1 读取中文会乱码）。
$ErrorActionPreference = 'Continue'
$base = 'http://localhost:8088'

function Call($method, $path, $token, $obj) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $body = $null
    if ($null -ne $obj) { $body = ($obj | ConvertTo-Json -Depth 10); $headers['Content-Type'] = 'application/json' }
    try {
        $resp = Invoke-WebRequest -Uri "$base$path" -Method $method -Headers $headers -Body $body -UseBasicParsing
        $p = $resp.Content | ConvertFrom-Json
        return [pscustomobject]@{ http = $resp.StatusCode; code = $p.code; message = $p.message; data = $p.data }
    } catch {
        $resp = $_.Exception.Response
        $p = $null
        if ($resp) { try { $sr = New-Object System.IO.StreamReader($resp.GetResponseStream()); $p = $sr.ReadToEnd() | ConvertFrom-Json } catch {} }
        return [pscustomobject]@{
            http    = if ($resp) { [int]$resp.StatusCode } else { -1 }
            code    = if ($p) { $p.code } else { -1 }
            message = if ($p) { $p.message } else { $_.Exception.Message }
            data    = if ($p) { $p.data } else { $null }
        }
    }
}

$stamp = [DateTimeOffset]::Now.ToUnixTimeSeconds()
$userC = "smoke_plan_c_$stamp"
$reg = Call POST '/api/auth/user/register' $null @{ username = $userC; password = 'user123'; confirmPassword = 'user123' }
$tokenC = $reg.data.token
Write-Host "[注册用户C] code=$($reg.code)"

$snapshot = '{"version":1,"mode":"weekly","length":7,"days":[' +
  '{"day":1,"kind":"training","templateName":"胸日","color":"#d44848","actions":[{"name":"哑铃飞鸟","targetSets":3}]},' +
  '{"day":2,"kind":"rest"},{"day":3,"kind":"training","templateName":"背日","color":"#002fa7","actions":[{"name":"高位下拉","targetSets":3}]},' +
  '{"day":4,"kind":"rest"},{"day":5,"kind":"training","templateName":"腿日","color":"#4DB6AC","actions":[{"name":"深蹲","targetSets":4}]},' +
  '{"day":6,"kind":"rest"},{"day":7,"kind":"rest"}]}'

$share = Call POST '/api/plan/share' $tokenC @{ name = "周计划补充 $stamp"; description = '周计划'; planData = $snapshot; tagIds = @(2) }
$planId = $share.data.id
Write-Host "[用户C-提交] code=$($share.code) id=$planId"

$admin = Call POST '/api/auth/admin/login' $null @{ username = 'admin'; password = 'admin123' }
$tokenAdmin = $admin.data.token
$approve = Call PUT "/api/admin/plan/audit/$planId" $tokenAdmin @{ status = 1 }
Write-Host "[管理员通过] code=$($approve.code)"

$d1 = Call GET "/api/plan/square/$planId" $null $null
Write-Host "[未登录详情] code=$($d1.code) view=$($d1.data.viewCount) collected=$($d1.data.collected) 训练日=$($d1.data.trainingDayCount) 模板数=$($d1.data.templateCount) 动作=$($d1.data.actionCount) 总组数=$($d1.data.totalSets)"

$col = Call POST "/api/plan/collect/$planId" $tokenC $null
Write-Host "[用户C-收藏] code=$($col.code)"
$d2 = Call GET "/api/plan/square/$planId" $tokenC $null
Write-Host "[登录态详情] code=$($d2.code) collected=$($d2.data.collected) collectCount=$($d2.data.collectCount)"
$colPage = Call GET '/api/plan/collect/page' $tokenC $null
Write-Host "[我的收藏] total=$($colPage.data.total)"

$kw = [Uri]::EscapeDataString('减脂')
$tagSearch = Call GET "/api/plan/square/page?keyword=$kw" $null $null
Write-Host "[搜索-减脂(标签2)] total=$($tagSearch.data.total) 首条id=$($tagSearch.data.records[0].id)"

$again = Call PUT "/api/admin/plan/audit/$planId" $tokenAdmin @{ status = 2; rejectReason = 'x' }
Write-Host "[重复审核已通过计划 期望400] code=$($again.code) msg=$($again.message)"

$badDays = Call PUT "/api/admin/plan/audit/$planId" $tokenAdmin @{ status = 2; rejectReason = 'x'; rejectDays = @(99) }
Write-Host "[驳回日号越界 期望400] code=$($badDays.code) msg=$($badDays.message)"

$aud = Call POST '/api/auth/admin/login' $null @{ username = 'auditor'; password = 'auditor123' }
$tokenAud = $aud.data.token
$audPage = Call GET '/api/admin/plan/audit/page' $tokenAud $null
Write-Host "[auditor 访问计划审核列表] code=$($audPage.code) total=$($audPage.data.total)"

$anonAudit = Call GET '/api/admin/plan/audit/page' $null $null
Write-Host "[未登录访问审核列表 期望401] http=$($anonAudit.http) code=$($anonAudit.code)"

Write-Host "`n=== 补充冒烟完成，计划 id=$planId 用户C=$userC ==="
