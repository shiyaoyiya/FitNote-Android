package com.fitnote.app.planshare
import androidx.compose.ui.graphics.graphicsLayer
import com.fitnote.app.ui.components.CompactPullRefreshIndicator
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.UnderlineTextTabs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.fitInkSecondary
import com.fitnote.app.ui.components.fitInkTertiary
import com.fitnote.app.ui.components.fitSoftFill
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState
import com.fitnote.app.community.ShareDeepLink
import kotlinx.coroutines.delay
import com.fitnote.app.ui.components.GlassDropdown
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.NoticeDialog
import com.fitnote.app.ui.components.ReportDialog
import com.fitnote.app.ui.components.ReportIconButton
import com.fitnote.app.ui.components.TransientMessagePill
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.ResetListOnTabEnter
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.TopChromeState
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.colorFromHex
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
fun PlanSquareRoute(
    accountState: AccountUiState,
    onManageSharing: () -> Unit,
    onLogin: () -> Unit,
    embedded: Boolean = false,
    selectedTab: Int = 2,
    onSelectTab: (Int) -> Unit = {},
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop(),
    chromeState: TopChromeState = rememberTopChromeState(),
    tabBar: (@Composable () -> Unit)? = null,
    vm: PlanSquareViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(accountState.serverUrl, accountState.session) {
        vm.bindAccount(accountState.serverUrl, accountState.session)
    }
    LaunchedEffect(vm) { vm.onSquareShown() }
    // 深链 fitnote://share/plan/{code}：切到计划广场后按分享码打开详情，未登录也可查看，导入时再要求登录。
    val pendingLink by ShareDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLink) {
        val link = pendingLink
        if (link != null && link.kind == ShareDeepLink.Kind.PLAN) {
            vm.openDetailByCode(link.code)
            ShareDeepLink.clear(link)
        }
    }
    PlanSquareScreen(
        state = state,
        signedIn = accountState.session is SessionState.Authenticated,
        onManageSharing = onManageSharing,
        onLogin = onLogin,
        onSearch = vm::search,
        onSelectTag = vm::selectTag,
        onRefresh = vm::refresh,
        onLoadMore = vm::loadMore,
        onRetryTags = vm::retryTags,
        onOpenDetail = vm::openDetail,
        onRetryDetail = vm::retryDetail,
        onCloseDetail = vm::closeDetail,
        onRequestImport = vm::requestImport,
        onConfirmImport = vm::confirmImport,
        onCancelImport = vm::cancelImport,
        onDismissImportMessage = vm::clearImportMessage,
        onRequestReport = vm::requestReport,
        onCancelReport = vm::cancelReport,
        onSubmitReport = vm::submitReport,
        onClearReportMessage = vm::clearReportMessage,
        onDismissShareLinkError = vm::clearShareLinkError,
        embedded = embedded,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        header = header,
        contentBackdrop = contentBackdrop,
        chromeState = chromeState,
        tabBar = tabBar
    )
}

@Composable
fun PlanSquareScreen(
    state: PlanSquareUiState,
    signedIn: Boolean,
    onManageSharing: () -> Unit,
    onLogin: () -> Unit,
    onSearch: (String) -> Unit,
    onSelectTag: (Long?) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryTags: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onRetryDetail: () -> Unit,
    onCloseDetail: () -> Unit,
    onRequestImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    // 导入完成提示弹窗「好的」：只关提示本身（不能复用 cancelImport，它清的是 importPreview）
    onDismissImportMessage: () -> Unit,
    onRequestReport: (Long, String) -> Unit = { _, _ -> },
    onCancelReport: () -> Unit = {},
    onSubmitReport: (Int, String) -> Unit = { _, _ -> },
    onClearReportMessage: () -> Unit = {},
    onDismissShareLinkError: () -> Unit = {},
    embedded: Boolean = false,
    selectedTab: Int = 2,
    onSelectTab: (Int) -> Unit = {},
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop(),
    chromeState: TopChromeState = rememberTopChromeState(),
    tabBar: (@Composable () -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    var searchInput by rememberSaveable { mutableStateOf(state.query.keyword) }
    LaunchedEffect(state.query.keyword) { searchInput = state.query.keyword }
    // 记录被点卡片的窗口坐标，V1 液滴从这个卡片的位置吐出来；深链直接打开时为空，回退普通弹窗。
    var detailAnchor by remember { mutableStateOf(Rect.Zero) }
    // 记录被点「举报」按钮的窗口坐标，举报弹层走 V3 液态水滴飞行动效。
    var reportAnchor by remember { mutableStateOf(Rect.Zero) }
    // 详情/导入确认/导入完成弹窗打开时，系统返回键先关弹窗而不是退出页面（与模板广场一致）。
    BackHandler(enabled = state.reportTargetId != null || state.importPreview != null || state.importMessage != null || state.detail != null) {
        when {
            state.reportTargetId != null -> {
                reportAnchor = Rect.Zero
                onCancelReport()
            }
            state.importPreview != null -> onCancelImport()
            state.importMessage != null -> onDismissImportMessage()
            state.detail != null -> {
                detailAnchor = Rect.Zero
                onCloseDetail()
            }
        }
    }
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val headerHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current
    val listState: LazyListState = rememberLazyListState()
    ResetListOnTabEnter(listState)
    // 切换标签 / 搜索词后把列表拉回顶部（与模板广场一致）：避免 LazyColumn 锚定原首个可见项，
    // 把新排到前面的卡片顶进顶栏下方。
    LaunchedEffect(state.query.tagId, state.query.keyword) {
        listState.scrollToItem(0)
    }
    val overscrollEffect = rememberSpringVerticalOverscrollEffect()
    val enterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(enterGate)
    LaunchedEffect(enterGate, state.plans.isNotEmpty()) {
        if (state.plans.isEmpty()) return@LaunchedEffect
        snapshotFlow { enterGate.epoch }.collect {
            withFrameNanos { }
            enterGate.close()
        }
    }

    Box(Modifier.fillMaxSize().testTag("plan-square-screen")) {
        // 滚动内容录进 backdrop：顶栏的渐变模糊与玻璃控件采样的是列表滚到下面的真实内容
        // （与模板广场一致，卡片滑到顶栏下方会被真正模糊折射）。
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            val planPullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
            androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                isRefreshing = state.loading && state.plans.isNotEmpty(),
                onRefresh = onRefresh,
                state = planPullState,
                indicator = {
                    CompactPullRefreshIndicator(
                        state = planPullState,
                        isRefreshing = state.loading && state.plans.isNotEmpty(),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = headerHeight + 8.dp)
                    )
                },
                modifier = Modifier.fillMaxSize(),
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().graphicsLayer { val f = if (state.loading && state.plans.isNotEmpty()) 1f else planPullState.distanceFraction.coerceIn(0f, 1f); translationY = f * 54.dp.toPx() }.testTag("plan-square-list"),
                contentPadding = PaddingValues(
                    start = 14.dp, end = 14.dp,
                    top = headerHeight + 8.dp,
                    bottom = bottomInset + 86.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when {
                    state.loading && state.plans.isEmpty() -> item("plan-loading") {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(if (state.isSearching) "正在搜索计划…" else "正在加载计划广场…")
                        }
                    }

                    state.plans.isEmpty() && state.loadError == null -> item("plan-empty") {
                        com.fitnote.app.ui.components.EmptyStateView(
                            glyph = "计",
                            title = if (state.isSearching || state.query.tagId != null) "没有找到匹配的计划" else "计划广场暂无已上架计划",
                            description = if (signedIn) "可尝试更短的关键词，或下拉刷新。" else "登录后可以发布和收藏计划，下拉可刷新。",
                            actionLabel = if (signedIn) "刷新" else "去登录",
                            onAction = if (signedIn) onRefresh else onLogin,
                            testTag = "plan-empty",
                        )
                    }

                    else -> itemsIndexed(state.plans, key = { _, plan -> plan.id }) { index, plan ->
                        val playEnter = remember(enterGate, plan.id) { enterGate.takeForComposition() }
                        StaggerEnterItem(play = playEnter, staggerIndex = index, enterGate = enterGate) {
                            PlanSquareCard(
                                plan = plan,
                                onReport = { bounds ->
                                    reportAnchor = bounds
                                    if (signedIn) onRequestReport(plan.id, plan.name) else onLogin()
                                },
                                onClick = { bounds ->
                                    detailAnchor = bounds
                                    onOpenDetail(plan.id)
                                }
                            )
                        }
                    }
                }

                state.loadError?.let { error ->
                    if (state.fromCache) {
                        item("plan-cache-banner") {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("当前显示离线缓存，不是实时计划", fontWeight = FontWeight.SemiBold)
                                Text(error, color = colors.onSurfaceVariant)
                                LiquidGlassButton("重试刷新", onClick = onRefresh, compact = true)
                            }
                        }
                    } else if (state.plans.isEmpty()) {
                        item("plan-error-banner") {
                            Column(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("计划广场加载失败", fontWeight = FontWeight.SemiBold)
                                Text(error, color = colors.onSurfaceVariant)
                                LiquidGlassButton("重试", onClick = onRefresh, compact = true)
                            }
                        }
                    }
                }

                if (state.loadMoreError != null) {
                    item("plan-more-error") {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(state.loadMoreError, Modifier.weight(1f), color = colors.onSurfaceVariant)
                            LiquidGlassButton("重试", onClick = onLoadMore, compact = true)
                        }
                    }
                } else if (state.loadingMore) {
                    item("plan-more-loading") {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.heightIn(min = 22.dp, max = 22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("正在加载更多计划…")
                        }
                    }
                } else if (state.hasMore) {
                    item("plan-more") {
                        LiquidGlassButton("加载更多", onClick = onLoadMore, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            }
        }

        // 顶栏背后的渐变模糊层：从屏幕最顶端（含状态栏）向下渐清晰。
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (dark) 0.78f else 0.58f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerHeight + 34.dp)
        )

        // 顶部悬浮栏：全局标题栏（内嵌时）+ 分段标签 + 标签下拉/我的分享 + 搜索框。
        // 与模板广场一样固定悬浮在状态栏下方，不随列表滚走，也不会被状态栏/挖孔遮挡。
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                if (embedded) header()
                if (embedded && tabBar != null) {
                    tabBar()
                } else {
                    UnderlineTextTabs(
                        options = listOf("本地模板", "模板广场", "计划广场"),
                        selectedIndex = selectedTab,
                        onSelect = onSelectTab,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
                // 顶部唯一功能行：标签下拉 | 搜索框 | 我的分享（三者同一行，与模板广场「标签下拉 + 搜索框」同高 44dp）。
                // 标签下拉固定宽度（长标签名在胶囊内省略），搜索框吃掉剩余宽度，「我的分享」按内容定宽；
                // 窄屏 / 长标签下都不溢出、不换行。
                val shareSource = rememberContainerSource("plan-sharing", ContainerSourceShape.Capsule)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassDropdown(
                        label = "标签：",
                        selectedLabel = state.tags.firstOrNull { it.id == state.query.tagId }?.name
                            ?: "全部",
                        selectedValue = state.query.tagId?.toString() ?: "all",
                        options = buildList {
                            add(GlassDropdownOption("all", "全部", testTag = "plan-tag-all"))
                            state.tags.forEach {
                                add(GlassDropdownOption(it.id.toString(), it.name, testTag = "plan-tag-${it.id}"))
                            }
                        },
                        onSelect = { value ->
                            onSelectTag(value.takeIf { it != "all" }?.toLongOrNull())
                        },
                        modifier = Modifier.width(112.dp).testTag("plan-tag-dropdown"),
                        menuTestTag = "plan-tag-menu",
                        triggerHeight = 44.dp
                    )
                    GlassSearchField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        placeholder = "搜索计划名称",
                        onSearch = {
                            focusManager.clearFocus()
                            onSearch(searchInput)
                        },
                        showClear = searchInput.isNotEmpty(),
                        onClear = {
                            searchInput = ""
                            focusManager.clearFocus()
                            onSearch("")
                        },
                        modifier = Modifier.weight(1f),
                        inputModifier = Modifier.testTag("plan-search-input"),
                        clearTestTag = "plan-search-clear",
                        height = 44.dp
                    )
                    LiquidGlassButton(
                        text = "我的分享",
                        onClick = {
                            shareSource.record()
                            onManageSharing()
                        },
                        compact = true,
                        modifier = Modifier
                            .height(44.dp)
                            .containerSource(shareSource)
                            .testTag("plan-manage-sharing")
                    )
                }
                if (state.tagsError != null) {
                    Text(
                        state.tagsError,
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        state.reportMessage?.let { message ->
            TransientMessagePill(
                message = message,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 78.dp)
                    .testTag("plan-report-message")
            )
        }

        // GlassDialogHost 只承载一个模态弹窗：优先级 举报 > 导入确认 > 导入完成提示 > 链接错误 > 计划详情。
        // 前一层关掉后，计划详情弹窗会重新进入组合并重新注册，形成 详情 → 确认 → 完成 → 详情 的回退链。
        val importPreview = state.importPreview
        val importMessage = state.importMessage
        when {
            state.reportTargetId != null -> ReportDialog(
                targetName = state.reportTargetName,
                submitting = state.reportSubmitting,
                error = state.reportError,
                onDismiss = {
                    reportAnchor = Rect.Zero
                    onCancelReport()
                },
                onSubmit = onSubmitReport,
                testTag = "plan-report-dialog",
                sourceBounds = reportAnchor
            )

            importPreview != null -> PlanImportDialog(
                state = state,
                onConfirm = onConfirmImport,
                onCancel = onCancelImport
            )

            importMessage != null -> PlanImportMessageDialog(
                message = importMessage,
                onDismiss = onDismissImportMessage
            )

            state.detail == null && state.shareLinkError != null -> NoticeDialog(
                title = "无法打开分享",
                message = state.shareLinkError,
                onDismiss = onDismissShareLinkError,
                testTag = "plan-share-link-error"
            )

            else -> state.detail?.let { detail ->
                PlanDetailDialog(
                    detail = detail,
                    sourceBounds = detailAnchor,
                    importing = state.importing,
                    importError = state.importError,
                    signedIn = signedIn,
                    onClose = {
                        detailAnchor = Rect.Zero
                        onCloseDetail()
                    },
                    onRetry = onRetryDetail,
                    onLogin = onLogin,
                    onRequestImport = onRequestImport
                )
            }
        }
    }
    LaunchedEffect(state.reportMessage) {
        if (state.reportMessage != null) {
            delay(2400)
            onClearReportMessage()
        }
    }
}

@Composable
private fun PlanSquareCard(plan: PlanSummary, onReport: (Rect) -> Unit, onClick: (Rect) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    GlassPanel(onClick = { onClick(cardCoords?.boundsInWindow() ?: Rect.Zero) }, modifier = Modifier.fillMaxWidth().onGloballyPositioned { cardCoords = it }.testTag("plan-square-item-${plan.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(colorFromHex(plan.coverColor, Color(0xFF378BFF)))
            )
            Spacer(Modifier.width(8.dp))
            FitMarqueeText(
                text = plan.name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(fitSoftFill(), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(plan.modeLabel, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = fitInkSecondary())
            }
            Spacer(Modifier.width(2.dp))
            ReportIconButton(
                onReport = onReport,
                testTag = "plan-report-${plan.id}"
            )
        }
        if (plan.description.isNotBlank()) {
            Text(
                plan.description,
                fontSize = 14.sp,
                color = fitInkSecondary(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(plan.authorLabel, fontSize = 13.sp, color = fitInkSecondary())
        PlanStrip(plan.dayStrip)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("动作 ${plan.actionCount} · 组数 ${plan.totalSets}", fontSize = 13.sp, color = fitInkSecondary())
            Spacer(Modifier.weight(1f))
            Text("下载 ${plan.downloadCount}", fontSize = 12.sp, color = fitInkTertiary())
        }
    }
}

@Composable
fun PlanStrip(
    strip: List<PlanStripDay>,
    highlightDays: Set<Int> = emptySet(),
    modifier: Modifier = Modifier,
    barHeight: Dp = 10.dp
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        strip.forEach { day ->
            val highlighted = day.day in highlightDays
            val color = if (day.kind == SnapshotDay.KIND_TRAINING) {
                colorFromHex(day.color ?: "", Color(0xFF378BFF))
            } else Color(0xFF8A8F98)
            Box(
                Modifier
                    .weight(1f)
                    .height(barHeight)
                    .background(color, RoundedCornerShape(3.dp))
                    .then(
                        if (highlighted) {
                            Modifier.border(1.dp, Color(0xFFE56388), RoundedCornerShape(3.dp))
                        } else Modifier
                    )
            )
        }
    }
}



