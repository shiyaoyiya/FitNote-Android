package com.fitnote.app.community

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.ui.TEMPLATE_COLORS
import com.fitnote.app.ui.colorFromHex
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassMoreMenuButton
import com.fitnote.app.ui.components.GlassMoreMenuItem
import com.fitnote.app.ui.components.GlassMoreMenuStyle
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TextShareSheet
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.fitFlatCardSurface
import com.fitnote.app.ui.components.rememberGlassMoreMenuState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.components.rememberTopChromeState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
fun TemplateSharingRoute(
    accountState: AccountUiState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    initialFocusId: Long? = null,
    initialFocusLabel: String = "",
    vm: TemplateSharingViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(accountState.serverUrl, accountState.session) {
        vm.bindAccount(accountState.serverUrl, accountState.session)
    }
    LaunchedEffect(vm) { vm.start() }
    LaunchedEffect(initialFocusId, initialFocusLabel, accountState.serverUrl, accountState.session) {
        if (initialFocusId != null) {
            vm.start()
            if (initialFocusLabel.isNotBlank()) vm.search(initialFocusLabel)
        }
    }
    TemplateSharingScreen(
        state = state,
        onBack = onBack,
        onLogin = onLogin,
        onRefresh = vm::refresh,
        onReload = vm::reload,
        onSearch = vm::search,
        onLoadMore = vm::loadMore,
        onBeginPublish = vm::beginPublish,
        onBeginEdit = vm::beginEdit,
        onUpdateFields = vm::updateFields,
        onCancelForm = vm::cancelForm,
        onSubmitForm = vm::submitForm,
        onResubmit = vm::resubmit,
        onRequestOffline = vm::requestOffline,
        onCancelOffline = vm::cancelOffline,
        onConfirmOffline = vm::confirmOffline,
        onCopyTextShare = {
            state.textShare?.text?.let { clipboard.setText(AnnotatedString(it)) }
        },
        onDismissMessage = vm::dismissMessage,
        initialFocusId = initialFocusId,
        onOpenTextShare = vm::openTextShare,
        onDismissTextShare = vm::dismissTextShare
    )
}

@Composable
fun TemplateSharingScreen(
    state: TemplateSharingUiState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onReload: () -> Unit,
    onSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onBeginPublish: (String) -> Unit,
    onBeginEdit: (Long) -> Unit,
    onUpdateFields: (String, String, String, List<Long>) -> Unit,
    onCancelForm: () -> Unit,
    onSubmitForm: () -> Unit,
    onResubmit: (Long) -> Unit,
    onRequestOffline: (Long) -> Unit,
    onCancelOffline: () -> Unit,
    onConfirmOffline: () -> Unit,
    onCopyTextShare: () -> Unit = {},
    onDismissMessage: () -> Unit,
    initialFocusId: Long? = null,
    onOpenTextShare: (String) -> Unit = {},
    onDismissTextShare: () -> Unit = {}
) {
    var keyword by rememberSaveable { mutableStateOf(state.keyword) }
    LaunchedEffect(state.keyword) { keyword = state.keyword }
    var subTab by rememberSaveable { mutableIntStateOf(if (initialFocusId != null) 1 else 0) }
    LaunchedEffect(initialFocusId) { if (initialFocusId != null) subTab = 1 }
    BackHandler(enabled = state.form != null || state.pendingOffline != null || state.textShare != null) {
        when {
            state.textShare != null -> onDismissTextShare()
            state.pendingOffline != null -> onCancelOffline()
            state.form != null -> onCancelForm()
        }
    }

    val colors = MaterialTheme.colorScheme
    val pageDark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()

    Box(Modifier.fillMaxSize().testTag("template-sharing-screen")) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
        if (state.requiresLogin) {
            Box(Modifier.fillMaxSize().padding(top = chromeHeight + 8.dp)) { SignInRequired(onLogin) }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("sharing-list"),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = chromeHeight + 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                overscrollEffect = pageOverscrollEffect
            ) {
                state.message?.let { message ->
                    item("message") { SharingMessage(message, state.messageIsError, onDismissMessage) }
                }
                if (subTab == 0) {
                if (state.localLoading) {
                    item("local-loading") {
                        Row(
                            modifier = Modifier.testTag("sharing-local-loading").padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                "正在读取本地模板…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                state.localError?.let { error ->
                    item("local-error") {
                        InlineProblem(
                            title = "本地模板读取失败",
                            detail = error,
                            action = "重试",
                            onAction = onReload,
                            tag = "sharing-local-error"
                        )
                    }
                }
                if (!state.localLoading && state.localError == null && state.localTemplates.isEmpty()) {
                    item("local-empty") {
                        Text(
                            "暂无本地模板。请先在“训练”中创建模板，再回来分享。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("sharing-local-empty").padding(vertical = 6.dp)
                        )
                    }
                }
                items(state.localTemplates, key = { "local-${it.id}" }) { template ->
                    LocalTemplateShareCard(
                        template = template,
                        onPublish = { onBeginPublish(template.id) },
                        onShareText = { onOpenTextShare(template.id) }
                    )
                }
                } else {
                item("search") {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassSearchField(
                            value = keyword,
                            onValueChange = { keyword = it },
                            placeholder = "搜索我的分享",
                            onSearch = { onSearch(keyword) },
                            modifier = Modifier.weight(1f),
                            inputModifier = Modifier.testTag("sharing-search-input"),
                            height = 40.dp,
                            leadingIconRes = R.drawable.ic_search,
                            showClear = keyword.isNotBlank(),
                            clearTestTag = "sharing-search-clear",
                            onClear = {
                                keyword = ""
                                onSearch("")
                            }
                        )
                        LiquidGlassButton(
                            text = "搜索",
                            onClick = { onSearch(keyword) },
                            enabled = !state.sharesLoading,
                            tint = MaterialTheme.colorScheme.primary,
                            compact = true,
                            modifier = Modifier.testTag("sharing-search-submit")
                        )
                    }
                }
                if (state.sharesLoading) {
                    item("shares-loading") {
                        LinearProgressIndicator(
                            Modifier.fillMaxWidth().testTag("sharing-loading")
                        )
                    }
                }
                state.sharesError?.let { error ->
                    item("shares-error") {
                        InlineProblem(
                            title = "我的分享加载失败",
                            detail = error,
                            action = "重试",
                            onAction = onRefresh,
                            tag = "sharing-error"
                        )
                    }
                }
                if (!state.sharesLoading && state.sharesError == null && state.shares.isEmpty()) {
                    item("shares-empty") {
                        Text(
                            if (state.keyword.isBlank()) "还没有分享，选择上方的本地模板开始发布。"
                            else "没有找到匹配的分享。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("sharing-empty").padding(vertical = 6.dp)
                        )
                    }
                }
                items(state.shares, key = { "share-${it.id}" }) { record ->
                    SharedTemplateCard(
                        record = record,
                        busy = state.busyShareId == record.id,
                        onEdit = { onBeginEdit(record.id) },
                        onOffline = { onRequestOffline(record.id) },
                        onResubmit = { onResubmit(record.id) }
                    )
                }
                state.loadMoreError?.let { error ->
                    item("more-error") {
                        InlineProblem(
                            title = "加载更多失败",
                            detail = error,
                            action = "重试加载更多",
                            onAction = onLoadMore,
                            tag = "sharing-more-error"
                        )
                    }
                }
                if (state.hasMore && state.loadMoreError == null) {
                    item("more") {
                        LiquidGlassButton(
                            text = if (state.loadingMore) "加载中…" else "加载更多",
                            onClick = onLoadMore,
                            enabled = !state.loadingMore,
                            modifier = Modifier.fillMaxWidth().testTag("sharing-load-more")
                        )
                    }
                }
                }
            }
        }
        }

        // 顶栏（返回 + 标题 + 刷新 + 两个分段按钮）统一做成悬浮渐变玻璃，列表从下面滚过。
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (pageDark) 0.72f else 0.55f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(chromeHeight + 26.dp)
        )
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassBackButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sharing-back")
                    )
                    Text(
                        "发布与管理分享",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (state.signedIn) {
                        val refreshing = if (subTab == 0) state.localLoading else state.sharesLoading
                        LiquidGlassIconButton(
                            iconRes = R.drawable.ic_refresh,
                            contentDescription = if (refreshing) "刷新中" else "刷新",
                            onClick = { if (subTab == 0) onReload() else onRefresh() },
                            enabled = !refreshing,
                            size = 40.dp,
                            modifier = Modifier.testTag("sharing-refresh")
                        )
                    }
                }
                if (!state.requiresLogin) {
                    GlassSegmentedTabs(
                        options = listOf("从本地模板发布", "我的分享"),
                        selectedIndex = subTab,
                        onSelect = { subTab = it },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                        testTagPrefix = "sharing-tab"
                    )
                }
            }
        }
    }

    state.form?.let { form ->
        ShareFormDialog(
            form = form,
            tags = state.tags,
            tagsError = state.tagsError,
            onUpdate = onUpdateFields,
            onCancel = onCancelForm,
            onSubmit = onSubmitForm
        )
    }
    state.pendingOffline?.let { record ->
        GlassDialogV4(visible = true, onDismissRequest = onCancelOffline) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("下架这份分享？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "将下架“${record.name}”的广场分享。只影响服务端分享状态，不会删除或修改本地原模板、训练记录和备份。"
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = onCancelOffline,
                        enabled = state.busyShareId == null,
                        modifier = Modifier.weight(1f).testTag("sharing-offline-cancel")
                    )
                    LiquidGlassButton(
                        text = if (state.busyShareId == record.id) "正在下架…" else "确认下架",
                        onClick = onConfirmOffline,
                        enabled = state.busyShareId == null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f).testTag("sharing-offline-confirm")
                    )
                }
            }
        }
    }
    state.textShare?.let { share ->
        TextShareSheet(
            kindLabel = "模板",
            name = share.name,
            meta = share.meta,
            text = share.text,
            onCopy = onCopyTextShare,
            onDismiss = onDismissTextShare
        )
    }
}

@Composable
private fun SignInRequired(onLogin: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(18.dp)
            .testTag("sharing-login-prompt")
            .fitFlatCardSurface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 14.dp,
                shadowAlpha = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) 0.32f else 0.12f
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("登录后才能发布和管理分享", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "发布、编辑和下架需要账号。未登录时仍可照常训练、管理本地模板和使用本地备份。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LiquidGlassButton(
            text = "去登录账号",
            onClick = onLogin,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("sharing-login-button")
        )
    }
}

@Composable
private fun SharingMessage(message: String, isError: Boolean, onDismiss: () -> Unit) {
    val tint = if (isError) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.primaryContainer
    val foreground = if (isError) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onPrimaryContainer
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-message")
            .background(tint, RoundedCornerShape(16.dp))
            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            message,
            Modifier.weight(1f).padding(vertical = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = foreground
        )
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onDismiss)
                .semantics { contentDescription = "知道了" }
                .testTag("sharing-message-dismiss"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                tint = foreground,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun StatusChip(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier
) {
    Surface(shape = RoundedCornerShape(6.dp), color = container, modifier = modifier) {
        Text(
            text,
            Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1
        )
    }
}

@Composable
private fun LocalTemplateShareCard(
    template: LocalShareTemplate,
    onPublish: () -> Unit,
    onShareText: () -> Unit
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-local-template-${template.id}")
            .fitFlatCardSurface(
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                shadowAlpha = if (dark) 0.30f else 0.08f
            )
            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 固定宽高，避免长模板名/大字号把右侧按钮挤出卡片。
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = parseColor(template.color, MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(36.dp)
        ) {
            Spacer(Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                template.name.ifBlank { "未命名模板" },
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "${template.actionCount} 个动作 · 目标 ${template.totalSets} 组",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        LiquidGlassIconButton(
            iconRes = R.drawable.ic_share,
            contentDescription = "文本分享",
            onClick = onShareText,
            tint = MaterialTheme.colorScheme.primary,
            size = 36.dp,
            modifier = Modifier.testTag("sharing-text-${template.id}")
        )
        LiquidGlassButton(
            text = "发布到广场",
            onClick = onPublish,
            tint = MaterialTheme.colorScheme.primary,
            compact = true,
            modifier = Modifier.testTag("sharing-publish-${template.id}")
        )
    }
}

/** 卡片「更多」菜单里的一条动作；主操作直接放在卡片上，其余动作收进 ⋯。 */
private class ShareMoreAction(
    val label: String,
    val destructive: Boolean,
    val divider: Boolean,
    val onClick: () -> Unit
)

private val ShareMoreMenuStyle = GlassMoreMenuStyle(
    panelWidth = 188.dp,
    panelCornerRadius = 18.dp,
    panelPadding = 6.dp,
    itemHeight = 44.dp,
    itemCornerRadius = 12.dp,
    dividerInset = 10.dp,
    screenMargin = 8.dp,
    buttonSize = 34.dp
)

@Composable
private fun SharedTemplateCard(
    record: SharedTemplateRecord,
    busy: Boolean,
    onEdit: () -> Unit,
    onOffline: () -> Unit,
    onResubmit: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val status = record.status
    val menuState = rememberGlassMoreMenuState()

    // 只保留广场渠道：已驳回/已下架给「重新提交」，其余给「编辑」；待审/已上架可从 ⋯ 撤回或下架。
    val primaryIsEdit = !(status == SharedTemplateStatus.REJECTED || status == SharedTemplateStatus.OFFLINE)
    val primaryLabel = when {
        !primaryIsEdit -> if (busy) "提交中…" else "重新提交"
        else -> "编辑"
    }
    val primaryTag = if (!primaryIsEdit) "sharing-resubmit-${record.id}" else "sharing-edit-${record.id}"
    val primaryAction = if (!primaryIsEdit) onResubmit else onEdit

    val moreActions = buildList {
        if (!primaryIsEdit) {
            add(ShareMoreAction("编辑", destructive = false, divider = false, onClick = onEdit))
        }
        if (status == SharedTemplateStatus.PENDING || status == SharedTemplateStatus.APPROVED) {
            add(
                ShareMoreAction(
                    label = if (status == SharedTemplateStatus.PENDING) "撤回分享" else "下架分享",
                    destructive = true,
                    divider = !primaryIsEdit,
                    onClick = onOffline
                )
            )
        }
    }

    // 紧凑行：① 色块 + 名称 + 徽标；② 一行 meta（有介绍才多一行）；③ 右下角主按钮 + ⋯。
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-record-${record.id}")
            .fitFlatCardSurface(
                shape = RoundedCornerShape(20.dp),
                shadowElevation = 8.dp,
                shadowAlpha = if (dark) 0.30f else 0.08f
            )
            .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = parseColor(record.coverColor, colors.primary),
                modifier = Modifier.size(36.dp)
            ) {
                Spacer(Modifier.fillMaxWidth())
            }
            Text(
                record.name,
                Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val (container, content) = statusColors(status)
            StatusChip(
                text = status.label,
                container = container,
                content = content,
                modifier = Modifier.testTag("sharing-status-${record.id}")
            )
        }
        Text(
            buildString {
                append("${record.actionCount} 动作 · ${record.totalSets} 组 · 浏览 ${record.viewCount} · 下载 ${record.downloadCount}")
                record.createTime?.let { append(" · ").append(shortShareTime(it)) }
            },
            Modifier.padding(start = 44.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (record.description.isNotBlank()) {
            Text(
                record.description,
                Modifier.padding(start = 44.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (status == SharedTemplateStatus.REJECTED || status == SharedTemplateStatus.OFFLINE) {
            Text(
                "原因：${record.rejectReason ?: if (status == SharedTemplateStatus.OFFLINE) "分享已下架，可修改后重新提交审核" else "未提供原因"}",
                Modifier
                    .fillMaxWidth()
                    .padding(start = 44.dp, top = 2.dp)
                    .testTag("sharing-reason-${record.id}"),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
        ) {
            LiquidGlassButton(
                text = primaryLabel,
                onClick = primaryAction,
                enabled = !busy,
                tint = if (primaryIsEdit) null else colors.primary,
                compact = true,
                modifier = Modifier.testTag(primaryTag)
            )
            if (moreActions.isNotEmpty()) {
                GlassMoreMenuButton(
                    items = moreActions.map { GlassMoreMenuItem(it.label, it.destructive, it.divider) },
                    onItemClick = { index ->
                        // 单选菜单：点完任一项立即收起，再执行动作（弹窗/提示不会被菜单挡住）。
                        menuState.close()
                        if (!busy) moreActions.getOrNull(index)?.onClick?.invoke()
                    },
                    iconRes = R.drawable.ic_more_vertical,
                    contentDescription = "更多操作",
                    style = ShareMoreMenuStyle,
                    state = menuState,
                    modifier = Modifier.testTag("sharing-more-${record.id}")
                )
            }
        }
    }
}
@Composable
private fun ShareFormDialog(
    form: TemplateShareForm,
    tags: List<TemplateTag>,
    tagsError: String?,
    onUpdate: (String, String, String, List<Long>) -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit
) {
    val publishing = form.mode == ShareFormMode.PUBLISH
    GlassDialogV4(visible = true, onDismissRequest = { if (!form.submitting) onCancel() }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("sharing-form")
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (publishing) "发布到广场" else "编辑分享",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (publishing) "来源：${form.sourceName} · ${form.actionCount} 个动作 · ${form.totalSets} 组"
                    else "分享编号 ${form.recordId}。保存后回到待审核，避免未经审核的修改直接出现在广场。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                GlassInputField(
                    value = form.name,
                    onValueChange = { onUpdate(it, form.description, form.coverColor, form.tagIds) },
                    label = "分享名称",
                    modifier = Modifier.fillMaxWidth(),
                    inputModifier = Modifier.testTag("sharing-name-input"),
                    enabled = !form.submitting,
                    singleLine = true,
                    isError = form.fieldErrors.containsKey(ShareField.NAME),
                    supportingText = {
                        FieldSupport(form.fieldErrors[ShareField.NAME], "${form.name.length}/50")
                    }
                )
                GlassInputField(
                    value = form.description,
                    onValueChange = { onUpdate(form.name, it, form.coverColor, form.tagIds) },
                    label = "模板介绍",
                    modifier = Modifier.fillMaxWidth(),
                    inputModifier = Modifier.testTag("sharing-description-input"),
                    enabled = !form.submitting,
                    minLines = 3,
                    maxLines = 6,
                    isError = form.fieldErrors.containsKey(ShareField.DESCRIPTION),
                    supportingText = {
                        FieldSupport(form.fieldErrors[ShareField.DESCRIPTION], "${form.description.length}/2000")
                    }
                )
                CoverColorPicker(
                    current = form.coverColor,
                    enabled = !form.submitting,
                    error = form.fieldErrors[ShareField.COVER_COLOR],
                    onSelect = { hex -> onUpdate(form.name, form.description, hex, form.tagIds) }
                )
                Text("标签（可多选）", fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        val selected = tag.id in form.tagIds
                        LiquidGlassFilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) form.tagIds - tag.id else form.tagIds + tag.id
                                onUpdate(form.name, form.description, form.coverColor, next)
                            },
                            label = tag.name,
                            enabled = !form.submitting,
                            modifier = Modifier.testTag("sharing-tag-${tag.id}")
                        )
                    }
                }
                tagsError?.let {
                    Text("标签加载失败：$it；仍可不选标签提交。", color = MaterialTheme.colorScheme.error)
                }
                form.fieldErrors[ShareField.TAGS]?.let {
                    Text(it, color = MaterialTheme.colorScheme.error)
                }
                form.fieldErrors[ShareField.SOURCE]?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("sharing-source-error"))
                }
                form.serverError?.let {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .testTag("sharing-form-error")
                            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(14.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                if (publishing) {
                    Text(
                        "提交后进入待审核。服务失败时不会写入本地模板，也不会改动训练事实。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = onCancel,
                        enabled = !form.submitting,
                        modifier = Modifier.weight(1f).testTag("sharing-form-cancel")
                    )
                    LiquidGlassButton(
                        text = when {
                            form.submitting -> "正在提交…"
                            publishing -> "提交发布"
                            else -> "保存并重新审核"
                        },
                        onClick = onSubmit,
                        enabled = !form.submitting,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).testTag("sharing-form-submit")
                    )
                }
            }
    }
}

@Composable
private fun FieldSupport(error: String?, counter: String) {
    if (error != null) {
        Text(error, modifier = Modifier.testTag("sharing-field-error"))
    } else {
        Text(counter, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 封面色改为 6 色预设圆点点选；若历史记录的颜色不在预设里，额外把它作为当前色块保留，避免改色。 */
@Composable
private fun CoverColorPicker(
    current: String,
    enabled: Boolean,
    error: String?,
    onSelect: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val normalized = current.trim().uppercase()
    val custom = normalized.takeIf { it.matches(Regex("^#[0-9A-F]{6}$")) && it !in TEMPLATE_COLORS }
    Column(
        Modifier.fillMaxWidth().testTag("sharing-color-picker"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("封面色", style = MaterialTheme.typography.labelSmall, color = if (error != null) colors.error else colors.onSurfaceVariant)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            (listOfNotNull(custom) + TEMPLATE_COLORS).forEach { hex ->
                val selected = normalized == hex
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .then(if (selected) Modifier.border(2.dp, colors.onSurface, CircleShape) else Modifier)
                        .clickable(enabled = enabled) { onSelect(hex) }
                        .testTag("sharing-color-${hex.removePrefix("#")}")
                        .semantics { contentDescription = "封面色 $hex" },
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.size(if (selected) 30.dp else 34.dp).background(colorFromHex(hex), CircleShape))
                    if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
            }
        }
        FieldSupport(error, "点击色块选择封面色")
    }
}

@Composable
private fun InlineProblem(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    tag: String
) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag(tag)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
        LiquidGlassButton(text = action, onClick = onAction, compact = true)
    }
}

/** 状态徽标配色（底色 + 文字色）：浅橙待审核 / 青绿已上架 / 玫红异常态 / 灰未知，深浅主题都保持可读。 */
private fun statusColors(status: SharedTemplateStatus): Pair<Color, Color> {
    val accent = when (status) {
        SharedTemplateStatus.PENDING -> Color(0xFFD97A10)
        SharedTemplateStatus.APPROVED -> Color(0xFF0E9A76)
        SharedTemplateStatus.REJECTED,
        SharedTemplateStatus.OFFLINE,
        SharedTemplateStatus.HIDDEN -> Color(0xFFD23E66)
        SharedTemplateStatus.UNKNOWN -> Color(0xFF6B7280)
    }
    return accent.copy(alpha = 0.16f) to accent
}

/** 元信息行里的提交时间只保留「月-日 时:分」：2026-12-31T11:42:00 → 12-31 11:42。 */
private fun shortShareTime(raw: String): String {
    val normalized = raw.replace('T', ' ')
    return if (normalized.length >= 16) normalized.substring(5, 16) else normalized
}

private fun parseColor(raw: String, fallback: Color): Color = runCatching {
    Color(raw.toColorInt())
}.getOrDefault(fallback)
