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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.ui.TEMPLATE_COLORS
import com.fitnote.app.ui.colorFromHex
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.PrivateShareSheet
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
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
        onCopyShare = { id ->
            vm.shareText(id)?.let { clipboard.setText(AnnotatedString(it)) }
        },
        onDismissMessage = vm::dismissMessage,
        initialFocusId = initialFocusId,
        onSharePrivate = vm::sharePrivateLink,
        onDismissPrivateShare = vm::dismissPrivateShare,
        onCopyPrivateLink = {
            state.privateShare?.shareUrl?.let { clipboard.setText(AnnotatedString(it)) }
        },
        onCopyPrivateText = {
            vm.privateShareText()?.let { clipboard.setText(AnnotatedString(it)) }
        },
        onRevokePrivateLink = vm::revokePrivateLink,
        onRegeneratePrivateLink = vm::regeneratePrivateLink,
        onPublishRecord = vm::publishRecord,
        onRevokeRecord = vm::revokeRecord,
        onRegenerateRecordLink = vm::regenerateRecordLink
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
    onCopyShare: (Long) -> Unit,
    onDismissMessage: () -> Unit,
    initialFocusId: Long? = null,
    onSharePrivate: (String) -> Unit = {},
    onDismissPrivateShare: () -> Unit = {},
    onCopyPrivateLink: () -> Unit = {},
    onCopyPrivateText: () -> Unit = {},
    onRevokePrivateLink: () -> Unit = {},
    onRegeneratePrivateLink: () -> Unit = {},
    onPublishRecord: (Long) -> Unit = {},
    onRevokeRecord: (Long) -> Unit = {},
    onRegenerateRecordLink: (Long) -> Unit = {}
) {
    var keyword by rememberSaveable { mutableStateOf(state.keyword) }
    LaunchedEffect(state.keyword) { keyword = state.keyword }
    var subTab by rememberSaveable { mutableIntStateOf(if (initialFocusId != null) 1 else 0) }
    LaunchedEffect(initialFocusId) { if (initialFocusId != null) subTab = 1 }
    BackHandler(enabled = state.form != null || state.pendingOffline != null) {
        when {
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
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = chromeHeight + 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                overscrollEffect = pageOverscrollEffect
            ) {
                state.message?.let { message ->
                    item("message") { SharingMessage(message, state.messageIsError, onDismissMessage) }
                }
                if (subTab == 0) {
                item("publish-title") {
                    SectionTitle("从本地模板发布", "提交时保存当前模板快照，后续修改本地模板不会改写待审核分享。")
                }
                if (state.localLoading) {
                    item("local-loading") {
                        Row(
                            modifier = Modifier.testTag("sharing-local-loading"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.heightIn(min = 20.dp, max = 20.dp))
                            Text("正在读取本地模板…")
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
                            modifier = Modifier.testTag("sharing-local-empty")
                        )
                    }
                }
                items(state.localTemplates, key = { "local-${it.id}" }) { template ->
                    LocalTemplateShareCard(
                        template = template,
                        onPublish = { onBeginPublish(template.id) },
                        onSharePrivate = { onSharePrivate(template.id) }
                    )
                }
                } else {
                item("mine-title") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("我的分享", "待审核、已上架、驳回和下架状态均以服务器响应为准。")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassSearchField(
                                value = keyword,
                                onValueChange = { keyword = it },
                                placeholder = "搜索我的分享",
                                onSearch = { onSearch(keyword) },
                                modifier = Modifier.weight(1f),
                                inputModifier = Modifier.testTag("sharing-search-input")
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
                        if (state.keyword.isNotBlank()) {
                            LiquidGlassButton(
                                text = "清除搜索",
                                onClick = {
                                    keyword = ""
                                    onSearch("")
                                },
                                compact = true,
                                modifier = Modifier.testTag("sharing-search-clear")
                            )
                        }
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
                            modifier = Modifier.testTag("sharing-empty")
                        )
                    }
                }
                items(state.shares, key = { "share-${it.id}" }) { record ->
                    SharedTemplateCard(
                        record = record,
                        busy = state.busyShareId == record.id,
                        canCopy = record.status.canCopyShareInfo || record.isLinkOnly,
                        onEdit = { onBeginEdit(record.id) },
                        onCopy = { onCopyShare(record.id) },
                        onOffline = { onRequestOffline(record.id) },
                        onResubmit = { onResubmit(record.id) },
                        onPublish = { onPublishRecord(record.id) },
                        onRevoke = { onRevokeRecord(record.id) },
                        onRegenerate = { onRegenerateRecordLink(record.id) }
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
                    LiquidGlassButton(
                        text = "返回",
                        onClick = onBack,
                        compact = true,
                        modifier = Modifier.testTag("sharing-back")
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "发布与管理分享",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (state.signedIn) state.serverUrl else "本地使用不受登录状态影响",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (state.signedIn) {
                        val refreshing = if (subTab == 0) state.localLoading else state.sharesLoading
                        LiquidGlassButton(
                            text = if (refreshing) "刷新中" else "刷新",
                            onClick = { if (subTab == 0) onReload() else onRefresh() },
                            enabled = !refreshing,
                            compact = true,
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
        GlassDialog(visible = true, onDismissRequest = onCancelOffline) {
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
    state.privateShare?.let { share ->
        PrivateShareSheet(
            kindLabel = "模板",
            name = share.name,
            meta = "${share.actionCount} 个动作 · ${share.totalSets} 组",
            shareCode = share.shareCode,
            shareUrl = share.shareUrl,
            busy = state.privateShareBusy,
            onCopyLink = onCopyPrivateLink,
            onCopyText = onCopyPrivateText,
            onRevoke = onRevokePrivateLink,
            onRegenerate = onRegeneratePrivateLink,
            onDismiss = onDismissPrivateShare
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
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                blurRadius = 6.dp,
                refractionHeight = 20.dp,
                refractionAmount = 34.dp,
                shadowRadius = 14.dp,
                shadowOffsetY = 4.dp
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
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .testTag("sharing-message")
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                blurRadius = 4.dp,
                refractionHeight = 16.dp,
                refractionAmount = 26.dp,
                surfaceColor = tint.copy(alpha = 0.55f)
            )
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(message, Modifier.weight(1f).padding(vertical = 10.dp), color = foreground)
        LiquidGlassButton(text = "知道了", onClick = onDismiss, compact = true)
    }
}

@Composable
private fun SectionTitle(title: String, detail: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LocalTemplateShareCard(
    template: LocalShareTemplate,
    onPublish: () -> Unit,
    onSharePrivate: () -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-local-template-${template.id}")
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                blurRadius = 6.dp,
                refractionHeight = 20.dp,
                refractionAmount = 34.dp,
                shadowRadius = 14.dp,
                shadowOffsetY = 4.dp
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = parseColor(template.color, MaterialTheme.colorScheme.primary)
        ) {
            Spacer(Modifier.widthIn(min = 46.dp).heightIn(min = 46.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(template.name.ifBlank { "未命名模板" }, fontWeight = FontWeight.Bold)
            Text(
                "${template.actionCount} 个动作 · 目标 ${template.totalSets} 组",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LiquidGlassButton(
            text = "分享给朋友",
            onClick = onSharePrivate,
            tint = MaterialTheme.colorScheme.primary,
            compact = true,
            modifier = Modifier.testTag("sharing-private-${template.id}")
        )
        LiquidGlassButton(
            text = "发布",
            onClick = onPublish,
            compact = true,
            modifier = Modifier.testTag("sharing-publish-${template.id}")
        )
    }
}

@Composable
private fun SharedTemplateCard(
    record: SharedTemplateRecord,
    busy: Boolean,
    canCopy: Boolean,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onOffline: () -> Unit,
    onResubmit: () -> Unit,
    onPublish: () -> Unit = {},
    onRevoke: () -> Unit = {},
    onRegenerate: () -> Unit = {}
) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-record-${record.id}")
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(24.dp),
                blurRadius = 6.dp,
                refractionHeight = 20.dp,
                refractionAmount = 34.dp,
                depthEffect = true,
                shadowRadius = 14.dp,
                shadowOffsetY = 4.dp
            )
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    record.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (record.isLinkOnly) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    ) {
                        Text(
                            "仅链接可见",
                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp).testTag("sharing-visibility-${record.id}"),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor(record.status)
                ) {
                    Text(
                        record.status.label,
                        Modifier.padding(horizontal = 8.dp, vertical = 4.dp).testTag("sharing-status-${record.id}"),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            Text(
                record.description.ifBlank { "暂无介绍" },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "${record.actionCount} 个动作 · ${record.totalSets} 组 · 浏览 ${record.viewCount} · 下载 ${record.downloadCount}",
                style = MaterialTheme.typography.labelMedium
            )
            record.createTime?.let {
                Text("提交时间：${it.replace('T', ' ').take(16)}", style = MaterialTheme.typography.labelSmall)
            }
            if (record.status == SharedTemplateStatus.REJECTED ||
                record.status == SharedTemplateStatus.OFFLINE
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("sharing-reason-${record.id}")
                        .fitLiquidGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            blurRadius = 3.dp,
                            refractionHeight = 12.dp,
                            refractionAmount = 20.dp,
                            shadowEnabled = false,
                            surfaceColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.58f)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        "原因：${record.rejectReason ?: if (record.status == SharedTemplateStatus.OFFLINE) "分享已下架，可修改后重新提交审核" else "未提供原因"}",
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassButton(
                    text = "编辑",
                    onClick = onEdit,
                    enabled = !busy,
                    compact = true,
                    modifier = Modifier.weight(1f).testTag("sharing-edit-${record.id}")
                )
                when (record.status) {
                    SharedTemplateStatus.APPROVED -> LiquidGlassButton(
                        text = "复制分享信息",
                        onClick = onCopy,
                        enabled = canCopy && !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-copy-${record.id}")
                    )
                    SharedTemplateStatus.PENDING -> if (record.isLinkOnly) LiquidGlassButton(
                        text = "复制链接",
                        onClick = onCopy,
                        enabled = canCopy && !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-copy-${record.id}")
                    )
                    SharedTemplateStatus.HIDDEN -> Unit
                    SharedTemplateStatus.REJECTED,
                    SharedTemplateStatus.OFFLINE -> LiquidGlassButton(
                        text = if (busy) "提交中…" else "重新提交",
                        onClick = onResubmit,
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-resubmit-${record.id}")
                    )
                    else -> Unit
                }
            }
            if (record.isLinkOnly && record.status != SharedTemplateStatus.HIDDEN) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LiquidGlassButton(
                        text = "发布到广场",
                        onClick = onPublish,
                        enabled = !busy,
                        tint = MaterialTheme.colorScheme.primary,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-publish-record-${record.id}")
                    )
                    LiquidGlassButton(
                        text = "失效链接",
                        onClick = onRevoke,
                        enabled = !busy,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-revoke-record-${record.id}")
                    )
                    LiquidGlassButton(
                        text = "重新生成",
                        onClick = onRegenerate,
                        enabled = !busy,
                        compact = true,
                        modifier = Modifier.weight(1f).testTag("sharing-regen-record-${record.id}")
                    )
                }
            }
            if (record.status == SharedTemplateStatus.PENDING ||
                record.status == SharedTemplateStatus.APPROVED
            ) {
                if (!record.isLinkOnly) {
                LiquidGlassButton(
                    text = if (record.status == SharedTemplateStatus.PENDING) "撤回分享" else "下架分享",
                    onClick = onOffline,
                    enabled = !busy,
                    compact = true,
                    modifier = Modifier.align(Alignment.End).testTag("sharing-offline-${record.id}")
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
    val publishingRecord = form.mode == ShareFormMode.PUBLISH_RECORD
    GlassDialog(visible = true, onDismissRequest = { if (!form.submitting) onCancel() }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("sharing-form")
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    when {
                        publishing -> "发布本地模板"
                        publishingRecord -> "发布到广场"
                        else -> "编辑分享"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    when {
                        publishing -> "来源：${form.sourceName} · ${form.actionCount} 个动作 · ${form.totalSets} 组"
                        publishingRecord -> "来源：${form.sourceName} · ${form.actionCount} 个动作 · ${form.totalSets} 组。补齐展示信息后会显示在广场卡片与详情里，仅链接分享不受影响。"
                        else -> "分享编号 ${form.recordId}。保存后回到待审核，避免未经审核的修改直接出现在广场。"
                    },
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
                            .fitLiquidGlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                blurRadius = 3.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 20.dp,
                                shadowEnabled = false,
                                surfaceColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.58f)
                            )
                            .padding(10.dp)
                    ) {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
                if (publishing || publishingRecord) {
                    Text(
                        if (publishingRecord) "提交后进入审核（机审可直接上架，存疑进人工队列）；仅链接分享与已发链接不受影响。"
                        else "提交后进入待审核。服务失败时不会写入本地模板，也不会改动训练事实。",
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
                            publishing || publishingRecord -> "提交发布"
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
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(18.dp),
                blurRadius = 4.dp,
                refractionHeight = 16.dp,
                refractionAmount = 26.dp,
                surfaceColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
        LiquidGlassButton(text = action, onClick = onAction, compact = true)
    }
}

@Composable
private fun statusColor(status: SharedTemplateStatus): Color = when (status) {
    SharedTemplateStatus.PENDING -> MaterialTheme.colorScheme.tertiaryContainer
    SharedTemplateStatus.APPROVED -> Color(0xFFD9F7E6)
    SharedTemplateStatus.REJECTED,
    SharedTemplateStatus.OFFLINE,
    SharedTemplateStatus.HIDDEN -> MaterialTheme.colorScheme.errorContainer
    SharedTemplateStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant
}

private fun parseColor(raw: String, fallback: Color): Color = runCatching {
    Color(raw.toColorInt())
}.getOrDefault(fallback)
