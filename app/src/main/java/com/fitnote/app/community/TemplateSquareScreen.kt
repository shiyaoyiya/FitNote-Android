package com.fitnote.app.community
import androidx.compose.ui.graphics.graphicsLayer
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import com.fitnote.app.ui.components.CompactPullRefreshIndicator
import com.fitnote.app.ui.components.GlassBackButton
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.fitInkSecondary
import com.fitnote.app.ui.components.fitInkTertiary
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.colorFromHex
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassMorphDialog
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDropdown
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.NoticeDialog
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ReportDialog
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ReportMenuButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.TransientMessagePill
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import androidx.compose.ui.platform.LocalFocusManager
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ResetListOnTabEnter
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.TopChromeState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

@Composable
fun TemplateSquareRoute(
    accountState: AccountUiState,
    onBack: () -> Unit,
    onManageSharing: () -> Unit,
    onLogin: () -> Unit,
    embedded: Boolean = false,
    selectedTab: Int = 1,
    onSelectTab: (Int) -> Unit = {},
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop(),
    chromeState: TopChromeState = rememberTopChromeState(),
    tabBar: (@Composable () -> Unit)? = null,
    vm: TemplateSquareViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sourceServer by vm.sourceServer.collectAsStateWithLifecycle()
    LaunchedEffect(accountState.serverUrl, accountState.session) {
        vm.bindAccount(accountState.serverUrl, accountState.session)
    }
    LaunchedEffect(vm) { vm.onSquareShown() }
    // 深链 fitnote://share/template/{code}：切到模板广场后按分享码打开详情，未登录也可查看，导入时再要求登录。
    val pendingLink by ShareDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLink) {
        val link = pendingLink
        if (link != null && link.kind == ShareDeepLink.Kind.TEMPLATE) {
            vm.openDetailByCode(link.code)
            ShareDeepLink.clear(link)
        }
    }
    TemplateSquareScreen(
        state = state,
        sourceServer = sourceServer,
        signedIn = accountState.session is SessionState.Authenticated,
        onBack = onBack,
        onManageSharing = onManageSharing,
        onSearch = vm::search,
        onSelectTag = vm::selectTag,
        onRefresh = vm::refresh,
        onLoadMore = vm::loadMore,
        onRetryTags = vm::retryTags,
        onOpenDetail = vm::openDetail,
        onRetryDetail = vm::retryDetail,
        onCloseDetail = vm::closeDetail,
        onLogin = onLogin,
        onRequestImport = vm::requestImport,
        onConfirmImport = vm::confirmImport,
        onCancelImport = vm::cancelImport,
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
fun TemplateSquareScreen(
    state: TemplateSquareUiState,
    sourceServer: String,
    signedIn: Boolean,
    onBack: () -> Unit,
    onManageSharing: () -> Unit,
    onSearch: (String) -> Unit,
    onSelectTag: (Long?) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onRetryTags: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onRetryDetail: () -> Unit,
    onCloseDetail: () -> Unit,
    onLogin: () -> Unit,
    onRequestImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelImport: () -> Unit,
    onRequestReport: (Long, String) -> Unit = { _, _ -> },
    onCancelReport: () -> Unit = {},
    onSubmitReport: (Int, String) -> Unit = { _, _ -> },
    onClearReportMessage: () -> Unit = {},
    onDismissShareLinkError: () -> Unit = {},
    embedded: Boolean = false,
    selectedTab: Int = 1,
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
    BackHandler(
        enabled = state.importPreview != null || state.detail != null
    ) {
        when {
            state.importPreview != null -> onCancelImport()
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
    val listPadding = PaddingValues(
        start = 14.dp,
        end = 14.dp,
        // 顶栏只剩分段标签 + 一行筛选/搜索；再收紧一点列表上边距，内容紧跟搜索行。
        top = headerHeight + 8.dp,
        bottom = bottomInset + 86.dp
    )
    val squareOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val squareListState = rememberLazyListState()
    ResetListOnTabEnter(squareListState)
    // 切换标签 / 搜索词后把列表拉回顶部：LazyColumn 在列表头部插入新条目时会锚定原来的首个可见项
    // 保留滚动位置（例如从“腿”切回“全部”），新出现在前面的卡片会被顶进顶栏下方半透明遮住。
    LaunchedEffect(state.query.tagId, state.query.keyword) {
        squareListState.scrollToItem(0)
    }
    // 模板广场列表错峰入场：模板可能异步加载（先转圈后出列表），闸门保持打开直到首批模板真正铺到列表并完成一帧布局；
    // 顶部页常驻保活后，从其他顶部页切回模板中心时重新打开闸门并重播一次。
    val squareEnterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(squareEnterGate)
    val hasSquareTemplates = state.templates.isNotEmpty()
    LaunchedEffect(squareEnterGate, hasSquareTemplates) {
        if (!hasSquareTemplates) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { squareEnterGate.epoch }.collect {
            withFrameNanos { }
            squareEnterGate.close()
        }
    }

    Box(Modifier.fillMaxSize().testTag("template-square-screen")) {
        // Scrolling content is recorded so the top header fade and the floating publish FAB can
        // genuinely sample what scrolls underneath them.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            when {
                state.loading && state.templates.isEmpty() -> {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(top = headerHeight)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text(if (state.isSearching) "正在搜索模板名称、动作和标签…" else "正在加载模板广场…")
                    }
                }

                state.templates.isEmpty() && state.loadError == null -> {
                    com.fitnote.app.ui.components.EmptyStateView(
                        glyph = "板",
                        title = if (state.isSearching || state.query.tagId != null) "没有找到匹配的模板" else "模板广场暂无已上架模板",
                        description = if (state.isSearching) "可尝试更短的名称、动作或标签关键词。" else if (signedIn) "稍后下拉刷新，或切换到其他标签查看。" else "登录后可以发布和收藏模板，下拉可刷新。",
                        actionLabel = if (state.isSearching) "清除搜索" else if (signedIn) "刷新" else "去登录",
                        onAction = if (state.isSearching) onRefresh else if (signedIn) onRefresh else onLogin,
                        modifier = Modifier.fillMaxSize().padding(top = headerHeight).padding(24.dp),
                        testTag = "square-empty",
                    )
                }

                else -> {
                    val squarePullState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
                    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
                        isRefreshing = state.loading && state.templates.isNotEmpty(),
                        onRefresh = onRefresh,
                        state = squarePullState,
                        indicator = {
                            CompactPullRefreshIndicator(
                            state = squarePullState,
                            isRefreshing = state.loading && state.templates.isNotEmpty(),
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = headerHeight + 8.dp)
                        )
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().graphicsLayer { val f = if (state.loading && state.templates.isNotEmpty()) 1f else squarePullState.distanceFraction.coerceIn(0f, 1f); translationY = f * 54.dp.toPx() }.testTag("square-list"),
                        state = squareListState,
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (state.loading) {
                            item("square-loading-item") {
                                LinearProgressIndicator(
                                    Modifier.fillMaxWidth().testTag("square-loading")
                                )
                            }
                        }
                        state.loadError?.let { error ->
                            if (state.fromCache) {
                                val cachedAt = state.cachedAtMillis?.let {
                                    DateFormat.getDateTimeInstance().format(Date(it))
                                } ?: "未知时间"
                                item("cache-banner") {
                                    SquareMessagePanel(
                                        title = "当前显示离线缓存，不是实时模板",
                                        detail = "缓存时间：$cachedAt\n$error",
                                        action = "重试刷新",
                                        onAction = onRefresh,
                                        tag = "square-cache-banner",
                                        actionTag = "square-cache-retry"
                                    )
                                }
                            } else if (state.templates.isEmpty()) {
                                item("error-banner") {
                                    SquareMessagePanel(
                                        title = "模板广场加载失败",
                                        detail = error,
                                        action = "重试",
                                        onAction = onRefresh,
                                        tag = "square-error",
                                        actionTag = "square-error-retry"
                                    )
                                }
                            }
                        }
                        itemsIndexed(
                            items = state.templates,
                            key = { _, template -> template.id }
                        ) { index, template ->
                            val playEnter = remember(squareEnterGate, template.id) {
                                squareEnterGate.takeForComposition()
                            }
                            StaggerEnterItem(play = playEnter, staggerIndex = index, enterGate = squareEnterGate) {
                                TemplateSquareCard(
                                    template = template,
                                    onReport = { if (signedIn) onRequestReport(template.id, template.name) else onLogin() },
                                    onClick = { bounds ->
                                        detailAnchor = bounds
                                        onOpenDetail(template.id)
                                    }
                                )
                            }
                        }
                        if (state.loadMoreError != null) {
                            item("more-error") {
                                SquareMessagePanel(
                                    title = "加载下一页失败",
                                    detail = state.loadMoreError,
                                    action = "重试加载更多",
                                    onAction = onLoadMore,
                                    tag = "square-more-error"
                                )
                            }
                        } else if (state.loadingMore) {
                            item("more-loading") {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp).testTag("square-loading-more"),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(Modifier.heightIn(min = 22.dp, max = 22.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在加载更多模板…")
                                }
                            }
                        } else if (state.hasMore) {
                            item("more") {
                                LiquidGlassButton(
                                    text = "加载更多",
                                    onClick = onLoadMore,
                                    modifier = Modifier.fillMaxWidth().testTag("square-load-more")
                                )
                            }
                        } else if (state.templates.isNotEmpty() && !state.fromCache) {
                            item("end") {
                                Text(
                                    "已显示全部 ${state.templates.size} 个模板",
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    }
                }
            }
        }

        // Larger mirrored progressive blur than the local tab: the square header is taller, so
        // the gradient region is proportionally taller and cards read clearly as they scroll up.
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (dark) 0.78f else 0.58f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerHeight + 34.dp)
        )

        // 顶部悬浮栏里的玻璃控件（分段标签、标签下拉、搜索框）采样「环境+内容」合成层，
        // 和底栏 / 其他标签页一致：卡片滑到顶栏下方时会被真正模糊折射，而不是只对静态背景做玻璃
        // （静态渐变上玻璃几乎看不出透明感）。
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                if (embedded) {
                    header()
                    if (tabBar != null) {
                        tabBar()
                    } else {
                        UnderlineTextTabs(
                            options = listOf("本地模板", "模板广场", "计划广场"),
                            selectedIndex = 1,
                            onSelect = { if (it != 1) onSelectTab(it) },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                        )
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassBackButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("square-back")
                        )
                        Column(Modifier.weight(1f)) {
                            Text("模板广场", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                sourceServer,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 精简后的唯一功能行：紧凑标签下拉 + 搜索框（内嵌放大镜图标与清除 ×）。
                // 排序固定热门、刷新改为切回时静默刷新、收藏入口已移除，不再有第二行筛选按钮。
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SquareTagDropdown(
                        selectedTag = state.tags.firstOrNull { it.id == state.query.tagId },
                        tags = state.tags,
                        loading = state.tagsLoading,
                        onSelect = onSelectTag,
                        modifier = Modifier.width(112.dp).testTag("square-tag-dropdown")
                    )
                    GlassSearchField(
                        value = searchInput,
                        onValueChange = { searchInput = it },
                        placeholder = "搜索模板、动作或标签",
                        onSearch = {
                            focusManager.clearFocus()
                            onSearch(searchInput)
                        },
                        modifier = Modifier.weight(1f),
                        inputModifier = Modifier.testTag("square-search-input"),
                        leadingIconRes = R.drawable.ic_search,
                        showClear = searchInput.isNotEmpty() || state.query.keyword.isNotBlank(),
                        clearContentDescription = "清除搜索",
                        clearTestTag = "square-search-clear",
                        onClear = {
                            val hadSubmitted = state.query.keyword.isNotBlank()
                            searchInput = ""
                            focusManager.clearFocus()
                            if (hadSubmitted) onSearch("")
                        }
                    )
                }
                state.tagsError?.let { error ->
                    SquareMessagePanel(
                        title = if (state.tagsFromCache) "标签来自缓存，暂未更新" else "标签加载失败",
                        detail = error,
                        action = "重试标签",
                        onAction = onRetryTags,
                        tag = "square-tags-error"
                    )
                }
            }
        }

        // Floating main action at the bottom-right, exactly where "新建模板" sits on the local tab;
        // drawn above the card list so it floats over scrolling cards.
        // 同上：右下角悬浮按钮采样合成层，卡片滚到按钮下方时能透出玻璃折射。
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            val manageSource = rememberContainerSource("template-sharing", ContainerSourceShape.Circle)
            LiquidGlassIconButton(
                iconRes = R.drawable.ic_upload,
                contentDescription = "发布与管理",
                onClick = {
                    manageSource.record()
                    onManageSharing()
                },
                tint = colors.primary,
                size = 54.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = bottomInset + 10.dp)
                    .containerSource(manageSource)
                    .testTag("template-square-manage-sharing")
            )
        }
        state.reportMessage?.let { message ->
            TransientMessagePill(
                message = message,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 78.dp)
                    .testTag("square-report-message")
            )
        }
    }
    LaunchedEffect(state.reportMessage) {
        if (state.reportMessage != null) {
            delay(2400)
            onClearReportMessage()
        }
    }

    // GlassDialogHost keeps a single dialog: 举报弹层 → 导入预览 → 链接错误提示 → 详情。
    // 前一层关闭后详情弹窗会重新进入组合并重新注册，所以这里用 if/else 而不是叠加多个 GlassDialog。
    val importPreview = state.importPreview
    val reportTargetId = state.reportTargetId
    when {
        reportTargetId != null -> {
            ReportDialog(
                targetName = state.reportTargetName,
                submitting = state.reportSubmitting,
                error = state.reportError,
                onDismiss = onCancelReport,
                onSubmit = onSubmitReport,
                testTag = "square-report-dialog"
            )
        }

        importPreview != null -> {
            CommunityImportPreviewDialog(
                preview = importPreview,
                importing = state.importing,
                importError = state.importError,
                onConfirm = onConfirmImport,
                onCancel = onCancelImport
            )
        }

        state.detail == null && state.shareLinkError != null -> {
            NoticeDialog(
                title = "无法打开分享",
                message = state.shareLinkError,
                onDismiss = onDismissShareLinkError,
                testTag = "square-share-link-error"
            )
        }

        else -> {
            state.detail?.let { detail ->
                TemplateSquareDetailDialog(
                    state = detail,
                    sourceBounds = detailAnchor,
                    importing = state.importing,
                    importError = state.importError,
                    importMessage = state.importMessage,
                    signedIn = signedIn,
                    onRetry = onRetryDetail,
                    onClose = {
                        detailAnchor = Rect.Zero
                        onCloseDetail()
                    },
                    onLogin = onLogin,
                    onRequestImport = onRequestImport,
                    onReport = {
                        if (signedIn) {
                            onRequestReport(detail.summary.id, detail.summary.name)
                        } else {
                            onLogin()
                        }
                    }
                )
            }
        }
    }
}

/**
 * 模板广场的标签下拉选择器：默认“全部”，展开后列出全部标签。
 * 触发胶囊与弹出菜单复用通用组件 [GlassDropdown]，宽度跟随所在行剩余空间，长标签名自动省略。
 */
@Composable
private fun SquareTagDropdown(
    selectedTag: TemplateTag?,
    tags: List<TemplateTag>,
    loading: Boolean,
    onSelect: (Long?) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = remember(tags) {
        listOf(GlassDropdownOption(ALL_TAGS_VALUE, "全部", "square-tag-all")) +
            tags.map { GlassDropdownOption(it.id.toString(), it.name, "square-tag-${it.id}") }
    }
    GlassDropdown(
        label = "标签：",
        selectedLabel = selectedTag?.name ?: "全部",
        selectedValue = selectedTag?.id?.toString() ?: ALL_TAGS_VALUE,
        options = options,
        onSelect = { value ->
            onSelect(if (value == ALL_TAGS_VALUE) null else value.toLongOrNull())
        },
        modifier = modifier.testTag("square-tag-dropdown"),
        menuTestTag = "square-tag-menu",
        loadingText = if (loading) "标签加载中…" else null,
        triggerHeight = 44.dp
    )
}

private const val ALL_TAGS_VALUE = "__all__"

@Composable
private fun TemplateSquareCard(template: SquareTemplate, onReport: () -> Unit, onClick: (Rect) -> Unit) {
    var cardCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    GlassPanel(
        modifier = Modifier.fillMaxWidth()
            .onGloballyPositioned { cardCoords = it }
            .testTag("square-item-${template.id}"),
        onClick = { onClick(cardCoords?.boundsInWindow() ?: Rect.Zero) },
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colorFromHex(template.coverColor))
            )
            Text(
                template.name,
                Modifier.weight(1f),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (template.isOfficial == 1) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        "官方",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            ReportMenuButton(
                onReport = onReport,
                testTag = "square-report-${template.id}",
                menuTestTag = "square-report-menu-${template.id}"
            )
        }
        Text(
            template.description.ifBlank { "暂无说明" },
            fontSize = 14.sp,
            color = fitInkSecondary(),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "作者：${template.authorLabel} · ${template.actionCount} 个动作 · 目标 ${template.totalSets} 组",
                fontSize = 13.sp,
                color = fitInkSecondary(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "浏览 ${template.viewCount} · 下载 ${template.downloadCount}",
                fontSize = 12.sp,
                color = fitInkTertiary()
            )
        }
    }
}

@Composable
private fun TemplateSquareDetailDialog(
    state: TemplateSquareDetailState,
    sourceBounds: Rect,
    importing: Boolean,
    importError: String?,
    importMessage: String?,
    signedIn: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onLogin: () -> Unit,
    onRequestImport: () -> Unit,
    onReport: () -> Unit
) {
    val item = state.summary
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val actionSurface = if (dark) Color(0xFF1C1C1C) else Color.White
    val detailContent: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("square-detail")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 标题行：模板名 + 可选「官方」徽标 + 右上角 × 关闭按钮（与计划详情弹窗同一做法，底部不再保留关闭文字按钮）。
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    item.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.isOfficial == 1) {
                    Box(
                        Modifier
                            .background(colors.primary, RoundedCornerShape(10.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("官方", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
                if (item.id > 0L) {
                    ReportMenuButton(
                        onReport = onReport,
                        testTag = "square-detail-report",
                        menuTestTag = "square-detail-report-menu"
                    )
                }
                DialogCloseIcon(onClick = onClose, modifier = Modifier.testTag("square-detail-close"))
            }
            Text(
                "作者：${item.authorLabel}",
                modifier = Modifier.testTag("square-detail-author"),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "浏览 ${item.viewCount} · 下载 ${item.downloadCount}",
                modifier = Modifier.testTag("square-detail-counts"),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            // Height-limited scroll region: summary + action list scroll inside the dialog so a
            // long action list never pushes the buttons off-screen.
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 356.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("说明", fontWeight = FontWeight.SemiBold)
                Text(
                    item.description.ifBlank { "暂无说明" },
                    modifier = Modifier.testTag("square-detail-description")
                )
                Text(
                    "标签：${item.tags.joinToString(" · ") { it.name }.ifBlank { "暂无标签" }}",
                    modifier = Modifier.testTag("square-detail-tags"),
                    color = colors.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "目标组数合计 ${state.totalSets}",
                    modifier = Modifier.testTag("square-detail-sets"),
                    fontWeight = FontWeight.SemiBold
                )
                Text("动作与目标组数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (state.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("square-detail-loading"))
                    Text("正在加载动作清单…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                state.error?.let { error ->
                    SquareMessagePanel(
                        title = if (state.fromCache) "详情未更新，当前显示缓存（非实时）" else "详情加载失败",
                        detail = error,
                        action = "重试详情",
                        onAction = onRetry,
                        tag = "square-detail-error",
                        actionTag = "square-detail-retry"
                    )
                }
                state.actions.forEachIndexed { index, action ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(actionSurface, RoundedCornerShape(14.dp))
                            .semantics(mergeDescendants = true) {}
                            .testTag("square-detail-action-$index")
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(action.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text("${action.targetSets} 组", color = colors.primary)
                        }
                    }
                }
                if (!state.loading && state.error == null && state.actions.isEmpty()) {
                    Text("暂无动作清单", color = colors.onSurfaceVariant)
                }
            }
            importError?.takeIf { !importing }?.let {
                Text(it, color = colors.error, modifier = Modifier.testTag("square-import-error"))
            }
            importMessage?.let {
                Text(it, color = colors.primary, modifier = Modifier.testTag("square-import-success"))
            }
            // 收藏入口已随顶部「本机收藏」一并下线，弹窗只保留导入到本地模板这一个操作；关闭用右上角 ×。
            LiquidGlassButton(
                text = when {
                    !signedIn -> "登录后导入"
                    importing -> "正在导入…"
                    else -> "导入到本地模板"
                },
                onClick = { if (signedIn) onRequestImport() else onLogin() },
                enabled = !state.loading && state.error == null &&
                    state.templateData.isNotBlank() && !importing,
                tint = colors.primary,
                modifier = Modifier.fillMaxWidth().testTag("square-detail-import")
            )
        }
    }
    if (sourceBounds.width > 0f && sourceBounds.height > 0f) {
        GlassMorphDialog(
            visible = true,
            sourceBounds = sourceBounds,
            onDismissRequest = onClose,
            maxWidth = 560.dp,
            verticalMargin = 24.dp,
            contentPadding = 0.dp,
            panelCornerRadius = 30.dp,
            adaptiveMotion = true
        ) { detailContent() }
    } else {
        GlassDialog(visible = true, onDismissRequest = onClose) { detailContent() }
    }
}

@Composable
private fun CommunityImportPreviewDialog(
    preview: CommunityImportPreview,
    importing: Boolean,
    importError: String?,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val rowSurface = if (dark) Color(0xFF1C1C1C) else Color.White
    GlassDialog(visible = true, onDismissRequest = { if (!importing) onCancel() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("square-import-preview")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "确认导入「${preview.templateName}」",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (preview.existingTemplateReason) {
                    ExistingTemplateReason.LINKED_COMMUNITY_TEMPLATE ->
                        Text(
                            "本地已有此社区模板的关联模板，将更新其动作和组数，不创建第二份。",
                            color = colors.primary
                        )

                    ExistingTemplateReason.SAME_NAME ->
                        Text(
                            "本地已存在同名模板，确认后将复用该模板身份并更新其定义；历史训练快照不受影响。",
                            color = colors.primary
                        )

                    null -> Text("将创建本地模板及下列动作映射。")
                }
                Text("动作映射", fontWeight = FontWeight.Bold)
                preview.actions.forEachIndexed { index, action ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .background(rowSurface, RoundedCornerShape(12.dp))
                            .testTag("square-import-map-$index")
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            "${action.remoteName} → " +
                                if (action.createsAction) {
                                    "新建动作（${action.targetSets} 组）"
                                } else {
                                    "${action.localActionName}（${action.targetSets} 组）"
                                }
                        )
                    }
                }
                Text(
                    "确认后会下载并增加原模板下载量；只有下载内容和本地事务都成功才完成导入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (importing) {
                LinearProgressIndicator(Modifier.fillMaxWidth().testTag("square-import-progress"))
                Text("正在下载并原子写入本地模板…", style = MaterialTheme.typography.bodySmall)
            }
            importError?.takeIf { it.isNotBlank() }?.let { error ->
                Text(
                    error,
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("square-import-error")
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassButton(
                    text = "取消",
                    onClick = onCancel,
                    enabled = !importing,
                    modifier = Modifier.weight(1f).testTag("square-import-cancel")
                )
                LiquidGlassButton(
                    text = "确认导入",
                    onClick = onConfirm,
                    enabled = !importing,
                    tint = colors.primary,
                    modifier = Modifier.weight(1f).testTag("square-import-confirm")
                )
            }
        }
    }
}

@Composable
private fun SquareMessagePanel(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    tag: String,
    actionTag: String? = null
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag(tag)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
        LiquidGlassButton(
            text = action,
            onClick = onAction,
            compact = true,
            modifier = if (actionTag == null) Modifier else Modifier.testTag(actionTag)
        )
    }
}





