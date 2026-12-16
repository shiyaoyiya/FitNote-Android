package com.fitnote.app.community

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.account.AccountUiState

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
        onDismissMessage = vm::dismissMessage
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
    onDismissMessage: () -> Unit
) {
    var keyword by rememberSaveable { mutableStateOf(state.keyword) }
    LaunchedEffect(state.keyword) { keyword = state.keyword }
    BackHandler(enabled = state.form != null || state.pendingOffline != null) {
        when {
            state.pendingOffline != null -> onCancelOffline()
            state.form != null -> onCancelForm()
        }
    }

    Column(Modifier.fillMaxSize().testTag("template-sharing-screen")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("sharing-back")) {
                Text("返回")
            }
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
                TextButton(
                    onClick = onRefresh,
                    enabled = !state.sharesLoading,
                    modifier = Modifier.testTag("sharing-refresh")
                ) { Text(if (state.sharesLoading) "刷新中" else "刷新") }
            }
        }

        if (state.requiresLogin) {
            SignInRequired(onLogin)
        } else {
            state.message?.let { message ->
                SharingMessage(message, state.messageIsError, onDismissMessage)
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("sharing-list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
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
                    LocalTemplateShareCard(template) { onBeginPublish(template.id) }
                }

                item("mine-title") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("我的分享", "待审核、已上架、驳回和下架状态均以服务器响应为准。")
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = keyword,
                                onValueChange = { keyword = it },
                                modifier = Modifier.weight(1f).testTag("sharing-search-input"),
                                label = { Text("搜索我的分享") },
                                singleLine = true
                            )
                            Button(
                                onClick = { onSearch(keyword) },
                                enabled = !state.sharesLoading,
                                modifier = Modifier.testTag("sharing-search-submit")
                            ) { Text("搜索") }
                        }
                        if (state.keyword.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    keyword = ""
                                    onSearch("")
                                },
                                modifier = Modifier.testTag("sharing-search-clear")
                            ) { Text("清除搜索") }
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
                        canCopy = record.status.canCopyShareInfo,
                        onEdit = { onBeginEdit(record.id) },
                        onCopy = { onCopyShare(record.id) },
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
                        OutlinedButton(
                            onClick = onLoadMore,
                            enabled = !state.loadingMore,
                            modifier = Modifier.fillMaxWidth().testTag("sharing-load-more")
                        ) { Text(if (state.loadingMore) "加载中…" else "加载更多") }
                    }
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
        AlertDialog(
            onDismissRequest = onCancelOffline,
            title = { Text("下架这份分享？") },
            text = {
                Text(
                    "将下架“${record.name}”的广场分享。只影响服务端分享状态，不会删除或修改本地原模板、训练记录和备份。"
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmOffline,
                    enabled = state.busyShareId == null,
                    modifier = Modifier.testTag("sharing-offline-confirm")
                ) { Text(if (state.busyShareId == record.id) "正在下架…" else "确认下架") }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelOffline,
                    enabled = state.busyShareId == null,
                    modifier = Modifier.testTag("sharing-offline-cancel")
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SignInRequired(onLogin: () -> Unit) {
    Surface(
        Modifier.fillMaxWidth().padding(18.dp).testTag("sharing-login-prompt"),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("登录后才能发布和管理分享", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "发布、编辑和下架需要账号。未登录时仍可照常训练、管理本地模板和使用本地备份。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth().testTag("sharing-login-button")
            ) { Text("去登录账号") }
        }
    }
}

@Composable
private fun SharingMessage(message: String, isError: Boolean, onDismiss: () -> Unit) {
    val background = if (isError) MaterialTheme.colorScheme.errorContainer
    else MaterialTheme.colorScheme.primaryContainer
    val foreground = if (isError) MaterialTheme.colorScheme.onErrorContainer
    else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).testTag("sharing-message"),
        shape = RoundedCornerShape(16.dp),
        color = background
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(message, Modifier.weight(1f).padding(vertical = 12.dp), color = foreground)
            TextButton(onClick = onDismiss) { Text("知道了", color = foreground) }
        }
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
private fun LocalTemplateShareCard(template: LocalShareTemplate, onPublish: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().testTag("sharing-local-template-${template.id}")
    ) {
        Row(
            Modifier.fillMaxWidth().padding(14.dp),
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
            Button(
                onClick = onPublish,
                modifier = Modifier.testTag("sharing-publish-${template.id}")
            ) { Text("发布") }
        }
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
    onResubmit: () -> Unit
) {
    Card(Modifier.fillMaxWidth().testTag("sharing-record-${record.id}")) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    record.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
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
                Surface(
                    Modifier.fillMaxWidth().testTag("sharing-reason-${record.id}"),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        "原因：${record.rejectReason ?: if (record.status == SharedTemplateStatus.OFFLINE) "分享已下架，可修改后重新提交审核" else "未提供原因"}",
                        Modifier.padding(10.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("sharing-edit-${record.id}")
                ) { Text("编辑") }
                when (record.status) {
                    SharedTemplateStatus.APPROVED -> Button(
                        onClick = onCopy,
                        enabled = canCopy && !busy,
                        modifier = Modifier.weight(1f).testTag("sharing-copy-${record.id}")
                    ) { Text("复制分享信息") }
                    SharedTemplateStatus.REJECTED,
                    SharedTemplateStatus.OFFLINE -> Button(
                        onClick = onResubmit,
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("sharing-resubmit-${record.id}")
                    ) { Text(if (busy) "提交中…" else "重新提交") }
                    else -> Unit
                }
            }
            if (record.status == SharedTemplateStatus.PENDING ||
                record.status == SharedTemplateStatus.APPROVED
            ) {
                TextButton(
                    onClick = onOffline,
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.End).testTag("sharing-offline-${record.id}")
                ) { Text(if (record.status == SharedTemplateStatus.PENDING) "撤回分享" else "下架分享") }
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
    Dialog(onDismissRequest = { if (!form.submitting) onCancel() }) {
        Surface(
            Modifier.fillMaxWidth().widthIn(max = 620.dp).testTag("sharing-form"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (publishing) "发布本地模板" else "编辑分享",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (publishing) "来源：${form.sourceName} · ${form.actionCount} 个动作 · ${form.totalSets} 组"
                    else "分享编号 ${form.recordId}。保存后回到待审核，避免未经审核的修改直接出现在广场。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = form.name,
                    onValueChange = { onUpdate(it, form.description, form.coverColor, form.tagIds) },
                    modifier = Modifier.fillMaxWidth().testTag("sharing-name-input"),
                    label = { Text("分享名称") },
                    isError = form.fieldErrors.containsKey(ShareField.NAME),
                    supportingText = {
                        FieldSupport(form.fieldErrors[ShareField.NAME], "${form.name.length}/50")
                    },
                    enabled = !form.submitting,
                    singleLine = true
                )
                OutlinedTextField(
                    value = form.description,
                    onValueChange = { onUpdate(form.name, it, form.coverColor, form.tagIds) },
                    modifier = Modifier.fillMaxWidth().testTag("sharing-description-input"),
                    label = { Text("模板介绍") },
                    isError = form.fieldErrors.containsKey(ShareField.DESCRIPTION),
                    supportingText = {
                        FieldSupport(form.fieldErrors[ShareField.DESCRIPTION], "${form.description.length}/2000")
                    },
                    enabled = !form.submitting,
                    minLines = 3,
                    maxLines = 6
                )
                OutlinedTextField(
                    value = form.coverColor,
                    onValueChange = { onUpdate(form.name, form.description, it, form.tagIds) },
                    modifier = Modifier.fillMaxWidth().testTag("sharing-color-input"),
                    label = { Text("封面色") },
                    placeholder = { Text("#378BFF") },
                    isError = form.fieldErrors.containsKey(ShareField.COVER_COLOR),
                    supportingText = { FieldSupport(form.fieldErrors[ShareField.COVER_COLOR], "格式 #RRGGBB") },
                    enabled = !form.submitting,
                    singleLine = true
                )
                Text("标签（可多选）", fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        val selected = tag.id in form.tagIds
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) form.tagIds - tag.id else form.tagIds + tag.id
                                onUpdate(form.name, form.description, form.coverColor, next)
                            },
                            label = { Text(tag.name) },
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
                    Surface(
                        Modifier.fillMaxWidth().testTag("sharing-form-error"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(
                            it,
                            Modifier.padding(10.dp),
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
                    OutlinedButton(
                        onClick = onCancel,
                        enabled = !form.submitting,
                        modifier = Modifier.weight(1f).testTag("sharing-form-cancel")
                    ) { Text("取消") }
                    Button(
                        onClick = onSubmit,
                        enabled = !form.submitting,
                        modifier = Modifier.weight(1f).testTag("sharing-form-submit")
                    ) {
                        Text(
                            when {
                                form.submitting -> "正在提交…"
                                publishing -> "提交发布"
                                else -> "保存并重新审核"
                            }
                        )
                    }
                }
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

@Composable
private fun InlineProblem(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    tag: String
) {
    Surface(
        Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
private fun statusColor(status: SharedTemplateStatus): Color = when (status) {
    SharedTemplateStatus.PENDING -> MaterialTheme.colorScheme.tertiaryContainer
    SharedTemplateStatus.APPROVED -> Color(0xFFD9F7E6)
    SharedTemplateStatus.REJECTED,
    SharedTemplateStatus.OFFLINE -> MaterialTheme.colorScheme.errorContainer
    SharedTemplateStatus.UNKNOWN -> MaterialTheme.colorScheme.surfaceVariant
}

private fun parseColor(raw: String, fallback: Color): Color = runCatching {
    Color(raw.toColorInt())
}.getOrDefault(fallback)
