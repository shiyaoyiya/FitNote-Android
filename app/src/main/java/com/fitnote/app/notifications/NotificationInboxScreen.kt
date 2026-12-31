package com.fitnote.app.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.account.SessionState
import com.fitnote.app.ui.components.CompactPullRefreshIndicator
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.fitFlatCardSurface
import com.fitnote.app.ui.components.flatCardColor
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import androidx.compose.ui.draw.clip

@Composable
fun NotificationInboxRoute(
    session: SessionState,
    vm: NotificationViewModel,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onNavigate: (NotificationTarget) -> Unit
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val navigation = state.navigation
    LaunchedEffect(navigation?.serial) {
        if (navigation != null) {
            vm.navigationConsumed(navigation.serial)
            onNavigate(navigation.target)
        }
    }
    NotificationInboxScreen(
        session = session,
        state = state,
        onBack = onBack,
        onLogin = onLogin,
        onRefresh = vm::refresh,
        onLoadMore = vm::loadMore,
        onMarkAllRead = vm::markAllRead,
        onOpen = vm::open,
        onDismissDetail = vm::dismissDetail
    )
}

@Composable
fun NotificationInboxScreen(
    session: SessionState,
    state: NotificationInboxUiState,
    onBack: () -> Unit,
    onLogin: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpen: (NotificationItem) -> Unit,
    onDismissDetail: () -> Unit
) {
    Column(Modifier.fillMaxSize().testTag("notification-inbox")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassBackButton(onClick = onBack, modifier = Modifier.testTag("inbox-back"))
            Column(Modifier.weight(1f)) {
                Text("站内通知", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "账号收件箱 · 与训练提醒分开",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        when (session) {
            SessionState.Restoring -> {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("正在恢复加密账号会话…", Modifier.padding(16.dp))
            }
            is SessionState.SignedOut -> SignedOutInbox(onLogin)
            is SessionState.Authenticated -> SignedInInbox(
                state = state,
                onRefresh = onRefresh,
                onLoadMore = onLoadMore,
                onMarkAllRead = onMarkAllRead,
                onOpen = onOpen,
                onLogin = onLogin
            )
        }
    }
    state.selected?.let { selected ->
        GlassDialogV4(visible = true, onDismissRequest = onDismissDetail) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
                    .testTag("notification-detail"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 标题行：通知标题 + 右上角 × 关闭（纯阅读弹窗，底部不再保留「知道了」文字按钮）。
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        selected.title,
                        modifier = Modifier.weight(1f).testTag("notification-detail-title"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(
                        onClick = onDismissDetail,
                        modifier = Modifier.testTag("notification-detail-close")
                    )
                }
                Text(
                    "${selected.typeText} · ${formatNotificationTime(selected.createTime)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Text(selected.content.ifBlank { "暂无补充内容" })
                selected.relatedLabel?.let { Text("关联对象：$it", fontWeight = FontWeight.SemiBold) }
                if (state.actionError != null) {
                    Text(
                        state.actionError,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("notification-fallback-reason")
                    )
                }
                Text(
                    if (selected.isRead) "服务已确认已读；本地训练和备份未改变。"
                    else "目标不可用或读取失败时不会标记已读，通知保持原状态。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SignedOutInbox(onLogin: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .testTag("notification-login-guide")
            .fitFlatCardSurface(
                shape = shape,
                shadowElevation = 14.dp
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("登录后查看站内通知", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "模板/计划审核与下架、反馈回复和云端备份下载通知属于账号收件箱。未登录不影响本地训练、统计和备份。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LiquidGlassButton(
            text = "去登录账号与连接",
            onClick = onLogin,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("notification-login")
        )
    }
}

@Composable
private fun SignedInInbox(
    state: NotificationInboxUiState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onMarkAllRead: () -> Unit,
    onOpen: (NotificationItem) -> Unit,
    onLogin: () -> Unit
) {
    val listOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    // 下拉触发的刷新在空列表时走的是 loading 而不是 refreshing，要等回到非加载态才结束转圈
    var pulledRefresh by remember { mutableStateOf(false) }
    val pullRefreshing = state.refreshing || (pulledRefresh && state.loading)
    LaunchedEffect(pulledRefresh, state.loading, state.refreshing) {
        if (pulledRefresh && !state.loading && !state.refreshing) pulledRefresh = false
    }
    val triggerRefresh: () -> Unit = {
        pulledRefresh = true
        onRefresh()
    }
    if (state.loading && !pullRefreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (state.stale) {
        MessagePanel(
            title = "当前显示上次成功加载的内容，并非实时状态",
            detail = state.listError ?: "网络或服务暂不可用",
            action = "重试刷新",
            onAction = triggerRefresh,
            tag = "notification-stale"
        )
    } else if (state.listError != null) {
        MessagePanel(
            title = if (state.needsLogin) "登录状态已失效" else "通知读取失败",
            detail = state.listError,
            action = if (state.needsLogin) "去登录" else "重试",
            onAction = if (state.needsLogin) onLogin else triggerRefresh,
            tag = if (state.needsLogin) "notification-needs-login" else "notification-load-error"
        )
    }
    state.actionError?.takeIf { state.selected == null }?.let {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("notification-action-error")
                .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(18.dp))
                .padding(12.dp)
        ) {
            Text(
                it,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "未读 ${state.unreadCount} 条 · 共 ${state.total} 条",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("notification-unread-summary")
            )
            Text("未读数来自服务端，仅统计通知收件箱。", style = MaterialTheme.typography.bodySmall)
        }
        LiquidGlassButton(
            text = if (state.markingAll) "同步中…" else "全部已读",
            onClick = onMarkAllRead,
            enabled = state.items.any { !it.isRead } && !state.markingAll && state.busyItemId == null,
            compact = true,
            modifier = Modifier.testTag("notification-read-all")
        )
    }
    // 下拉刷新沿用 FitNote 自己的紧凑提示条（与模板广场 / 计划广场同一套：PullToRefreshBox + CompactPullRefreshIndicator）
    val pullState = rememberPullToRefreshState()
    val listState = rememberLazyListState()
    val bounceFillKey = "notification-bounce-fill"
    val spacingPx = with(LocalDensity.current) { 10.dp.roundToPx() }
    // 内容不满一屏（含空列表）时末尾补一段占位，让列表至少比视口高 1px，短列表和空态也能向下拖出刷新
    val bounceFill by remember(listState, spacingPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) return@derivedStateOf 0
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return@derivedStateOf 0
            val first = visible[0]
            if (first.index != 0) return@derivedStateOf 0
            val total = info.totalItemsCount
            val last = visible[visible.lastIndex]
            if (last.index < total - 2) return@derivedStateOf 0
            val lastReal = if (last.key != bounceFillKey) {
                last
            } else if (visible.size >= 2) {
                visible[visible.size - 2]
            } else {
                return@derivedStateOf 0
            }
            if (lastReal.index < total - 2) return@derivedStateOf 0
            val realEnd = lastReal.offset + lastReal.size - first.offset
            val room = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding
            (room - realEnd - spacingPx + 1).coerceAtLeast(0)
        }
    }
    val showEmpty = state.items.isEmpty() && !state.loading && state.listError == null
    PullToRefreshBox(
        isRefreshing = pullRefreshing,
        onRefresh = triggerRefresh,
        state = pullState,
        indicator = {
            CompactPullRefreshIndicator(
                state = pullState,
                isRefreshing = pullRefreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 8.dp)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val f = if (pullRefreshing) 1f else pullState.distanceFraction.coerceIn(0f, 1f)
                    translationY = f * 54.dp.toPx()
                }
                .testTag("notification-list"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            overscrollEffect = listOverscrollEffect
        ) {
            if (showEmpty) {
                item("empty") {
                    Text(
                        "暂无通知。模板/计划审核与下架结果、反馈回复和备份下载动态会显示在这里。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp).testTag("notification-empty")
                    )
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    NotificationCard(
                        item = item,
                        busy = state.busyItemId == item.id,
                        enabled = state.busyItemId == null && !state.markingAll,
                        onOpen = { onOpen(item) }
                    )
                }
            }
            if (state.loadingMore) {
                item("loading-more") { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }
            if (state.hasMore) {
                item("more") {
                    LiquidGlassButton(
                        text = if (state.loadingMore) "加载中…" else "加载更多",
                        onClick = onLoadMore,
                        enabled = !state.loadingMore && state.busyItemId == null,
                        modifier = Modifier.fillMaxWidth().testTag("notification-load-more")
                    )
                }
            } else if (state.items.isNotEmpty()) {
                item("end") {
                    Text(
                        "已显示全部 ${state.items.size} 条通知",
                        Modifier.fillMaxWidth().padding(8.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            item("space") { Spacer(Modifier.height(20.dp)) }
            item(key = bounceFillKey) {
                Spacer(
                    Modifier.fillMaxWidth().layout { m, c ->
                        val p = m.measure(c.copy(minHeight = 0, maxHeight = bounceFill.coerceAtLeast(0)))
                        layout(p.width, bounceFill) { p.place(0, 0) }
                    }
                )
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: NotificationItem,
    busy: Boolean,
    enabled: Boolean,
    onOpen: () -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(24.dp)
    val cardColor = if (item.isRead) flatCardColor() else lerp(flatCardColor(), accent, 0.12f)
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("notification-item-${item.id}")
            .fitFlatCardSurface(
                shape = shape,
                color = cardColor,
                shadowElevation = 14.dp
            )
            .clip(shape)
            .clickable(enabled = enabled && !busy, onClick = onOpen)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.title,
                Modifier.weight(1f),
                fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.isRead) {
                Text(
                    if (busy) "同步中" else "未读",
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("notification-unread-${item.id}")
                )
            } else {
                Text("已读", style = MaterialTheme.typography.labelSmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(item.typeText, color = accent, style = MaterialTheme.typography.labelMedium)
            Text(formatNotificationTime(item.createTime), style = MaterialTheme.typography.labelMedium)
        }
        Text(
            item.content.ifBlank { "暂无补充内容" },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MessagePanel(
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit,
    tag: String
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .testTag(tag)
            .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
        LiquidGlassButton(text = action, onClick = onAction, compact = true)
    }
}

fun formatNotificationTime(raw: String): String =
    raw.replace('T', ' ').take(16).ifBlank { "时间未知" }
