# 计划广场冒烟脚本（配合 8088 本地后端）。逐条调用并打印状态码与关键字段。
$ErrorActionPreference = 'Continue'
$base = 'http://localhost:8088'

function Call($method, $path, $token, $obj) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $body = $null
    if ($null -ne $obj) {
        $body = ($obj | ConvertTo-Json -Depth 10)
        $headers['Content-Type'] = 'application/json'
    }
    try {
        $resp = Invoke-WebRequest -Uri "$base$path" -Method $method -Headers $headers -Body $body -UseBasicParsing
        $p = $resp.Content | ConvertFrom-Json
        return [pscustomobject]@{ http = $resp.StatusCode; code = $p.code; message = $p.message; data = $p.data }
    } catch {
        $resp = $_.Exception.Response
        $body2 = ''
        if ($resp) {
            try { $sr = New-Object System.IO.StreamReader($resp.GetResponseStream()); $body2 = $sr.ReadToEnd() } catch {}
        }
        $p = $null
        if ($body2) { try { $p = $body2 | ConvertFrom-Json } catch {} }
        return [pscustomobject]@{
            http    = if ($resp) { [int]$resp.StatusCode } else { -1 }
            code    = if ($p) { $p.code } else { -1 }
            message = if ($p) { $p.message } else { $_.Exception.Message }
            data    = if ($p) { $p.data } else { $null }
        }
    }
}

function Show($title, $res) {
    Write-Host ("[{0}] http={1} code={2} msg={3}" -f $title, $res.http, $res.code, $res.message)
}

$stamp = [DateTimeOffset]::Now.ToUnixTimeSeconds()
$userA = "smoke_plan_a_$stamp"
$userB = "smoke_plan_b_$stamp"
$pwd = "user123"

# 1. 注册用户 A
$reg = Call POST '/api/auth/user/register' $null @{ username = $userA; password = $pwd; confirmPassword = $pwd }
Show "注册用户A" $reg
$tokenA = $reg.data.token
Write-Host "  tokenA=$($tokenA.Substring(0,[Math]::Min(20,$tokenA.Length)))..."

# 2. 注册用户 B（越权验证用）
$regB = Call POST '/api/auth/user/register' $null @{ username = $userB; password = $pwd; confirmPassword = $pwd }
Show "注册用户B" $regB
$tokenB = $regB.data.token

# 3. 管理员登录
$admin = Call POST '/api/auth/admin/login' $null @{ username = 'admin'; password = 'admin123' }
Show "管理员登录" $admin
$tokenAdmin = $admin.data.token

# 合法快照
$snapshot = @{
    version = 1
    mode    = 'cycle'
    length  = 3
    days    = @(
        @{ day = 1; kind = 'training'; templateName = '推日'; color = '#7C5CFF'; actions = @(
            @{ name = '杠铃卧推'; targetSets = 4 },
            @{ name = '上斜哑铃卧推'; targetSets = 3 }) },
        @{ day = 2; kind = 'rest' },
        @{ day = 3; kind = 'training'; templateName = '拉日'; color = '#002FA7'; actions = @(
            @{ name = '引体向上'; targetSets = 3 }) }
    )
}
$planData = $snapshot | ConvertTo-Json -Depth 10

# 4. 用户 A 提交分享
$share = Call POST '/api/plan/share' $tokenA @{
    name        = "三分化推拉腿 冒烟 $stamp"
    description = "适合有一定基础的训练者"
    coverColor  = '#378BFF'
    planData    = $planData
    tagIds      = @(1)
}
Show "提交分享(A)" $share
$planId = $share.data.id
Write-Host "  id=$planId shareCode=$($share.data.shareCode) shareUrl=$($share.data.shareUrl)"

# 5. 未登录可读：标签词表
$tags = Call GET '/api/plan/tag/list' $null $null
Show "未登录-标签列表" $tags
Write-Host "  标签数=$($tags.data.Count) 首项=$($tags.data[0].name)/$($tags.data[0].color)"

# 6. 未登录可读：广场列表（此时状态 0，不应出现在广场）
$page0 = Call GET '/api/plan/square/page?page=1&size=10' $null $null
Show "未登录-广场列表(待审核应不可见)" $page0
Write-Host "  total=$($page0.data.total)"

# 7. 未登录下载 → 401
$dlAnon = Call GET "/api/plan/square/$planId/download" $null $null
Show "未登录-下载(期望401)" $dlAnon

# 8. 管理员审核列表 / 详情
$auditPage = Call GET '/api/admin/plan/audit/page?page=1&size=10' $tokenAdmin $null
Show "管理员-审核列表" $auditPage
$auditDetail = Call GET "/api/admin/plan/audit/$planId" $tokenAdmin $null
Show "管理员-审核详情" $auditDetail
Write-Host "  状态=$($auditDetail.data.status) 天数=$($auditDetail.data.days.Count) planData长度=$($auditDetail.data.planData.Length)"

# 9. 管理员通过
$approve = Call PUT "/api/admin/plan/audit/$planId" $tokenAdmin @{ status = 1 }
Show "管理员-通过" $approve

# 10. 通过后未登录详情（浏览 +1）
$detail1 = Call GET "/api/plan/square/$planId" $null $null
Show "未登录-详情(通过后)" $detail1
Write-Host "  viewCount=$($detail1.data.viewCount) collected=$($detail1.data.collected) 训练日=$($detail1.data.trainingDayCount) 动作数=$($detail1.data.actionCount) 总组数=$($detail1.data.totalSets)"

# 11. 搜索：计划名 / 模板名 / 动作名 / 标签词
foreach ($kw in @('三分化推拉腿', '推日', '引体向上', '增肌')) {
    $r = Call GET "/api/plan/square/page?keyword=$([Uri]::EscapeDataString($kw))" $null $null
    Show "搜索-$kw" $r
    Write-Host "  total=$($r.data.total) 首条id=$($r.data.records[0].id)"
}

# 12. 用户 A 下载（下载 +1）
$dlA = Call POST "/api/plan/square/$planId/download" $tokenA $null
Show "用户A-下载" $dlA
Write-Host "  downloadCount=$($dlA.data.downloadCount) planData长度=$($dlA.data.planData.Length)"

# 13. 用户 A 收藏 + 我的收藏
$col = Call POST "/api/plan/collect/$planId" $tokenA $null
Show "用户A-收藏" $col
$colAgain = Call POST "/api/plan/collect/$planId" $tokenA $null
Show "用户A-重复收藏(幂等)" $colAgain
$colPage = Call GET '/api/plan/collect/page' $tokenA $null
Show "用户A-我的收藏" $colPage
Write-Host "  total=$($colPage.data.total) 首条collectCount=$($colPage.data.records[0].collectCount)"

# 14. 我的分享
$mine = Call GET '/api/plan/mine/page' $tokenA $null
Show "用户A-我的分享" $mine
Write-Host "  total=$($mine.data.total) status=$($mine.data.records[0].status)"

# 15. 用户 B 越权改 A 的计划 → 403
$evil = Call PUT "/api/plan/share/$planId" $tokenB @{ name = '越权'; description = 'x'; coverColor = '#112233' }
Show "用户B-越权修改(期望403)" $evil

# 16. 用户 A 改展示信息 → 回 PENDING
$upd = Call PUT "/api/plan/share/$planId" $tokenA @{
    name        = "三分化推拉腿 修订 $stamp"
    description = "修订后的介绍"
    coverColor  = '#112233'
    tagIds      = @(1)
}
Show "用户A-修改展示(回待审核)" $upd
$mineAfter = Call GET '/api/plan/mine/page' $tokenA $null
Show "用户A-我的分享(改后)" $mineAfter
Write-Host "  status=$($mineAfter.data.records[0].status) rejectReason=$($mineAfter.data.records[0].rejectReason)"

# 17. 管理员驳回（带 rejectDays）
$reject = Call PUT "/api/admin/plan/audit/$planId" $tokenAdmin @{ status = 2; rejectReason = '模板动作安排不合理，请调整'; rejectDays = @(1, 3) }
Show "管理员-驳回(1,3天)" $reject
$mineReject = Call GET '/api/plan/mine/page' $tokenA $null
Show "用户A-我的分享(驳回后)" $mineReject
Write-Host "  status=$($mineReject.data.records[0].status) rejectReason=$($mineReject.data.records[0].rejectReason) rejectDays=$($mineReject.data.records[0].rejectDays -join ',')"

# 18. 用户 A 重新提交 → PENDING
$resub = Call POST "/api/plan/share/$planId/resubmit" $tokenA $null
Show "用户A-重新提交" $resub
$mineResub = Call GET '/api/plan/mine/page' $tokenA $null
Write-Host "  status=$($mineResub.data.records[0].status) rejectReason=$($mineResub.data.records[0].rejectReason)"

# 19. 用户 A 下架
$offline = Call POST "/api/plan/share/$planId/offline" $tokenA $null
Show "用户A-下架" $offline
$detailOffline = Call GET "/api/plan/square/$planId" $null $null
Show "未登录-详情(下架后期望404)" $detailOffline

# 20. 非法快照 → 400
$badCases = @(
    @{ label = '缺字段(无actions)'; json = '{"version":1,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateName":"推日","color":"#7C5CFF"}]}' },
    @{ label = '日号不连续'; json = '{"version":1,"mode":"cycle","length":2,"days":[{"day":1,"kind":"rest"},{"day":3,"kind":"rest"}]}' },
    @{ label = 'cycle 超14天'; json = '{"version":1,"mode":"cycle","length":15,"days":[{"day":1,"kind":"rest"},{"day":2,"kind":"rest"},{"day":3,"kind":"rest"},{"day":4,"kind":"rest"},{"day":5,"kind":"rest"},{"day":6,"kind":"rest"},{"day":7,"kind":"rest"},{"day":8,"kind":"rest"},{"day":9,"kind":"rest"},{"day":10,"kind":"rest"},{"day":11,"kind":"rest"},{"day":12,"kind":"rest"},{"day":13,"kind":"rest"},{"day":14,"kind":"rest"},{"day":15,"kind":"rest"}]}' },
    @{ label = 'targetSets 越界'; json = '{"version":1,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateName":"推日","color":"#7C5CFF","actions":[{"name":"卧推","targetSets":21}]}]}' },
    @{ label = 'training 无动作'; json = '{"version":1,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateName":"推日","color":"#7C5CFF","actions":[]}]}' },
    @{ label = '全 rest'; json = '{"version":1,"mode":"cycle","length":2,"days":[{"day":1,"kind":"rest"},{"day":2,"kind":"rest"}]}' }
)
foreach ($b in $badCases) {
    $r = Call POST '/api/plan/share' $tokenA @{ name = "非法$stamp"; description = 'x'; planData = $b.json }
    Show "非法快照-$($b.label)(期望400)" $r
}

Write-Host "`n=== 冒烟完成，演示计划 id=$planId 用户A=$userA ==="
