package com.fitnote.app.cloudbackup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
    onRetryUpload: () -> Unit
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
            "上传当前完整本地备份（明文 JSON，包含训练和身体资料）。上传只读取本地导出，不会修改本地数据库。",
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
        Button(
            onClick = { onUpload(note) },
            enabled = state.upload !is CloudUploadState.Uploading,
            modifier = Modifier.fillMaxWidth().testTag("cloud-backup-upload")
        ) {
            Text(
                when (val upload = state.upload) {
                    is CloudUploadState.Uploading -> "正在上传 ${upload.progress}%"
                    else -> "上传当前完整备份"
                }
            )
        }

        when (val upload = state.upload) {
            CloudUploadState.Idle -> Unit
            is CloudUploadState.Uploading -> {
                LinearProgressIndicator(
                    progress = { upload.progress / 100f },
                    modifier = Modifier.fillMaxWidth().testTag("cloud-backup-progress")
                )
                Text(
                    "上传进度 ${upload.progress}% · 正在只读导出并发送完整备份",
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
                label = { Text("搜索文件名或备注") },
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
            onPreviousPage = onPreviousPage
        )
    }
}

@Composable
private fun CloudBackupList(
    state: CloudListState,
    onNextPage: () -> Unit,
    onPreviousPage: () -> Unit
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
                CloudBackupRecordCard(record)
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
private fun CloudBackupRecordCard(record: CloudBackupRecord) {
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
        }
    }
}
