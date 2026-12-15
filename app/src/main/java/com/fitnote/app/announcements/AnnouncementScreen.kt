package com.fitnote.app.announcements

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun AnnouncementScreen(
    onBack: () -> Unit,
    initialDetailId: Long? = null,
    vm: AnnouncementViewModel = viewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialDetailId) {
        if (initialDetailId != null && initialDetailId > 0L) vm.openDetail(initialDetailId)
    }
    AnnouncementScreenContent(
        state = state,
        sourceServer = vm.sourceServer,
        onBack = onBack,
        onSelectCategory = vm::selectCategory,
        onRefresh = vm::refresh,
        onLoadMore = vm::loadMore,
        onOpenDetail = vm::openDetail,
        onRetryDetail = vm::retryDetail,
        onCloseDetail = vm::closeDetail
    )
}

@Composable
fun AnnouncementScreenContent(
    state: AnnouncementUiState,
    sourceServer: String,
    onBack: () -> Unit,
    onSelectCategory: (AnnouncementCategory) -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenDetail: (Long) -> Unit,
    onRetryDetail: () -> Unit,
    onCloseDetail: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().testTag("announcement-screen")
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("返回") }
            Column(Modifier.weight(1f)) {
                Text("系统公告", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    sourceServer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onRefresh,
                enabled = !state.loading,
                modifier = Modifier.testTag("announcement-refresh")
            ) { Text(if (state.loading) "刷新中" else "刷新") }
        }
        PrimaryTabRow(selectedTabIndex = state.category.ordinal) {
            AnnouncementCategory.entries.forEach { category ->
                Tab(
                    selected = state.category == category,
                    onClick = { onSelectCategory(category) },
                    text = { Text(category.label) },
                    modifier = Modifier.testTag("announcement-tab-${category.name.lowercase()}")
                )
            }
        }
        if (state.loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().testTag("announcement-loading"))
        }
        AnnouncementLoadMessage(state, onRefresh)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading && state.rows.isEmpty() -> {
                    CircularProgressIndicator(Modifier.align(Alignment.Center))
                }
                state.rows.isEmpty() && state.loadError == null -> {
                    Text(
                        "暂无公告",
                        Modifier.align(Alignment.Center),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("announcement-list"),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.rows, key = { it.announcement.id }) { row ->
                            AnnouncementCard(row) { onOpenDetail(row.announcement.id) }
                        }
                        if (state.loadMoreError != null) {
                            item("more-error") {
                                MessagePanel(
                                    title = "加载下一页失败",
                                    detail = state.loadMoreError,
                                    action = "重试加载更多",
                                    onAction = onLoadMore,
                                    tag = "announcement-more-error"
                                )
                            }
                        } else if (state.loadingMore) {
                            item("more-loading") {
                                Row(
                                    Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(Modifier.height(22.dp))
                                    Spacer(Modifier.padding(horizontal = 4.dp))
                                    Text("正在加载更多")
                                }
                            }
                        } else if (state.hasMore) {
                            item("more") {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.fillMaxWidth().testTag("announcement-load-more")
                                ) { Text("加载更多") }
                            }
                        } else if (state.rows.isNotEmpty() && !state.fromCache) {
                            item("end") {
                                Text(
                                    "已显示全部 ${state.rows.size} 条公告",
                                    Modifier.fillMaxWidth().padding(10.dp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    state.detail?.let { detail ->
        AnnouncementDetailDialog(detail, onRetryDetail, onCloseDetail)
    }
}

@Composable
private fun AnnouncementLoadMessage(state: AnnouncementUiState, onRefresh: () -> Unit) {
    val error = state.loadError ?: return
    if (state.rows.isEmpty() && state.loading) return
    if (state.fromCache) {
        val cachedAt = state.cachedAtMillis?.let {
            DateFormat.getDateTimeInstance().format(Date(it))
        } ?: "未知时间"
        MessagePanel(
            title = "当前显示缓存，不是实时公告",
            detail = "缓存时间：$cachedAt\n$error",
            action = "重试刷新",
            onAction = onRefresh,
            tag = "announcement-cache-banner"
        )
    } else if (state.rows.isEmpty()) {
        MessagePanel(
            title = "公告加载失败",
            detail = error,
            action = "重试",
            onAction = onRefresh,
            tag = "announcement-error"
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
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).testTag(tag),
        shape = RoundedCornerShape(18.dp),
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
private fun AnnouncementCard(row: AnnouncementRow, onClick: () -> Unit) {
    val item = row.announcement
    Card(
        Modifier.fillMaxWidth().testTag("announcement-item-${item.id}").clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(typeIcon(item.type), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.padding(horizontal = 4.dp))
                Text(
                    item.title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.pinned) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.error
                    ) {
                        Text(
                            "置顶",
                            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            color = MaterialTheme.colorScheme.onError,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(item.typeText, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
                Text(AnnouncementPresentation.date(item.publishTime), style = MaterialTheme.typography.labelMedium)
                Text("浏览 ${item.viewCount}", style = MaterialTheme.typography.labelMedium)
                Text(if (row.opened) "已浏览" else "未浏览", style = MaterialTheme.typography.labelMedium)
            }
            Text(
                AnnouncementPresentation.summary(item.content),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AnnouncementDetailDialog(
    state: AnnouncementDetailState,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val item = state.announcement
    Dialog(onDismissRequest = onClose) {
        Surface(
            Modifier.fillMaxWidth().widthIn(max = 560.dp).testTag("announcement-detail"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(typeIcon(item.type), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.padding(horizontal = 4.dp))
                    Text(
                        item.title,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.pinned) Text("置顶", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
                Text("${item.typeText} · ${AnnouncementPresentation.date(item.publishTime)}")
                Text(
                    "浏览次数 ${item.viewCount} · ${if (state.opened) "已浏览" else "未浏览"}",
                    modifier = Modifier.testTag("announcement-detail-views")
                )
                if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.error != null) {
                    MessagePanel(
                        title = if (state.fromCache) "详情未更新，显示已缓存或列表内容（非实时）" else "详情加载失败",
                        detail = state.error,
                        action = "重试详情",
                        onAction = onRetry,
                        tag = "announcement-detail-error"
                    )
                }
                Text(
                    item.content.ifBlank { "暂无正文" },
                    modifier = Modifier.testTag("announcement-detail-content"),
                    style = MaterialTheme.typography.bodyLarge
                )
                item.publishAdminName?.let { Text("发布者：$it", style = MaterialTheme.typography.bodySmall) }
                Button(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("关闭") }
            }
        }
    }
}

private fun typeIcon(type: Int?): String = when (type) {
    1 -> "📢"
    2 -> "🎉"
    3 -> "🔧"
    else -> "📢"
}
