package com.fitnote.app.community

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.GlassSegmentedTabs
import com.fitnote.app.ui.colorFromHex
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.text.DateFormat
import java.util.Date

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
    vm: TemplateSquareViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sourceServer by vm.sourceServer.collectAsStateWithLifecycle()
    LaunchedEffect(accountState.serverUrl, accountState.session) {
        vm.bindAccount(accountState.serverUrl, accountState.session)
    }
    LaunchedEffect(vm) { vm.start() }
    TemplateSquareScreen(
        state = state,
        sourceServer = sourceServer,
        signedIn = accountState.session is SessionState.Authenticated,
        onBack = onBack,
        onManageSharing = onManageSharing,
        onSearch = vm::search,
        onSelectTag = vm::selectTag,
        onSelectSort = vm::selectSort,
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
        onToggleCollection = vm::toggleCollection,
        embedded = embedded,
        selectedTab = selectedTab,
        onSelectTab = onSelectTab,
        header = header,
        contentBackdrop = contentBackdrop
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
    onSelectSort: (SquareSort) -> Unit,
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
    onToggleCollection: () -> Unit,
    embedded: Boolean = false,
    selectedTab: Int = 1,
    onSelectTab: (Int) -> Unit = {},
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop()
) {
    var searchInput by rememberSaveable { mutableStateOf(state.query.keyword) }
    var showingFavorites by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.query.keyword) { searchInput = state.query.keyword }
    BackHandler(
        enabled = state.importPreview != null || state.detail != null || showingFavorites
    ) {
        when {
            state.importPreview != null -> onCancelImport()
            state.detail != null -> onCloseDetail()
            else -> showingFavorites = false
        }
    }

    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val headerHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current
    val listPadding = PaddingValues(
        start = 14.dp,
        end = 14.dp,
        top = headerHeight + 14.dp,
        bottom = bottomInset + 86.dp
    )

    Box(Modifier.fillMaxSize().testTag("template-square-screen")) {
        // Scrolling content is recorded so the top header fade and the floating publish FAB can
        // genuinely sample what scrolls underneath them.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            when {
                showingFavorites -> {
                    CommunityFavoritesList(
                        favorites = state.favorites,
                        signedIn = signedIn,
                        onOpen = onOpenDetail,
                        onSignIn = onLogin,
                        contentPadding = listPadding
                    )
                }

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
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(top = headerHeight)
                            .padding(24.dp)
                            .testTag("square-empty"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            if (state.isSearching || state.query.tagId != null) {
                                "没有找到匹配的模板"
                            } else {
                                "模板广场暂无已上架模板"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            if (state.isSearching) "可尝试更短的名称、动作或标签关键词。" else "稍后刷新，或切换到其他标签查看。",
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("square-list"),
                        contentPadding = listPadding,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        items(state.templates, key = { it.id }) { template ->
                            TemplateSquareCard(template) { onOpenDetail(template.id) }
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

        // Larger mirrored progressive blur than the local tab: the square header is taller, so
        // the gradient region is proportionally taller and cards read clearly as they scroll up.
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (dark) 0.78f else 0.58f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerHeight + 34.dp)
        )

        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                if (embedded) {
                    header()
                    GlassSegmentedTabs(
                        options = listOf("本地模板", "模板广场"),
                        selectedIndex = 1,
                        onSelect = { if (it != 1) onSelectTab(it) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidGlassButton(
                            text = "返回",
                            onClick = onBack,
                            compact = true,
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

                if (!showingFavorites) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassSearchField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            placeholder = "搜索模板：名称、动作或标签",
                            onSearch = { onSearch(searchInput) },
                            modifier = Modifier.weight(1f),
                            inputModifier = Modifier.testTag("square-search-input")
                        )
                        LiquidGlassButton(
                            text = "搜索",
                            onClick = { onSearch(searchInput) },
                            tint = colors.primary,
                            compact = true,
                            modifier = Modifier.height(42.dp).testTag("square-search-submit")
                        )
                        LiquidGlassIconButton(
                            iconRes = R.drawable.ic_refresh,
                            contentDescription = if (state.loading) "刷新中" else "刷新",
                            onClick = onRefresh,
                            enabled = !state.loading,
                            size = 42.dp,
                            modifier = Modifier.testTag("square-refresh")
                        )
                    }
                    if (searchInput.isNotBlank() || state.query.keyword.isNotBlank()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    searchInput = ""
                                    onSearch("")
                                },
                                modifier = Modifier.testTag("square-search-clear")
                            ) { Text("清除搜索") }
                        }
                    }

                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("标签", fontWeight = FontWeight.SemiBold)
                        LiquidGlassFilterChip(
                            selected = state.query.tagId == null,
                            onClick = { onSelectTag(null) },
                            label = "全部",
                            modifier = Modifier.testTag("square-tag-all")
                        )
                        state.tags.forEach { tag ->
                            LiquidGlassFilterChip(
                                selected = state.query.tagId == tag.id,
                                onClick = { onSelectTag(tag.id) },
                                label = tag.name,
                                modifier = Modifier.testTag("square-tag-${tag.id}")
                            )
                        }
                        if (state.tagsLoading) {
                            Text("标签加载中…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("排序", fontWeight = FontWeight.SemiBold)
                        SquareSort.entries.forEach { sort ->
                            LiquidGlassFilterChip(
                                selected = state.query.sort == sort,
                                onClick = { onSelectSort(sort) },
                                label = sort.label,
                                modifier = Modifier.testTag("square-sort-${sort.wireValue}")
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        FavoritesChip(
                            selected = false,
                            count = state.favorites.size,
                            onClick = { showingFavorites = true }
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
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FavoritesChip(
                            selected = true,
                            count = state.favorites.size,
                            onClick = { showingFavorites = false }
                        )
                    }
                }
            }
        }

        // Floating main action at the bottom-right, exactly where "新建模板" sits on the local tab;
        // drawn above the card list so it floats over scrolling cards.
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            LiquidGlassIconButton(
                iconRes = R.drawable.ic_upload,
                contentDescription = "发布与管理",
                onClick = onManageSharing,
                tint = colors.primary,
                size = 54.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = bottomInset + 10.dp)
                    .testTag("template-square-manage-sharing")
            )
        }
    }

    // GlassDialogHost keeps a single dialog; the import preview takes priority and the detail
    // dialog re-enters composition (and re-registers itself) when the preview closes.
    val importPreview = state.importPreview
    if (importPreview != null) {
        CommunityImportPreviewDialog(
            preview = importPreview,
            importing = state.importing,
            onConfirm = onConfirmImport,
            onCancel = onCancelImport
        )
    } else {
        state.detail?.let { detail ->
            TemplateSquareDetailDialog(
                state = detail,
                importing = state.importing,
                importError = state.importError,
                importMessage = state.importMessage,
                collectionBusy = state.collectionBusy,
                collectionError = state.collectionError,
                signedIn = signedIn,
                onRetry = onRetryDetail,
                onClose = onCloseDetail,
                onLogin = onLogin,
                onRequestImport = onRequestImport,
                onToggleCollection = onToggleCollection
            )
        }
    }
}

@Composable
private fun FavoritesChip(selected: Boolean, count: Int, onClick: () -> Unit) {
    LiquidGlassFilterChip(
        selected = selected,
        onClick = onClick,
        label = "本机收藏 $count",
        modifier = Modifier.testTag("square-view-favorites")
    )
}

@Composable
private fun TemplateSquareCard(template: SquareTemplate, onClick: () -> Unit) {
    GlassPanel(
        modifier = Modifier.fillMaxWidth().testTag("square-item-${template.id}"),
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(colorFromHex(template.coverColor))
            )
            Text(
                template.name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (template.isOfficial == 1) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .fitLiquidGlassSurface(
                            shape = RoundedCornerShape(10.dp),
                            blurRadius = 2.dp,
                            refractionHeight = 8.dp,
                            refractionAmount = 12.dp,
                            depthEffect = false,
                            shadowEnabled = false,
                            surfaceColor = MaterialTheme.colorScheme.primary.copy(alpha = .45f)
                        )
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        "官方",
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Text(
            template.description.ifBlank { "暂无说明" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "作者：${template.authorLabel} · ${template.actionCount} 个动作 · 目标 ${template.totalSets} 组",
            style = MaterialTheme.typography.labelMedium
        )
        if (template.tags.isNotEmpty()) {
            Text(
                "标签：${template.tags.joinToString(" · ") { it.name }}",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelMedium
            )
        }
        Text(
            "浏览 ${template.viewCount} · 下载 ${template.downloadCount}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TemplateSquareDetailDialog(
    state: TemplateSquareDetailState,
    importing: Boolean,
    importError: String?,
    importMessage: String?,
    collectionBusy: Boolean,
    collectionError: String?,
    signedIn: Boolean,
    onRetry: () -> Unit,
    onClose: () -> Unit,
    onLogin: () -> Unit,
    onRequestImport: () -> Unit,
    onToggleCollection: () -> Unit
) {
    val item = state.summary
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val actionSurface = if (dark) Color.White.copy(alpha = .08f) else Color.White.copy(alpha = .48f)
    GlassDialog(visible = true, onDismissRequest = onClose) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("square-detail")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            .fitLiquidGlassSurface(
                                shape = RoundedCornerShape(10.dp),
                                blurRadius = 2.dp,
                                refractionHeight = 8.dp,
                                refractionAmount = 12.dp,
                                depthEffect = false,
                                shadowEnabled = false,
                                surfaceColor = colors.primary.copy(alpha = .45f)
                            )
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text("官方", color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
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
                            .fitLiquidGlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                blurRadius = 2.dp,
                                refractionHeight = 10.dp,
                                refractionAmount = 14.dp,
                                depthEffect = false,
                                shadowEnabled = false,
                                surfaceColor = actionSurface
                            )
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
            collectionError?.let {
                Text(it, color = colors.error, modifier = Modifier.testTag("square-collect-error"))
            }
            importError?.takeIf { !importing }?.let {
                Text(it, color = colors.error, modifier = Modifier.testTag("square-import-error"))
            }
            importMessage?.let {
                Text(it, color = colors.primary, modifier = Modifier.testTag("square-import-success"))
            }
            // Adaptive widths: the collect button hugs its label (about one character narrower),
            // and the import button absorbs all remaining width so "导入到本地模板" stays one line.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassButton(
                    text = when {
                        !signedIn -> "登录后收藏"
                        collectionBusy -> "处理中…"
                        state.collected -> "取消收藏"
                        else -> "收藏"
                    },
                    onClick = { if (signedIn) onToggleCollection() else onLogin() },
                    enabled = !state.loading && state.error == null && !collectionBusy,
                    modifier = Modifier.testTag("square-detail-collect")
                )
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
                    modifier = Modifier.weight(1f).testTag("square-detail-import")
                )
            }
            LiquidGlassButton(
                text = "关闭",
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().testTag("square-detail-close")
            )
        }
    }
}

@Composable
private fun CommunityFavoritesList(
    favorites: List<CommunityFavorite>,
    signedIn: Boolean,
    onOpen: (Long) -> Unit,
    onSignIn: () -> Unit,
    contentPadding: PaddingValues
) {
    when {
        !signedIn -> {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 24.dp)
                    .testTag("square-favorites-login"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("登录后查看本机已确认的收藏", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("仅显示当前账号在本机收到的服务确认结果。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LiquidGlassButton(
                    text = "去登录",
                    onClick = onSignIn,
                    tint = MaterialTheme.colorScheme.primary,
                    compact = true,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        favorites.isEmpty() -> {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .padding(horizontal = 24.dp)
                    .testTag("square-favorites-empty"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("本机还没有已确认的收藏", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("服务未提供收藏列表接口；收藏成功后只在本机显示。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        else -> {
            LazyColumn(
                Modifier.fillMaxSize().testTag("square-favorites-list"),
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "local-favorites-boundary") {
                    Text(
                        "仅显示本机已确认的收藏；服务未提供收藏列表接口，其他设备上的收藏不会自动同步。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(favorites, key = { "${it.serverUrl}:${it.userId}:${it.template.id}" }) { favorite ->
                    TemplateSquareCard(favorite.template) { onOpen(favorite.template.id) }
                }
            }
        }
    }
}

@Composable
private fun CommunityImportPreviewDialog(
    preview: CommunityImportPreview,
    importing: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val rowSurface = if (dark) Color.White.copy(alpha = .08f) else Color.White.copy(alpha = .48f)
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
                            .fitLiquidGlassSurface(
                                shape = RoundedCornerShape(12.dp),
                                blurRadius = 2.dp,
                                refractionHeight = 8.dp,
                                refractionAmount = 12.dp,
                                depthEffect = false,
                                shadowEnabled = false,
                                surfaceColor = rowSurface
                            )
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
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                blurRadius = 3.dp,
                refractionHeight = 14.dp,
                refractionAmount = 22.dp,
                shadowEnabled = false,
                surfaceColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = .55f)
            )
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