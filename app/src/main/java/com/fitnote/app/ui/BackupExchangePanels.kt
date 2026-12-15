package com.fitnote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.BackupDirectoryState
import java.text.DateFormat
import java.util.Date

@Composable
internal fun BackupDirectoryPanel(
    state: BackupDirectoryState,
    busy: Boolean,
    onChooseDirectory: () -> Unit,
    onRescan: () -> Unit,
    onSaveToDirectory: () -> Unit,
    onPreview: (String) -> Unit
) {
    Panel(Modifier.fillMaxWidth()) {
        Text("本地备份目录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "通过 Android 系统目录选择器授权一个目录。应用只列出其中的 .json 文件，并逐份校验版本 1.0 完整备份。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            if (state.treeUri == null) "尚未选择备份目录" else "当前目录：${state.displayName ?: "已选目录"}",
            fontWeight = FontWeight.SemiBold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onChooseDirectory,
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("backup-directory-select")
            ) { Text(if (state.treeUri == null) "选择备份目录" else "更换备份目录") }
            OutlinedButton(
                onClick = onSaveToDirectory,
                enabled = state.treeUri != null && state.writable && !busy,
                modifier = Modifier.weight(1f).testTag("backup-directory-save")
            ) { Text("保存完整备份") }
        }
        if (state.treeUri != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRescan,
                    enabled = !busy,
                    modifier = Modifier.testTag("backup-directory-rescan")
                ) { Text("重新扫描") }
                Text(
                    "有效 ${state.files.count { it.valid }} · 无效 ${state.files.count { !it.valid }}",
                    modifier = Modifier.testTag("backup-directory-count"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!state.loading && !state.writable && state.error == null) {
                Text(
                    "该目录只授予了读取权限，可以预览和恢复，但不能由应用写入。如需保存，请重新选择并允许写入。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        if (state.loading) Text("正在扫描备份文件…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        state.error?.let { Text("目录读取失败：$it", color = MaterialTheme.colorScheme.error) }
        if (state.treeUri != null && !state.loading && state.error == null) {
            if (state.files.isEmpty()) {
                Text("该目录暂无 .json 文件。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                state.files.forEachIndexed { index, file ->
                    if (index > 0) HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(file.name, fontWeight = FontWeight.SemiBold)
                        val modified = if (file.modifiedAt > 0) {
                            DateFormat.getDateTimeInstance().format(Date(file.modifiedAt))
                        } else {
                            "时间未知"
                        }
                        val size = if (file.size >= 0) formatBackupFileSize(file.size) else "大小未知"
                        Text("$modified · $size", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (file.valid && file.summary != null) {
                            val summary = file.summary
                            Text(
                                "有效备份 · ${summary.days} 个有效日 · ${summary.actions} 个动作 · ${summary.templates} 个模板 · ${summary.entries} 条组记录",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            OutlinedButton(
                                onClick = { onPreview(file.documentUri) },
                                enabled = !busy,
                                modifier = Modifier.testTag("backup-directory-preview")
                            ) { Text("校验并预览恢复") }
                        } else {
                            Text(
                                "无效备份：${file.error ?: "格式校验失败"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BackupTextExchangePanel(
    text: String,
    busy: Boolean,
    onTextChange: (String) -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onPaste: () -> Unit,
    onPreview: () -> Unit
) {
    Panel(Modifier.fillMaxWidth()) {
        Text("备份文本交换", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "完整备份 JSON 可复制、粘贴或通过 Android 系统分享；内容直接来自当前完整导出，明文不加密。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onCopy,
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("backup-copy")
            ) { Text("复制完整 JSON") }
            OutlinedButton(
                onClick = onShare,
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("backup-share")
            ) { Text("分享完整 JSON") }
        }
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 128.dp).testTag("backup-text-input"),
            label = { Text("粘贴完整备份 JSON") },
            placeholder = { Text("在此粘贴版本 1.0 的 FitNote 备份文本") },
            minLines = 4,
            maxLines = 8
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onPaste,
                enabled = !busy,
                modifier = Modifier.weight(1f).testTag("backup-text-paste")
            ) { Text("粘贴剪贴板") }
            Button(
                onClick = onPreview,
                enabled = text.isNotBlank() && !busy,
                modifier = Modifier.weight(1f).testTag("backup-text-preview")
            ) { Text("校验并预览") }
        }
    }
}

private fun formatBackupFileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
