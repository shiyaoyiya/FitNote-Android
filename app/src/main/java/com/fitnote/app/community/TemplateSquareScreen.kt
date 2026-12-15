package com.fitnote.app.community

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.account.AccountUiState
import java.text.DateFormat
import java.util.Date

@Composable
fun TemplateSquareRoute(
    accountState: AccountUiState,
    onBack: () -> Unit,
    onManageSharing: () -> Unit,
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
        onCloseDetail = vm::closeDetail
    )
}

@Composable
fun TemplateSquareScreen(
    state: TemplateSquareUiState,
    sourceServer: String,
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
    onCloseDetail: () -> Unit
) {
    var searchInput by rememberSaveable { mutableStateOf(state.query.keyword) }
    LaunchedEffect(state.query.keyword) { searchInput = state.query.keyword }
    BackHandler(enabled = state.detail != null) { onCloseDetail() }

    Column(Modifier.fillMaxSize().testTag("template-square-screen")) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("返回") }
            Column(Modifier.weight(1f)) {
                Text(
                    "模板广场",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    sourceServer,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onManageSharing,
                modifier = Modifier.testTag("template-square-manage-sharing")
            ) { Text("发布与管理") }
            TextButton(
                onClick = onRefresh,
                enabled = !state.loading,
                modifier = Modifier.testTag("square-refresh")
            ) { Text(if (state.loading) "刷新中" else "刷新") }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                modifier = Modifier.weight(1f).testTag("square-search-input"),
                label = { Text("搜索模板") },
                placeholder = { Text("名称、动作或标签") },
                singleLine = true
            )
            Button(
                onClick = { onSearch(searchInput) },
                modifier = Modifier.testTag("square-search-submit")
            ) { Text("搜索") }
        }
        if (searchInput.isNotBlank() || state.query.keyword.isNotBlank()) {
            TextButton(
                onClick = {
                    searchInput = ""
                    onSearch("")
                },
                modifier = Modifier.padding(horizontal = 8.dp).testTag("square-search-clear")
            ) { Text("清除搜索") }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("标签", fontWeight = FontWeight.SemiBold)
            FilterChip(
                selected = state.query.tagId == null,
                onClick = { onSelectTag(null) },
                label = { Text("全部") },
                modifier = Modifier.testTag("square-tag-all")
            )
            state.tags.forEach { tag ->
                FilterChip(
                    selected = state.query.tagId == tag.id,
                    onClick = { onSelectTag(tag.id) },
                    label = { Text(tag.name) },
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
                FilterChip(
                    selected = state.query.sort == sort,
                    onClick = { onSelectSort(sort) },
                    label = { Text(sort.label) },
                    modifier = Modifier.testTag("square-sort-${sort.wireValue}")
                )
            }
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
        if (state.loading) {
            LinearProgressIndicator(
                Modifier.fillMaxWidth().testTag("square-loading")
            )
        }
        state.loadError?.let { error ->
            when {
                state.fromCache -> {
                    val cachedAt = state.cachedAtMillis?.let {
                        DateFormat.getDateTimeInstance().format(Date(it))
                    } ?: "未知时间"
                    SquareMessagePanel(
                        title = "当前显示离线缓存，不是实时模板",
                        detail = "缓存时间：$cachedAt\n$error",
                        action = "重试刷新",
                        onAction = onRefresh,
                        tag = "square-cache-banner",
                        actionTag = "square-cache-retry"
                    )
                }

                state.templates.isEmpty() -> {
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

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.loading && state.templates.isEmpty() -> {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(if (state.isSearching) "正在搜索模板名称、动作和标签…" else "正在加载模板广场…")
                    }
                }

                state.templates.isEmpty() && state.loadError == null -> {
                    Column(
                        Modifier.align(Alignment.Center).padding(24.dp).testTag("square-empty"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (state.isSearching || state.query.tagId != null) {
                                "没有找到匹配的模板"
                            } else {
                                "模板广场暂无已上架模板"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (state.isSearching) "可尝试更短的名称、动作或标签关键词。" else "稍后刷新，或切换到其他标签查看。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("square-list"),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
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
                                    Spacer(Modifier.widthIn(min = 8.dp))
                                    Text("正在加载更多模板…")
                                }
                            }
                        } else if (state.hasMore) {
                            item("more") {
                                OutlinedButton(
                                    onClick = onLoadMore,
                                    modifier = Modifier.fillMaxWidth().testTag("square-load-more")
                                ) { Text("加载更多") }
                            }
                        } else if (state.templates.isNotEmpty() && !state.fromCache) {
                            item("end") {
                                Text(
                                    "已显示全部 ${state.templates.size} 个模板",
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
        TemplateSquareDetailDialog(detail, onRetryDetail, onCloseDetail)
    }
}

@Composable
private fun TemplateSquareCard(template: SquareTemplate, onClick: () -> Unit) {
    Card(
        Modifier.fillMaxWidth().testTag("square-item-${template.id}").clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    template.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (template.isOfficial == 1) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = .14f)
                    ) {
                        Text(
                            "官方",
                            Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelSmall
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
}

@Composable
private fun TemplateSquareDetailDialog(
    state: TemplateSquareDetailState,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val item = state.summary
    Dialog(onDismissRequest = onClose) {
        Surface(
            Modifier.fillMaxWidth().widthIn(max = 600.dp).testTag("square-detail"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (item.isOfficial == 1) {
                        Text("官方", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "说明",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    item.description.ifBlank { "暂无说明" },
                    modifier = Modifier.testTag("square-detail-description")
                )
                Text(
                    "标签：${item.tags.joinToString(" · ") { it.name }.ifBlank { "暂无标签" }}",
                    modifier = Modifier.testTag("square-detail-tags"),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "目标组数合计 ${state.totalSets}",
                    modifier = Modifier.testTag("square-detail-sets"),
                    fontWeight = FontWeight.SemiBold
                )
                Text("动作与目标组数", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (state.loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().testTag("square-detail-loading"))
                    Text("正在加载动作清单…", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    Surface(
                        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}
                            .testTag("square-detail-action-$index"),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(action.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Text("${action.targetSets} 组", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                if (!state.loading && state.error == null && state.actions.isEmpty()) {
                    Text("暂无动作清单", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth().testTag("square-detail-close")
                ) { Text("关闭") }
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
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp).testTag(tag),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(detail, color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(
                onClick = onAction,
                modifier = if (actionTag == null) Modifier else Modifier.testTag(actionTag)
            ) { Text(action) }
        }
    }
}
