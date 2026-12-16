package com.fitnote.app.cloudbackup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp

@Composable
fun CloudBackupPanel(
    state: CloudBackupUiState,
    onRefresh: () -> Unit,
    onSearch: (String) -> Unit,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
    onUpload: (String) -> Unit,
    onUploadIncremental: (String) -> Unit,
    onRetryUpload: () -> Unit,
    onDownload: (CloudBackupRecord) -> Unit,
    onConfirmRestore: (Boolean) -> Unit,
    onCancelRestore: () -> Unit,
    onRetryRestore: () -> Unit,
    onRequestDelete: (CloudBackupRecord) -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onRetryDelete: () -> Unit
) {
    var note by rememberSaveable(state.serverUrl) { mutableStateOf("") }
    var query by rememberSaveable(state.serverUrl) { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (query != state.query) query = state.query
    }
    LaunchedEffect(state.list is CloudListState.SignedOut) {
        if (state.list is CloudListState.SignedOut) {
            note = ""
            query = ""
        }
    }
    val signedIn = state.list !is CloudListState.SignedOut

    Column(
        modifier = Modifier.fillMaxWidth().testTag("cloud-backup-panel"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("云端备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "云端备份需要登录账号和可用服务器。未登录、断网或服务器离线不会影响本地训练与本地备份。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.serverUrl.isNotBlank()) {
            Text("目标服务器：${state.serverUrl}", style = MaterialTheme.typography.bodySmall)
        }
        if (!signedIn) {
            Text(
                "请先在页面上方登录账号。登录后仍需手动点击上传，应用不会自动上传或覆盖云端数据。",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("cloud-backup-login-guidance")
            )
            return@Column
        }

        Text(
            "可上传完整备份，或仅上传上次成功备份后新增/变更的日期。文件为明文 JSON；上传只读取本地导出，不会修改本地数据库。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(120) },
            modifier = Modifier.fillMaxWidth().testTag("cloud-backup-note"),
            label = { Text("备份备注（可选）") },
            supportingText = { Text("${note.length}/120") },
            enabled = state.upload !is CloudUploadState.Uploading,
            singleLine = true
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onUpload(note) },
                enabled = state.upload !is CloudUploadState.Uploading,
                modifier = Modifier.weight(1f).testTag("cloud-backup-upload")
            ) {
                Text("上传完整备份")
            }
            Button(
                onClick = { onUploadIncremental(note) },
                enabled = state.upload !is CloudUploadState.Uploading,
                modifier = Modifier.weight(1f).testTag("cloud-backup-upload-incremental")
            ) {
                Text(
                    when (val upload = state.upload) {
                        is CloudUploadState.Uploading -> "上传中 ${upload.progress}%"
                        else -> "上传增量备份"
                    }
                )
            }
        }

        when (val upload = state.upload) {
            CloudUploadState.Idle -> Unit
            is CloudUploadState.Uploading -> {
                LinearProgressIndicator(
                    progress = { upload.progress / 100f },
                    modifier = Modifier.fillMaxWidth().testTag("cloud-backup-progress")
                )
                Text(
                    "上传进度 ${upload.progress}% · 正在只读导出并发送备份",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("cloud-backup-progress-text")
                )
            }
            is CloudUploadState.Success -> {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                        .semantics(mergeDescendants = true) {}
                        .testTag("cloud-backup-upload-result")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "上传成功 · ${formatCloudBackupCompletionTime(upload.completedAtMillis)}",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("${upload.record.fileName} · ${formatCloudBackupSize(upload.record.fileSize)}")
                        Text(upload.record.summaryText(), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is CloudUploadState.Failure -> {
                Text(
                    upload.message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("cloud-backup-upload-error")
                )
                if (upload.canRetry) {
                    OutlinedButton(
                        onClick = onRetryUpload,
                        modifier = Modifier.testTag("cloud-backup-retry")
                    ) { Text("重试上传") }
                }
            }
        }

        HorizontalDivider()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(60) },
                modifier = Modifier.weight(1f).testTag("cloud-backup-search"),
                label = { Text("按文件名搜索") },
                singleLine = true
            )
            OutlinedButton(
                onClick = { onSearch(query) },
                modifier = Modifier.testTag("cloud-backup-search-submit")
            ) { Text("搜索") }
        }
        OutlinedButton(
            onClick = onRefresh,
            enabled = state.list !is CloudListState.Loading,
            modifier = Modifier.fillMaxWidth().testTag("cloud-backup-refresh")
        ) { Text("刷新云端列表") }

        CloudBackupList(
            state = state.list,
            onNextPage = onNextPage,
            onPreviousPage = onPreviousPage,
            actionsEnabled = state.download !is CloudDownloadState.Downloading &&
                state.download !is CloudDownloadState.Restoring &&
                state.delete !is CloudDeleteState.Deleting,
            onDownload = onDownload,
            onRequestDelete = onRequestDelete
        )
        CloudDownloadSection(
            state = state.download,
            onConfirmRestore = onConfirmRestore,
            onCancelRestore = onCancelRestore,
            onRetryRestore = onRetryRestore,
            onRetryDownload = onDownload
        )
        CloudDeleteSection(
            state = state.delete,
            onRetryDelete = onRetryDelete,
            onDismiss = onCancelDelete
        )
    }

    val deletion = state.delete as? CloudDeleteState.Confirmation
    if (deletion != null) {
        AlertDialog(
            onDismissRequest = onCancelDelete,
            title = { Text("删除这份云端备份？") },
            text = {
                Text(
                    "将从账号云端永久删除“${deletion.record.fileName}”这条记录及云端文件。" +
                        "这不会删除本机训练、本地导出文件或已有本地恢复点，取消不会发出删除请求。"
                )
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDelete,
                    modifier = Modifier.testTag("cloud-delete-confirm")
                ) { Text("确认删除云端备份") }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelDelete,
                    modifier = Modifier.testTag("cloud-delete-cancel")
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun CloudBackupList(
    state: CloudListState,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit,
    actionsEnabled: Boolean,
    onDownload: (CloudBackupRecord) -> Unit,
    onRequestDelete: (CloudBackupRecord) -> Unit
) {
    when (state) {
        CloudListState.SignedOut -> Unit
        CloudListState.Loading -> {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "正在加载云端备份…",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("cloud-backup-loading")
            )
        }
        CloudListState.Empty -> {
            Text(
                "云端暂无备份。点击“上传当前完整备份”创建第一份。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("cloud-backup-empty")
            )
        }
        is CloudListState.Offline -> {
            Text(
                "离线：${state.message}。请检查网络，或到页面上方重新核对服务器地址与连接状态后刷新；本地训练和本地备份不受影响。",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("cloud-backup-offline")
            )
        }
        is CloudListState.Error -> {
            Text(
                if (state.needsLogin) {
                    "${state.message}。云备份不会在未登录状态下继续请求或修改本地数据。"
                } else {
                    "云端列表加载失败：${state.message}"
                },
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("cloud-backup-list-error")
            )
        }
        is CloudListState.Content -> {
            if (state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "第 ${state.page} / ${state.totalPages} 页 · 共 ${state.total} 份云端备份",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("cloud-backup-page-summary")
            )
            state.records.forEach { record ->
                CloudBackupRecordCard(
                    record = record,
                    actionsEnabled = actionsEnabled,
                    onDownload = { onDownload(record) },
                    onRequestDelete = { onRequestDelete(record) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onPreviousPage,
                    enabled = state.hasPrevious,
                    modifier = Modifier.weight(1f).testTag("cloud-backup-prev")
                ) { Text("上一页") }
                Button(
                    onClick = onNextPage,
                    enabled = state.hasNext,
                    modifier = Modifier.weight(1f).testTag("cloud-backup-next")
                ) { Text("下一页") }
            }
        }
    }
}

@Composable
private fun CloudBackupRecordCard(
    record: CloudBackupRecord,
    actionsEnabled: Boolean,
    onDownload: () -> Unit,
    onRequestDelete: () -> Unit
) {
    var showDetails by rememberSaveable(record.id) { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .testTag("cloud-backup-record-${record.id ?: record.fileName}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(record.fileName, fontWeight = FontWeight.SemiBold)
            Text(
                "${formatCloudBackupTime(record)} · ${formatCloudBackupSize(record.fileSize)}",
                style = MaterialTheme.typography.bodySmall
            )
            Text(record.summaryText(), style = MaterialTheme.typography.bodySmall)
            record.remark?.let {
                Text("备注：$it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                onClick = { showDetails = !showDetails },
                modifier = Modifier.testTag("cloud-backup-details-${record.id ?: record.fileName}")
            ) { Text(if (showDetails) "收起详情" else "查看详情") }
            if (showDetails) {
                Text("备份详情", fontWeight = FontWeight.SemiBold)
                Text("云端记录 ID：${record.id ?: "未知"}", style = MaterialTheme.typography.bodySmall)
                Text("文件名：${record.fileName}", style = MaterialTheme.typography.bodySmall)
                Text("创建时间：${formatCloudBackupTime(record)}", style = MaterialTheme.typography.bodySmall)
                Text("文件大小：${formatCloudBackupSize(record.fileSize)}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "版本：${record.version?.takeIf { it.isNotBlank() } ?: "未提供"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "备份类型：${when (record.backupType) {
                        1 -> "完整备份"
                        2 -> "增量备份"
                        else -> "未提供"
                    }}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "备注：${record.remark?.takeIf { it.isNotBlank() } ?: "无"}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(record.summaryText(), style = MaterialTheme.typography.bodySmall)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDownload,
                    enabled = actionsEnabled,
                    modifier = Modifier.weight(1f)
                        .testTag("cloud-backup-download-${record.id ?: record.fileName}")
                ) { Text("下载并预览") }
                TextButton(
                    onClick = onRequestDelete,
                    enabled = actionsEnabled,
                    modifier = Modifier.weight(1f)
                        .testTag("cloud-backup-delete-${record.id ?: record.fileName}")
                ) { Text("删除云端备份", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun CloudDownloadSection(
    state: CloudDownloadState,
    onConfirmRestore: (Boolean) -> Unit,
    onCancelRestore: () -> Unit,
    onRetryRestore: () -> Unit,
    onRetryDownload: (CloudBackupRecord) -> Unit
) {
    when (state) {
        CloudDownloadState.Idle -> Unit
        is CloudDownloadState.Downloading -> {
            HorizontalDivider()
            Text("正在下载并校验“${state.record.fileName}”", fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth().testTag("cloud-download-progress")
            )
            Text(
                "下载进度 ${state.progress}% · 下载完成前不会写入本地训练事实",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("cloud-download-progress-text")
            )
            OutlinedButton(
                onClick = onCancelRestore,
                modifier = Modifier.testTag("cloud-download-cancel")
            ) { Text("取消下载，不改本地") }
        }
        is CloudDownloadState.Preview -> {
            HorizontalDivider()
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("cloud-restore-preview")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "下载完成，先预览；尚未恢复本地数据",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text("来源：${state.record.fileName}", style = MaterialTheme.typography.bodySmall)
                    CloudPreviewSummary(state.preview, Modifier.testTag("cloud-restore-preview-summary"))
                    Text(
                        if (state.preview.isFull) {
                            "覆盖恢复会替换本机兼容资料；合并恢复按日期采用备份中的同日事实，并保留文件外日期。" +
                                "请明确选择恢复方式，取消不会修改本地数据。"
                        } else {
                            "这是增量备份，只能按日期合并：同一天采用文件事实，文件外日期保持不变。取消不会修改本地数据。"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (state.preview.isFull) {
                        Button(
                            onClick = { onConfirmRestore(true) },
                            modifier = Modifier.fillMaxWidth().testTag("cloud-restore-overwrite")
                        ) { Text("覆盖恢复（替换本机兼容资料）") }
                    }
                    val mergeModifier = Modifier.fillMaxWidth().testTag("cloud-restore-merge")
                    val mergeAction = { onConfirmRestore(false) }
                    if (state.preview.isFull) {
                        OutlinedButton(onClick = mergeAction, modifier = mergeModifier) {
                            Text("合并恢复（保留文件外日期）")
                        }
                    } else {
                        Button(onClick = mergeAction, modifier = mergeModifier) {
                            Text("合并增量（保留文件外日期）")
                        }
                    }
                    TextButton(
                        onClick = onCancelRestore,
                        modifier = Modifier.testTag("cloud-restore-cancel")
                    ) { Text("取消，不改本地") }
                }
            }
        }
        is CloudDownloadState.Restoring -> {
            HorizontalDivider()
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                if (state.overwrite) {
                    "正在一个事务中覆盖恢复“${state.record.fileName}”…"
                } else {
                    "正在一个事务中合并恢复“${state.record.fileName}”…"
                },
                modifier = Modifier.testTag("cloud-restore-running")
            )
        }
        is CloudDownloadState.Restored -> {
            HorizontalDivider()
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("cloud-restore-success")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        if (state.overwrite) "已覆盖恢复云端备份" else "已合并恢复云端备份",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(state.record.fileName)
                    CloudPreviewSummary(state.preview)
                    Text(
                        "恢复已在一个本地事务中完成；已有本地导出文件、自动备份和恢复点未被删除。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        is CloudDownloadState.Failure -> {
            HorizontalDivider()
            Text(
                state.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag(
                    if (state.preview == null) "cloud-download-error" else "cloud-restore-error"
                )
            )
            if (state.preview != null) {
                CloudPreviewSummary(state.preview)
                if (state.canRetry) {
                    OutlinedButton(
                        onClick = onRetryRestore,
                        modifier = Modifier.testTag("cloud-restore-retry")
                    ) { Text("重试${if (state.overwrite == true) "覆盖" else "合并"}恢复") }
                }
                TextButton(
                    onClick = onCancelRestore,
                    modifier = Modifier.testTag("cloud-restore-error-dismiss")
                ) { Text("取消，不再恢复") }
            } else {
                if (state.canRetry) {
                    OutlinedButton(
                        onClick = { onRetryDownload(state.record) },
                        modifier = Modifier.testTag("cloud-download-retry")
                    ) { Text("重试下载") }
                }
                TextButton(
                    onClick = onCancelRestore,
                    modifier = Modifier.testTag("cloud-download-error-dismiss")
                ) { Text("关闭") }
            }
        }
    }
}

@Composable
private fun CloudPreviewSummary(
    preview: CloudBackupPreview,
    modifier: Modifier = Modifier
) {
    val summary = preview.summary
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "版本 ${preview.version} · ${if (preview.isFull) "完整备份" else "增量备份"}",
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "有效日 ${summary.days}（文件日期键 ${summary.rawDayKeys}）· ${summary.actions} 个动作 · " +
                "${summary.templates} 个模板 · ${summary.entries} 条组记录 · ${summary.stages} 个阶段",
            style = MaterialTheme.typography.bodySmall
        )
        if (summary.archivedActions > 0) {
            Text("将为缺失动作建立 ${summary.archivedActions} 条隐藏归档", style = MaterialTheme.typography.bodySmall)
        }
        if (summary.ignoredEmptyDays > 0) {
            Text("将忽略 ${summary.ignoredEmptyDays} 个只含已下线字段的空日期", style = MaterialTheme.typography.bodySmall)
        }
        if (summary.ignoredLegacyFields.isNotEmpty()) {
            Text(
                "将忽略已下线或未知的日期字段：${summary.ignoredLegacyFields.joinToString("、")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CloudDeleteSection(
    state: CloudDeleteState,
    onRetryDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        CloudDeleteState.Idle, is CloudDeleteState.Confirmation -> Unit
        is CloudDeleteState.Deleting -> {
            HorizontalDivider()
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(
                "正在删除云端备份“${state.record.fileName}”…本地训练、导出文件与恢复点不会改变",
                modifier = Modifier.testTag("cloud-delete-running")
            )
        }
        is CloudDeleteState.Success -> {
            HorizontalDivider()
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .testTag("cloud-delete-success")
            ) {
                Text(
                    "已删除云端备份“${state.record.fileName}”。只删除了服务端记录和云端文件；" +
                        "本地训练、本地导出文件与已有本地恢复点未改变。",
                    modifier = Modifier.padding(12.dp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        is CloudDeleteState.Failure -> {
            HorizontalDivider()
            Text(
                state.message,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("cloud-delete-error")
            )
            if (state.canRetry) {
                OutlinedButton(
                    onClick = onRetryDelete,
                    modifier = Modifier.testTag("cloud-delete-retry")
                ) { Text("重试删除") }
            }
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cloud-delete-dismiss")
            ) { Text("关闭") }
        }
    }
}
