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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassMoreMenuButton
import com.fitnote.app.ui.components.GlassMoreMenuItem
import com.fitnote.app.ui.components.GlassMoreMenuStyle
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TextShareSheet
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.fitFlatCardSurface
import com.fitnote.app.ui.components.rememberGlassMoreMenuState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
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
        onCopyTextShare = {
            state.textShare?.text?.let { clipboard.setText(AnnotatedString(it)) }
        },
        onDismissMessage = vm::dismissMessage,
        onOpenTextShare = vm::openTextShare,
        onDismissTextShare = vm::dismissTextShare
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
    onCopyTextShare: () -> Unit = {},
    onDismissMessage: () -> Unit,
    onOpenTextShare: () -> Unit = {},
    onDismissTextShare: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    var searchInput by rememberSaveable { mutableStateOf(state.keyword) }
    LaunchedEffect(state.keyword) { searchInput = state.keyword }
    // 表单/下架确认/文本分享弹窗打开时，系统返回键先关弹窗而不是退出页面。
    BackHandler(enabled = state.form != null || state.pendingOffline != null || state.textShare != null) {
        when {
            state.textShare != null -> onDismissTextShare()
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
                    // 搜索框与「搜索」按钮同高 44dp：搜索框用紧凑胶囊搜索栏（无悬浮 label），按钮固定同高。
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassSearchField(
                            value = searchInput,
                            onValueChange = { searchInput = it },
                            placeholder = "搜索我的分享",
                            onSearch = { onSearch(searchInput) },
                            modifier = Modifier.weight(1f),
                            inputModifier = Modifier.testTag("sharing-search-input"),
                            height = 44.dp,
                            leadingIconRes = R.drawable.ic_search,
                            showClear = searchInput.isNotEmpty() || state.keyword.isNotBlank(),
                            clearContentDescription = "清除搜索",
                            clearTestTag = "sharing-search-clear",
                            onClear = {
                                searchInput = ""
                                if (state.keyword.isNotBlank()) onSearch("")
                            }
                        )
                        LiquidGlassButton(
                            "搜索",
                            onClick = { onSearch(searchInput) },
                            compact = true,
                            modifier = Modifier.height(44.dp).testTag("sharing-search-submit")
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
                            onRequestOffline = { onRequestOffline(record.id) }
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
                        "文本分享",
                        onClick = onOpenTextShare,
                        compact = true,
                        modifier = Modifier.testTag("sharing-text-local")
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
            GlassDialogV4(visible = true, onDismissRequest = onCancelOffline) {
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

        state.textShare?.let { share ->
            TextShareSheet(
                kindLabel = "计划",
                name = share.name,
                meta = share.meta,
                text = share.text,
                onCopy = onCopyTextShare,
                onDismiss = onDismissTextShare
            )
        }

        state.message?.let { message ->
            GlassDialogV4(visible = true, onDismissRequest = onDismissMessage) {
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

/** 计划分享卡片「更多」菜单里的一条动作；主操作直接放在卡片上，其余动作收进 ⋯。 */
private class PlanShareMoreAction(
    val label: String,
    val destructive: Boolean,
    val divider: Boolean,
    val onClick: () -> Unit
)

private val PlanShareMoreMenuStyle = GlassMoreMenuStyle(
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
private fun MyShareCard(
    record: MyPlanRecord,
    busy: Boolean,
    onBeginEdit: () -> Unit,
    onResubmit: () -> Unit,
    onRequestOffline: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val status = record.status
    val menuState = rememberGlassMoreMenuState()

    // 与模板分享页同一规则：只保留广场渠道。已驳回/已下架给「重新提交」，其余给「编辑」；
    // 待审/已上架可从 ⋯ 撤回或下架。
    val primaryIsEdit = !(status == PlanShareStatus.REJECTED || status == PlanShareStatus.OFFLINE)
    val primaryLabel = when {
        !primaryIsEdit -> if (busy) "提交中…" else "重新提交"
        else -> "编辑"
    }
    val primaryTag = if (!primaryIsEdit) "sharing-resubmit-${record.id}" else "sharing-edit-${record.id}"
    val primaryAction = if (!primaryIsEdit) onResubmit else onBeginEdit

    val moreActions = buildList {
        if (!primaryIsEdit) {
            add(PlanShareMoreAction("编辑", destructive = false, divider = false, onClick = onBeginEdit))
        }
        if (status == PlanShareStatus.PENDING || status == PlanShareStatus.APPROVED) {
            add(
                PlanShareMoreAction(
                    label = if (status == PlanShareStatus.PENDING) "撤回分享" else "下架分享",
                    destructive = true,
                    divider = !primaryIsEdit,
                    onClick = onRequestOffline
                )
            )
        }
    }

    // 紧凑行：① 色块 + 名称 + 徽标；② 一行 meta + 细日程色条；③ 右下角主按钮 + ⋯。
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("sharing-card-${record.id}")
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
                color = colorFromHex(record.coverColor, colors.primary),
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
            val accent = statusAccent(status)
            PlanStatusChip(
                text = status.label,
                container = accent.copy(alpha = 0.16f),
                content = accent,
                modifier = Modifier.testTag("sharing-status-${record.id}")
            )
        }
        Text(
            "${record.modeLabel} · 动作 ${record.actionCount} · 组数 ${record.totalSets} · 下载 ${record.downloadCount}",
            Modifier.padding(start = 44.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (record.dayStrip.isNotEmpty()) {
            PlanStrip(
                record.dayStrip,
                highlightDays = record.rejectDays.toSet(),
                modifier = Modifier.padding(start = 44.dp, top = 2.dp),
                barHeight = 6.dp
            )
        }
        record.rejectReason?.let { reason ->
            Text(
                if (status == PlanShareStatus.OFFLINE) "下架原因：$reason" else "驳回理由：$reason",
                Modifier
                    .padding(start = 44.dp, top = 2.dp)
                    .testTag("sharing-reject-reason-${record.id}"),
                color = colors.error,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (record.rejectDays.isNotEmpty()) {
                Text(
                    "涉及天数：第 ${record.rejectDays.joinToString("、")} 天",
                    Modifier
                        .padding(start = 44.dp)
                        .testTag("sharing-reject-days-${record.id}"),
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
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
                    style = PlanShareMoreMenuStyle,
                    state = menuState,
                    modifier = Modifier.testTag("sharing-more-${record.id}")
                )
            }
        }
    }
}
@Composable
private fun PlanStatusChip(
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

/** 状态徽标配色：与模板分享页一致（浅橙待审核 / 青绿已上架 / 玫红异常态 / 灰未知）。 */
private fun statusAccent(status: PlanShareStatus): Color = when (status) {
    PlanShareStatus.PENDING -> Color(0xFFD97A10)
    PlanShareStatus.APPROVED -> Color(0xFF0E9A76)
    PlanShareStatus.REJECTED,
    PlanShareStatus.OFFLINE,
    PlanShareStatus.HIDDEN -> Color(0xFFD23E66)
    PlanShareStatus.UNKNOWN -> Color(0xFF6B7280)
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

    GlassDialogV4(visible = true, onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).testTag("plan-share-form"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (publishing) "发布到广场" else "修改展示信息",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )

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
                    if (form.mode == ShareFormMode.PUBLISH) "提交发布" else "保存修改",
                    onClick = onSubmit,
                    modifier = Modifier.weight(1f).testTag("plan-share-submit"),
                    enabled = !form.submitting
                )
            }
        }
    }
}
