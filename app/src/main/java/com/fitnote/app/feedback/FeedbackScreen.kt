package com.fitnote.app.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.Panel
import com.fitnote.app.ui.ScreenTitle
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

@Composable
fun FeedbackRoute(
    accountState: SessionState,
    vm: FeedbackViewModel,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    initialFocusId: Long? = null
) {
    val state by vm.state.collectAsStateWithLifecycle()
    FeedbackScreen(
        accountState = accountState,
        state = state,
        onIdentityChanged = vm::onIdentityChanged,
        initialFocusId = initialFocusId,
        onBack = onBack,
        onLogin = onLogin,
        onCategoryChange = vm::updateCategory,
        onTitleChange = vm::updateTitle,
        onContentChange = vm::updateContent,
        onSubmit = vm::submit,
        onVerify = vm::verifyUncertainSubmission,
        onRefresh = vm::refresh,
        onLoadMore = vm::loadMore
    )
}

@Composable
fun FeedbackScreen(
    accountState: SessionState,
    state: FeedbackUiState,
    onIdentityChanged: (String?) -> Unit,
    initialFocusId: Long? = null,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onCategoryChange: (Int) -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVerify: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit
) {
    val account = (accountState as? SessionState.Authenticated)?.session
    val identity = account?.let {
        "${it.serverUrl}|${it.user.id ?: it.user.username}"
    }
    LaunchedEffect(identity) { onIdentityChanged(identity) }
    var tab by rememberSaveable(identity, initialFocusId) {
        mutableIntStateOf(if (initialFocusId != null) 1 else 0)
    }
    var expandedId by rememberSaveable(identity) { mutableStateOf<Long?>(null) }
    LaunchedEffect(state.submit) {
        if (state.submit is FeedbackSubmitState.Success) tab = 1
    }
    LaunchedEffect(identity, initialFocusId, state.items) {
        if (initialFocusId != null && state.items.any { it.id == initialFocusId }) {
            tab = 1
            expandedId = initialFocusId
        }
    }

    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("feedback-screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        overscrollEffect = pageOverscrollEffect
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassButton(text = "返回", onClick = onBack, compact = true)
            }
        }
        item {
            ScreenTitle("反馈与建议", "提交问题或建议，并查看官方处理进度")
        }
        when (accountState) {
            SessionState.Restoring -> item {
                Panel(Modifier.fillMaxWidth()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("正在恢复加密账号会话…")
                }
            }
            is SessionState.SignedOut -> item {
                SignedOutGuide(onLogin)
            }
            is SessionState.Authenticated -> {
                item {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassFilterChip(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            label = "提交反馈",
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassFilterChip(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            label = "我的反馈",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            accountState.session.user.username.ifBlank { "已登录" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (tab == 0) {
                    item {
                        SubmissionPanel(
                            state = state,
                            onCategoryChange = onCategoryChange,
                            onTitleChange = onTitleChange,
                            onContentChange = onContentChange,
                            onSubmit = onSubmit,
                            onVerify = onVerify,
                            onLogin = onLogin
                        )
                    }
                } else {
                    item {
                        MineHeader(state, onRefresh)
                    }
                    if (state.stale) {
                        item {
                            Panel(Modifier.fillMaxWidth().testTag("feedback-stale")) {
                                Text(
                                    "网络不可用，以下是上次成功加载的内容，并非实时状态。",
                                    color = MaterialTheme.colorScheme.primary
                                )
                                state.listError
                                    ?.takeIf { !state.loadMoreError }
                                    ?.let { reason ->
                                        Text(reason, color = MaterialTheme.colorScheme.error)
                                        if (reason.contains("登录")) {
                                            LiquidGlassButton(
                                                text = "去登录账号与连接",
                                                onClick = onLogin,
                                                compact = true,
                                                modifier = Modifier.testTag("feedback-list-login")
                                            )
                                        }
                                    }
                            }
                        }
                    }
                    if (state.loading && !state.hasLoaded) {
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text("正在加载我的反馈…")
                            }
                        }
                    }
                    val initialError = state.listError
                    if (initialError != null && state.items.isEmpty() && !state.loadMoreError) {
                        item {
                            Panel(Modifier.fillMaxWidth().testTag("feedback-list-error")) {
                                Text(initialError, color = MaterialTheme.colorScheme.error)
                                if (initialError.contains("登录")) {
                                    LiquidGlassButton(
                                        text = "去登录账号与连接",
                                        onClick = onLogin,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth().testTag("feedback-list-login")
                                    )
                                }
                                LiquidGlassButton(
                                    text = "重试加载",
                                    onClick = onRefresh,
                                    compact = true,
                                    modifier = Modifier.testTag("feedback-retry-list")
                                )
                            }
                        }
                    } else if (state.hasLoaded && state.items.isEmpty() && !state.loading) {
                        item {
                            Panel(Modifier.fillMaxWidth()) {
                                Text("暂无反馈记录")
                                Text(
                                    "提交问题或建议后，可在这里看到处理状态和官方回复。",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    items(state.items, key = { it.id }) { item ->
                        FeedbackCard(
                            item = item,
                            expanded = expandedId == item.id,
                            onToggle = {
                                expandedId = if (expandedId == item.id) null else item.id
                            }
                        )
                    }
                    if (state.items.isNotEmpty() && state.loadingMore) {
                        item {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                        }
                    }
                    if (state.loadMoreError && state.listError != null) {
                        item {
                            Panel(Modifier.fillMaxWidth().testTag("feedback-more-error")) {
                                Text(state.listError, color = MaterialTheme.colorScheme.error)
                                if (state.listError.contains("登录")) {
                                    LiquidGlassButton(
                                        text = "去登录账号与连接",
                                        onClick = onLogin,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.fillMaxWidth().testTag("feedback-more-login")
                                    )
                                }
                                LiquidGlassButton(
                                    text = "重试加载下一页",
                                    onClick = onLoadMore,
                                    compact = true,
                                    modifier = Modifier.testTag("feedback-retry-more")
                                )
                            }
                        }
                    } else if (state.hasMore && state.items.isNotEmpty()) {
                        item {
                            LiquidGlassButton(
                                text = if (state.loadingMore) "加载中…" else "加载更多",
                                onClick = onLoadMore,
                                enabled = !state.loadingMore,
                                modifier = Modifier.fillMaxWidth().testTag("feedback-load-more")
                            )
                        }
                    } else if (state.hasLoaded && state.items.isNotEmpty()) {
                        item {
                            Text(
                                "已加载全部 ${state.items.size} 条反馈",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().testTag("feedback-all-loaded")
                            )
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun SignedOutGuide(onLogin: () -> Unit) {
    Panel(Modifier.fillMaxWidth().testTag("feedback-login-guide")) {
        Text("登录后提交和追踪反馈", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "登录后可提交问题或建议，并查看自己的处理状态和官方回复。不登录仍可正常使用本地训练、统计和备份。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LiquidGlassButton(
            text = "去登录账号与连接",
            onClick = onLogin,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("feedback-go-login")
        )
    }
}

@Composable
private fun SubmissionPanel(
    state: FeedbackUiState,
    onCategoryChange: (Int) -> Unit,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onVerify: () -> Unit,
    onLogin: () -> Unit
) {
    val locked = state.submit is FeedbackSubmitState.Submitting ||
        state.submit is FeedbackSubmitState.Verifying ||
        state.submit is FeedbackSubmitState.Unknown
    val errors = state.validationErrors
    Panel(Modifier.fillMaxWidth().testTag("feedback-submit-panel")) {
        Text("反馈分类", fontWeight = FontWeight.SemiBold)
        FeedbackCategory.entries.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { category ->
                    LiquidGlassFilterChip(
                        selected = state.form.category == category.code,
                        onClick = { onCategoryChange(category.code) },
                        label = category.label,
                        enabled = !locked,
                        modifier = Modifier.weight(1f).testTag("feedback-category-${category.code}"),
                        role = Role.RadioButton
                    )
                }
            }
        }
        if (state.showValidation && errors.category != null) {
            Text(errors.category, color = MaterialTheme.colorScheme.error)
        }
        val titleError = if (state.showValidation || state.form.title.isNotEmpty()) errors.title else null
        OutlinedTextField(
            value = state.form.title,
            onValueChange = onTitleChange,
            modifier = Modifier.fillMaxWidth().testTag("feedback-title"),
            enabled = !locked,
            label = { Text("标题（必填）") },
            placeholder = { Text("一句话概括问题") },
            isError = titleError != null,
            supportingText = {
                Row(Modifier.fillMaxWidth()) {
                    if (titleError != null) Text(titleError, Modifier.weight(1f))
                    Text(
                        "${state.form.title.length}/${FeedbackRules.TITLE_MAX_LENGTH}",
                        modifier = Modifier.testTag("feedback-title-count"),
                        color = if (state.form.title.length > FeedbackRules.TITLE_MAX_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            singleLine = true
        )
        val contentError = if (state.showValidation || state.form.content.isNotEmpty()) errors.content else null
        OutlinedTextField(
            value = state.form.content,
            onValueChange = onContentChange,
            modifier = Modifier.fillMaxWidth().testTag("feedback-content"),
            enabled = !locked,
            label = { Text("详细描述（不少于 10 个字符）") },
            placeholder = { Text("请描述遇到的问题或建议，以及复现步骤") },
            isError = contentError != null,
            supportingText = {
                Row(Modifier.fillMaxWidth()) {
                    if (contentError != null) Text(contentError, Modifier.weight(1f))
                    Text(
                        "${state.form.content.length}/${FeedbackRules.CONTENT_MAX_LENGTH}",
                        modifier = Modifier.testTag("feedback-content-count"),
                        color = if (state.form.content.length > FeedbackRules.CONTENT_MAX_LENGTH) {
                            MaterialTheme.colorScheme.error
                        } else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            minLines = 5,
            maxLines = 10
        )
        SubmissionStatus(state.submit, onVerify, onLogin)
        val canPressNormalSubmit = state.submit !is FeedbackSubmitState.Success &&
            !((state.submit as? FeedbackSubmitState.Failed)?.canRetry == false) &&
            state.submit !is FeedbackSubmitState.Unknown &&
            state.submit !is FeedbackSubmitState.Verifying
        if (state.submit !is FeedbackSubmitState.Unknown && state.submit !is FeedbackSubmitState.Verifying) {
            LiquidGlassButton(
                text = if (state.submit is FeedbackSubmitState.Submitting) "提交中，请勿重复点击…" else "提交反馈",
                onClick = onSubmit,
                enabled = canPressNormalSubmit && state.submit !is FeedbackSubmitState.Submitting,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("feedback-submit")
            )
        }
        Text(
            "提交只在服务器确认后显示成功。若网络中断导致结果不确定，请先核对已提交列表，应用不会自动重复发送。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SubmissionStatus(
    submit: FeedbackSubmitState,
    onVerify: () -> Unit,
    onLogin: () -> Unit
) {
    when (submit) {
        FeedbackSubmitState.Idle -> Unit
        FeedbackSubmitState.Submitting -> Text("正在提交反馈…", color = MaterialTheme.colorScheme.primary)
        is FeedbackSubmitState.Success -> Text(
            submit.message,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("feedback-submit-success")
        )
        is FeedbackSubmitState.Invalid -> Text(
            submit.message,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("feedback-submit-invalid")
        )
        is FeedbackSubmitState.Failed -> {
            Text(
                submit.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("feedback-submit-error")
            )
            if (submit.requiresLogin) {
                LiquidGlassButton(
                    text = "去登录账号与连接",
                    onClick = onLogin,
                    compact = true,
                    modifier = Modifier.testTag("feedback-status-login")
                )
            }
        }
        is FeedbackSubmitState.Unknown -> {
            Text(
                submit.message,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("feedback-submit-unknown")
            )
            LiquidGlassButton(
                text = "刷新核对是否已送达",
                onClick = onVerify,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("feedback-verify-submission")
            )
        }
        FeedbackSubmitState.Verifying -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text("正在分页核对提交结果，不会再次发送反馈…", color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MineHeader(state: FeedbackUiState, onRefresh: () -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("我的反馈", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "共 ${state.total} 条 · 已加载 ${state.items.size} 条",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("feedback-count")
                )
            }
            LiquidGlassButton(
                text = "刷新",
                onClick = onRefresh,
                enabled = !state.loading && !state.loadingMore,
                compact = true,
                modifier = Modifier.testTag("feedback-refresh")
            )
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
    }
}

@Composable
private fun FeedbackCard(
    item: FeedbackItem,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Panel(Modifier.fillMaxWidth().testTag("feedback-item-${item.id}")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                item.title.ifBlank { "未命名反馈" },
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                item.statusText,
                color = statusColor(item.statusCode),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 8.dp).testTag("feedback-status-${item.id}")
            )
        }
        Text(
            "${item.categoryText.ifBlank { categoryLabel(item.categoryCode) }} · ${displayTime(item.createTime)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        if (expanded) {
            Column(
                Modifier.fillMaxWidth().testTag("feedback-detail-${item.id}"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("反馈内容", fontWeight = FontWeight.SemiBold)
                Text(item.content.ifBlank { "（无正文）" })
                if (item.handleReply.isNotBlank()) {
                    Panel(Modifier.fillMaxWidth().testTag("feedback-reply-${item.id}")) {
                        Text("官方回复", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        Text(item.handleReply)
                        val meta = listOf(
                            item.handlerAdminName.takeIf { it.isNotBlank() },
                            item.handleTime.takeIf { it.isNotBlank() }?.let(::displayTime)
                        ).filterNotNull().joinToString(" · ")
                        if (meta.isNotBlank()) {
                            Text(
                                meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Text(
                        "尚无官方回复，当前状态：${item.statusText}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        LiquidGlassButton(
            text = if (expanded) "收起详情" else "展开详情",
            onClick = onToggle,
            compact = true,
            modifier = Modifier.align(Alignment.End).testTag("feedback-toggle-${item.id}")
        )
    }
}

@Composable
private fun statusColor(code: Int) = when (code) {
    0 -> MaterialTheme.colorScheme.tertiary
    1 -> MaterialTheme.colorScheme.primary
    2 -> MaterialTheme.colorScheme.primary
    3 -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun displayTime(raw: String): String {
    val clean = raw.trim()
    if (clean.isBlank()) return "时间未知"
    return clean.replace('T', ' ').let { if (it.length >= 16) it.take(16) else it }
}
