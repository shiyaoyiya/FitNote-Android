package com.fitnote.app.planshare

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.PrivateShareSheet
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.colorFromHex
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Composable
fun PlanSharingRoute(
    accountState: AccountUiState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    autoPublish: Boolean = false,
    initialFocusId: Long? = null,
    initialFocusLabel: String = "",
    vm: PlanSharingViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(accountState.serverUrl, accountState.session) {
        vm.bindAccount(accountState.serverUrl, accountState.session)
    }
    LaunchedEffect(vm) { vm.start() }
    LaunchedEffect(autoPublish) {
        if (autoPublish) vm.beginPublish()
    }
    // 从站内通知点进来：按通知里的计划名过滤，快速定位到被下架的那条分享。
    LaunchedEffect(initialFocusId, initialFocusLabel, accountState.serverUrl, accountState.session) {
        if (initialFocusId != null && initialFocusLabel.isNotBlank() &&
            accountState.session is SessionState.Authenticated
        ) {
            vm.search(initialFocusLabel)
        }
    }
    val clipboard = LocalClipboardManager.current
    PlanSharingScreen(
        state = state,
        signedIn = accountState.session is SessionState.Authenticated,
        onBack = onBack,
        onLogin = onLogin,
        onSearch = vm::search,
        onRefresh = vm::refresh,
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
        onUnpublishRecord = vm::unpublishRecord,
        onRevokeRecord = vm::revokeRecord,
        onRegenerateRecordLink = vm::regenerateRecordLink
    )
}

@Composable
fun PlanSharingScreen(
    state: PlanSharingUiState,
    signedIn: Boolean,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onSearch: (String) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onBeginPublish: () -> Unit,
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
    onSharePrivate: () -> Unit = {},
    onDismissPrivateShare: () -> Unit = {},
    onCopyPrivateLink: () -> Unit = {},
    onCopyPrivateText: () -> Unit = {},
    onRevokePrivateLink: () -> Unit = {},
    onRegeneratePrivateLink: () -> Unit = {},
    onPublishRecord: (Long) -> Unit = {},
    onUnpublishRecord: (Long) -> Unit = {},
    onRevokeRecord: (Long) -> Unit = {},
    onRegenerateRecordLink: (Long) -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    var searchInput by rememberSaveable { mutableStateOf(state.keyword) }
    LaunchedEffect(state.keyword) { searchInput = state.keyword }
    // 表单/下架确认弹窗打开时，系统返回键先关弹窗而不是退出页面。
    BackHandler(enabled = state.form != null || state.pendingOffline != null || state.privateShare != null) {
        when {
            state.privateShare != null -> onDismissPrivateShare()
            state.pendingOffline != null -> onCancelOffline()
            state.form != null -> onCancelForm()
        }
    }
    val pageDark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()

    Box(Modifier.fillMaxSize().testTag("plan-sharing-screen")) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("plan-sharing-list"),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 14.dp, end = 14.dp,
                top = chromeHeight + 8.dp,
                bottom = bottomInset + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            overscrollEffect = pageOverscrollEffect
        ) {

            if (!signedIn) {
                item("sharing-login") {
                    GlassPanel(Modifier.fillMaxWidth()) {
                        Text("登录后才能发布和管理计划分享。", color = colors.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        LiquidGlassButton("去登录", onClick = onLogin, modifier = Modifier.fillMaxWidth())
                    }
                }
            } else {
                item("sharing-search") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassInputField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            label = "搜索我的分享",
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            inputModifier = Modifier.testTag("sharing-search-input")
                        )
                        LiquidGlassButton(
                            "搜索",
                            onClick = { onSearch(searchInput) },
                            compact = true,
                            modifier = Modifier.testTag("sharing-search-submit")
                        )
                    }
                }

                when {
                    state.sharesLoading && state.shares.isEmpty() -> item("sharing-loading") {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator()
                            Text("正在加载我的分享…")
                        }
                    }

                    state.shares.isEmpty() && state.sharesError == null -> item("sharing-empty") {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Text("还没有发布过计划。", fontWeight = FontWeight.SemiBold)
                            Text("点击「从本地计划发布」，把当前分化计划分享到广场。", color = colors.onSurfaceVariant)
                        }
                    }

                    else -> itemsIndexed(state.shares, key = { _, record -> record.id }) { _, record ->
                        MyShareCard(
                            record = record,
                            busy = state.busyShareId == record.id,
                            onBeginEdit = { onBeginEdit(record.id) },
                            onResubmit = { onResubmit(record.id) },
                            onRequestOffline = { onRequestOffline(record.id) },
                            onCopyShare = { onCopyShare(record.id) },
                            onPublish = { onPublishRecord(record.id) },
                            onUnpublish = { onUnpublishRecord(record.id) },
                            onRevoke = { onRevokeRecord(record.id) },
                            onRegenerate = { onRegenerateRecordLink(record.id) }
                        )
                    }
                }

                state.sharesError?.let { error ->
                    item("sharing-error") {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Text("加载失败", fontWeight = FontWeight.SemiBold)
                            Text(error, color = colors.onSurfaceVariant)
                            Spacer(Modifier.height(8.dp))
                            LiquidGlassButton("重试", onClick = onRefresh, compact = true)
                        }
                    }
                }

                if (state.loadingMore) {
                    item("sharing-more") {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.width(22.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("正在加载更多…")
                        }
                    }
                } else if (state.hasMore) {
                    item("sharing-more-btn") {
                        LiquidGlassButton("加载更多", onClick = onLoadMore, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        }

        // 顶栏（返回 + 标题 + 从本地计划发布）悬浮在状态栏下方，列表从下面滚过（与模板分享页一致）。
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
                        "我的计划分享",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    LiquidGlassButton(
                        "分享给朋友",
                        onClick = onSharePrivate,
                        compact = true,
                        modifier = Modifier.testTag("sharing-private-local")
                    )
                    LiquidGlassButton(
                        "从本地计划发布",
                        onClick = onBeginPublish,
                        compact = true,
                        modifier = Modifier.testTag("sharing-publish-local")
                    )
                }
            }
        }

        state.form?.let { form ->
            PlanShareFormDialog(
                form = form,
                tags = state.tags,
                onUpdateFields = onUpdateFields,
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
                    Text("下架这份计划？", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "「${record.name}」下架后其他用户将无法再查看和导入；本地原计划和训练记录不受影响。",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LiquidGlassButton(
                            "取消",
                            onClick = onCancelOffline,
                            modifier = Modifier.weight(1f).testTag("sharing-offline-cancel")
                        )
                        LiquidGlassButton(
                            "确认下架",
                            onClick = onConfirmOffline,
                            modifier = Modifier.weight(1f).testTag("sharing-offline-confirm"),
                            tint = colors.error
                        )
                    }
                }
            }
        }

        state.privateShare?.let { share ->
            PrivateShareSheet(
                kindLabel = "计划",
                name = share.name,
                meta = if (share.length > 0) {
                    "${share.length} 天 · ${share.actionCount} 个动作 · ${share.totalSets} 组"
                } else {
                    "${share.actionCount} 个动作 · ${share.totalSets} 组"
                },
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

        state.message?.let { message ->
            GlassDialog(visible = true, onDismissRequest = onDismissMessage) {
                Column(
                    Modifier.fillMaxWidth().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 纯提示弹窗：右上角 × 关闭（沿用原「好的」按钮的 testTag），底部不再保留文字按钮。
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (state.messageIsError) "操作失败" else "提示",
                            Modifier.weight(1f),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge
                        )
                        DialogCloseIcon(
                            onClick = onDismissMessage,
                            modifier = Modifier.testTag("sharing-message-dismiss")
                        )
                    }
                    Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("sharing-message-text"))
                }
            }
        }
    }
}

@Composable
private fun MyShareCard(
    record: MyPlanRecord,
    busy: Boolean,
    onBeginEdit: () -> Unit,
    onResubmit: () -> Unit,
    onRequestOffline: () -> Unit,
    onCopyShare: () -> Unit,
    onPublish: () -> Unit = {},
    onUnpublish: () -> Unit = {},
    onRevoke: () -> Unit = {},
    onRegenerate: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    GlassPanel(Modifier.fillMaxWidth().testTag("sharing-card-${record.id}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                record.name,
                Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            StatusBadge(record.status, Modifier.testTag("sharing-status-${record.id}"))
            if (record.isLinkOnly) {
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.primary.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("sharing-visibility-${record.id}")
                ) {
                    Text("仅链接可见", color = colors.primary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text(record.modeLabel, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        PlanStrip(record.dayStrip, highlightDays = record.rejectDays.toSet())
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("动作 ${record.actionCount} · 组数 ${record.totalSets}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            Text("下载 ${record.downloadCount}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        record.rejectReason?.let { reason ->
            Text(
                if (record.status == PlanShareStatus.OFFLINE) "下架原因：$reason" else "驳回理由：$reason",
                color = colors.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("sharing-reject-reason-${record.id}")
            )
            if (record.rejectDays.isNotEmpty()) {
                Text(
                    "涉及天数：第 ${record.rejectDays.joinToString("、")} 天",
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("sharing-reject-days-${record.id}")
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidGlassButton(
                "编辑",
                onClick = onBeginEdit,
                compact = true,
                enabled = !busy,
                modifier = Modifier.testTag("sharing-edit-${record.id}")
            )
            if (record.status == PlanShareStatus.REJECTED || record.status == PlanShareStatus.OFFLINE) {
                LiquidGlassButton(
                    "重提",
                    onClick = onResubmit,
                    compact = true,
                    enabled = !busy,
                    modifier = Modifier.testTag("sharing-resubmit-${record.id}")
                )
            }
            if (record.status == PlanShareStatus.PENDING || record.status == PlanShareStatus.APPROVED) {
                LiquidGlassButton(
                    "下架",
                    onClick = onRequestOffline,
                    compact = true,
                    enabled = !busy,
                    tint = colors.error,
                    modifier = Modifier.testTag("sharing-offline-${record.id}")
                )
            }
            Spacer(Modifier.weight(1f))
            LiquidGlassButton(
                "复制链接",
                onClick = onCopyShare,
                compact = true,
                modifier = Modifier.testTag("sharing-copy-${record.id}")
            )
        }
        if (record.isLinkOnly && record.status != PlanShareStatus.HIDDEN) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassButton(
                    "发布到广场",
                    onClick = onPublish,
                    compact = true,
                    enabled = !busy,
                    tint = colors.primary,
                    modifier = Modifier.testTag("sharing-publish-record-${record.id}")
                )
                LiquidGlassButton(
                    "失效链接",
                    onClick = onRevoke,
                    compact = true,
                    enabled = !busy,
                    modifier = Modifier.testTag("sharing-revoke-record-${record.id}")
                )
                LiquidGlassButton(
                    "重新生成",
                    onClick = onRegenerate,
                    compact = true,
                    enabled = !busy,
                    modifier = Modifier.testTag("sharing-regen-record-${record.id}")
                )
            }
        }
        if (!record.isLinkOnly && record.status == PlanShareStatus.APPROVED) {
            LiquidGlassButton(
                "撤回广场",
                onClick = onUnpublish,
                compact = true,
                enabled = !busy,
                modifier = Modifier.testTag("sharing-unpublish-record-${record.id}")
            )
        }
    }
}

@Composable
private fun StatusBadge(status: PlanShareStatus, modifier: Modifier = Modifier) {
    val color = when (status) {
        PlanShareStatus.PENDING -> Color(0xFFF59E42)
        PlanShareStatus.APPROVED -> Color(0xFF18B68C)
        PlanShareStatus.REJECTED -> Color(0xFFE56388)
        PlanShareStatus.OFFLINE -> Color(0xFF8A8F98)
        PlanShareStatus.HIDDEN -> Color(0xFFE56388)
        PlanShareStatus.UNKNOWN -> Color(0xFF8A8F98)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(status.label, color = color, style = MaterialTheme.typography.bodySmall)
    }
}

private val PRESET_COLORS = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")

@Composable
private fun PlanShareFormDialog(
    form: PlanShareForm,
    tags: List<PlanTag>,
    onUpdateFields: (String, String, String, List<Long>) -> Unit,
    onCancel: () -> Unit,
    onSubmit: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val nameError = form.fieldErrors[ShareField.NAME]
    val descriptionError = form.fieldErrors[ShareField.DESCRIPTION]
    val colorError = form.fieldErrors[ShareField.COVER_COLOR]
    val tagError = form.fieldErrors[ShareField.TAGS]
    val publishing = form.mode == ShareFormMode.PUBLISH
    val publishingRecord = form.mode == ShareFormMode.PUBLISH_RECORD
    GlassDialog(visible = true, onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).testTag("plan-share-form"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                when {
                    publishing -> "发布计划分享"
                    publishingRecord -> "发布到广场"
                    else -> "修改展示信息"
                },
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
            if (publishingRecord) {
                Text(
                    "来源：${form.sourceName}。补齐展示信息后会显示在广场卡片与详情里，仅链接分享不受影响。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            form.frozenSnapshot?.let { snapshot ->
                GlassPanel(Modifier.fillMaxWidth()) {
                    Text("将要分享的内容（已冻结）", fontWeight = FontWeight.SemiBold)
                    Text(
                        "${if (snapshot.mode == "weekly") "周" else "循环"}计划 · ${snapshot.length} 天 · " +
                            "动作 ${snapshot.actionCount} · 组数 ${snapshot.totalSets}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    snapshot.days.forEach { day ->
                        Text(
                            "第 ${day.day} 天：" + if (day.isTraining) {
                                val actions = day.actions.joinToString("、") { "${it.name}×${it.targetSets}" }
                                "${day.templateName}（$actions）"
                            } else "休息日",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            GlassInputField(
                value = form.name,
                onValueChange = { onUpdateFields(it, form.description, form.coverColor, form.tagIds) },
                label = "名称（≤50）",
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) } },
                inputModifier = Modifier.testTag("plan-share-name")
            )
            GlassInputField(
                value = form.description,
                onValueChange = { onUpdateFields(form.name, it, form.coverColor, form.tagIds) },
                label = "描述（≤2000）",
                minLines = 3,
                isError = descriptionError != null,
                supportingText = descriptionError?.let { { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) } },
                inputModifier = Modifier.testTag("plan-share-desc")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("封面色", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PRESET_COLORS.forEach { preset ->
                        val selected = form.coverColor.equals(preset, ignoreCase = true)
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colorFromHex(preset))
                                .width(32.dp)
                                .height(32.dp)
                                .clickable { onUpdateFields(form.name, form.description, preset, form.tagIds) }
                                .testTag("plan-share-color-$preset"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                colorError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
            }

            if (tags.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("标签", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tags.forEach { tag ->
                            val selected = form.tagIds.contains(tag.id)
                            LiquidGlassFilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) form.tagIds - tag.id else form.tagIds + tag.id
                                    onUpdateFields(form.name, form.description, form.coverColor, next)
                                },
                                label = tag.name,
                                modifier = Modifier.testTag("plan-share-tag-${tag.id}")
                            )
                        }
                    }
                    tagError?.let { Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall) }
                }
            }

            if (publishingRecord) {
                Text(
                    "提交后进入审核（机审可直接上架，存疑进人工队列）；仅链接分享不受影响。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }

            form.serverError?.let {
                Text(it, color = colors.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidGlassButton(
                    "取消",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).testTag("plan-share-cancel"),
                    enabled = !form.submitting
                )
                LiquidGlassButton(
                    if (form.mode == ShareFormMode.PUBLISH) "提交分享" else if (form.mode == ShareFormMode.PUBLISH_RECORD) "提交发布" else "保存修改",
                    onClick = onSubmit,
                    modifier = Modifier.weight(1f).testTag("plan-share-submit"),
                    enabled = !form.submitting
                )
            }
        }
    }
}
