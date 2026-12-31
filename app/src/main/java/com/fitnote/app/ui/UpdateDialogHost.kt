package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.update.UpdateCenter
import com.fitnote.app.update.UpdateManifest
import com.fitnote.app.update.UpdatePhase
import java.util.Locale

/**
 * 应用内更新弹窗（由 FitNoteRoot 在 GlassDialogHost 内挂载一次）。
 * 状态全部来自 [UpdateCenter.phase]：检查中 / 已是最新 / 发现新版本 / 下载中 / 已下载 / 失败。
 */
@Composable
fun UpdateDialogHost() {
    val context = LocalContext.current
    val phase by UpdateCenter.phase.collectAsState()
    val visible by UpdateCenter.dialogVisible.collectAsState()
    if (!visible || phase is UpdatePhase.Idle) return
    val colors = MaterialTheme.colorScheme
    val currentCode = remember { UpdateCenter.currentVersionCode(context) }
    val currentName = remember { UpdateCenter.currentVersionName(context) }
    val displayedVersion = when (val current = phase) {
        is UpdatePhase.Available -> current.manifest.versionCode
        is UpdatePhase.Downloaded -> current.manifest.versionCode
        else -> null
    }
    // 勾选状态回显持久化的「不再提醒此版本」；弹窗每次重新打开或切换版本时重新读取。
    var neverRemind by remember(displayedVersion) {
        mutableStateOf(displayedVersion != null && UpdateCenter.ignoredVersion(context) == displayedVersion)
    }

    GlassDialogV4(
        visible = true,
        onDismissRequest = { UpdateCenter.dismiss(context, neverRemind) }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 22.dp)
                .testTag("update-dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (val current = phase) {
                UpdatePhase.Idle -> Unit

                UpdatePhase.Checking -> {
                    UpdateDialogTitle("检查更新")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Text("正在检查更新…", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                UpdatePhase.UpToDate -> {
                    // 纯提示：标题居中 + 右上角 × 关闭（沿用原「好的」按钮的 testTag），底部不再保留文字按钮。
                    Box(Modifier.fillMaxWidth()) {
                        UpdateDialogTitle("已是最新版本", Modifier.align(Alignment.Center))
                        DialogCloseIcon(
                            onClick = { UpdateCenter.dismiss(context) },
                            modifier = Modifier.align(Alignment.TopEnd).testTag("update-up-to-date-ok")
                        )
                    }
                    Text(
                        "当前版本 v$currentName，已经是最新版本。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                is UpdatePhase.Available -> {
                    val manifest = current.manifest
                    val force = manifest.isForce(currentCode)
                    UpdateDialogTitle("发现新版本 v${manifest.versionName}")
                    Text(
                        "当前版本 v$currentName · 新版本 v${manifest.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    UpdateNotesBlock(notes = manifest.notes)
                    if (manifest.sizeBytes != null) {
                        Text(
                            "安装包大小 ${formatBytes(manifest.sizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (!UpdateCenter.isReleaseBuild(context)) {
                        Text(
                            "调试包测试模式：可更新到同版本号的 .debug 安装包（需与当前调试包同一签名，且清单 apkUrl 指向 .debug 包）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("update-debug-test-hint")
                        )
                    }
                    if (force) {
                        Text(
                            "此版本为必要更新，更新完成后才能继续使用 FitNote。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        UpdateNeverRemindRow(
                            checked = neverRemind,
                            onCheckedChange = { neverRemind = it }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!force) {
                            TextButton(onClick = { UpdateCenter.dismiss(context, neverRemind) }) { Text("稍后") }
                        }
                        LiquidGlassButton(
                            text = "立即更新",
                            onClick = { UpdateCenter.startDownload(context) },
                            tint = colors.primary,
                            modifier = Modifier.testTag("update-start-download")
                        )
                    }
                }

                is UpdatePhase.Downloading -> {
                    val manifest = current.manifest
                    UpdateDialogTitle("正在下载 v${manifest.versionName}")
                    val progress = current.progress
                    if (progress >= 0) {
                        LinearProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colors.primary,
                            trackColor = colors.primary.copy(alpha = 0.16f)
                        )
                        Text(
                            "已下载 $progress% · 可在通知栏查看进度",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colors.primary,
                            trackColor = colors.primary.copy(alpha = 0.16f)
                        )
                        Text(
                            "正在下载… 可在通知栏查看进度",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { UpdateCenter.cancelDownload(context) }) { Text("取消下载") }
                }

                is UpdatePhase.Downloaded -> {
                    val manifest = current.manifest
                    val force = manifest.isForce(currentCode)
                    UpdateDialogTitle("v${manifest.versionName} 已下载")
                    Text(
                        "安装包已通过 SHA-256 校验。点击安装并在系统页面确认覆盖安装即可完成更新；若系统提示“未知来源应用”，请允许 FitNote 安装应用后回到这里再次点击安装。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (!force) {
                        UpdateNeverRemindRow(
                            checked = neverRemind,
                            onCheckedChange = { neverRemind = it }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!force) {
                            TextButton(onClick = { UpdateCenter.dismiss(context, neverRemind) }) { Text("稍后") }
                        }
                        LiquidGlassButton(
                            text = "立即安装",
                            onClick = { UpdateCenter.installDownloaded(context) },
                            tint = colors.primary,
                            modifier = Modifier.testTag("update-install-downloaded")
                        )
                    }
                }

                is UpdatePhase.Failed -> {
                    val manifest = current.manifest
                    // 标题居中 + 右上角 × 关闭（原「关闭」文字按钮），底部只保留「重试」。
                    Box(Modifier.fillMaxWidth()) {
                        UpdateDialogTitle(
                            if (manifest != null) "更新下载失败" else "检查更新失败",
                            Modifier.align(Alignment.Center)
                        )
                        DialogCloseIcon(
                            onClick = { UpdateCenter.dismiss(context) },
                            modifier = Modifier.align(Alignment.TopEnd).testTag("update-failed-close")
                        )
                    }
                    Text(
                        current.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassButton(
                            text = "重试",
                            onClick = {
                                if (manifest != null) UpdateCenter.startDownload(context)
                                else UpdateCenter.manualCheck(context)
                            },
                            tint = colors.primary,
                            modifier = Modifier.testTag("update-retry")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateNeverRemindRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .testTag("update-never-remind-row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        FitCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag("update-never-remind")
        )
        Text(
            text = "不再提醒此版本",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UpdateDialogTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun UpdateNotesBlock(notes: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 180.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.primary.copy(alpha = 0.07f))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            "更新说明",
            style = MaterialTheme.typography.labelMedium,
            color = colors.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            notes.ifBlank { "问题修复与体验优化。" },
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurface
        )
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "-"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    }
}

/** Kept for callers that want to know whether a manifest should be treated as forced. */
fun UpdateManifest.isForcedUpdate(currentVersionCode: Long): Boolean = isForce(currentVersionCode)