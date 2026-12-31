package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.FitCheckbox
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.update.UpdateCenter
import com.fitnote.app.update.UpdateManifest
import com.fitnote.app.update.UpdatePhase
import java.util.Locale

/** 折叠状态下更新说明最多显示的行数（约 15 行，常见 3 条更新说明可完整展示）。 */
private const val COLLAPSED_NOTES_LINES = 15

/**
 * 应用内更新弹窗（由 FitNoteRoot 在 GlassDialogHost 内挂载一次）。
 * 状态全部来自 [UpdateCenter.phase]：检查中 / 已是最新 / 发现新版本 / 下载中 / 已下载 / 失败。
 *
 * 排版约定：统一左对齐紧凑布局 —— 标题 + 版本/大小副标题合并为一行，说明卡片默认完整展示
 * 常见长度的更新说明（超出 15 行才折叠并给「展开全部」），底部两个操作按钮等宽并排，
 * 不再让小字与按钮各自单独占行。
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
                .padding(horizontal = 20.dp, vertical = 18.dp)
                .testTag("update-dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (val current = phase) {
                UpdatePhase.Idle -> Unit

                UpdatePhase.Checking -> {
                    UpdateDialogHeader(title = "检查更新")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.primary
                        )
                        Text(
                            "正在检查更新…",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                UpdatePhase.UpToDate -> {
                    UpdateDialogHeader(
                        title = "已是最新版本",
                        subtitle = "当前版本 v$currentName，已经是最新版本。",
                        onClose = { UpdateCenter.dismiss(context) },
                        closeModifier = Modifier.testTag("update-up-to-date-ok")
                    )
                }

                is UpdatePhase.Available -> {
                    val manifest = current.manifest
                    val force = manifest.isForce(currentCode)
                    val meta = buildList {
                        add("当前 v$currentName")
                        manifest.sizeBytes?.let { add("安装包 ${formatBytes(it)}") }
                    }.joinToString(" · ")
                    UpdateDialogHeader(
                        title = "发现新版本 v${manifest.versionName}",
                        subtitle = meta,
                        onClose = if (force) null else ({ UpdateCenter.dismiss(context, neverRemind) }),
                        closeModifier = Modifier.testTag("update-available-close")
                    )
                    UpdateNotesBlock(notes = manifest.notes)
                    if (!UpdateCenter.isReleaseBuild(context)) {
                        UpdateDebugTestHint(Modifier.testTag("update-debug-test-hint"))
                    }
                    if (force) {
                        Text(
                            "此版本为必要更新，更新完成后才能继续使用 FitNote。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.error
                        )
                    } else {
                        UpdateNeverRemindRow(
                            checked = neverRemind,
                            onCheckedChange = { neverRemind = it }
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!force) {
                            LiquidGlassButton(
                                text = "稍后",
                                onClick = { UpdateCenter.dismiss(context, neverRemind) },
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LiquidGlassButton(
                            text = "立即更新",
                            onClick = { UpdateCenter.startDownload(context) },
                            tint = colors.primary,
                            modifier = Modifier.weight(1f).testTag("update-start-download")
                        )
                    }
                }

                is UpdatePhase.Downloading -> {
                    val manifest = current.manifest
                    val progress = current.progress
                    UpdateDialogHeader(
                        title = "正在下载 v${manifest.versionName}",
                        subtitle = if (progress >= 0) {
                            "已下载 $progress% · 可在通知栏查看进度"
                        } else {
                            "正在下载… 可在通知栏查看进度"
                        }
                    )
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
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = colors.primary,
                            trackColor = colors.primary.copy(alpha = 0.16f)
                        )
                    }
                    UpdateActionRow {
                        LiquidGlassButton(
                            text = "取消下载",
                            onClick = { UpdateCenter.cancelDownload(context) },
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is UpdatePhase.Downloaded -> {
                    val manifest = current.manifest
                    val force = manifest.isForce(currentCode)
                    UpdateDialogHeader(
                        title = "v${manifest.versionName} 已下载",
                        subtitle = "安装包已通过 SHA-256 校验",
                        onClose = if (force) null else ({ UpdateCenter.dismiss(context, neverRemind) }),
                        closeModifier = Modifier.testTag("update-downloaded-close")
                    )
                    Text(
                        "点击安装并在系统页面确认覆盖安装即可完成更新；若系统提示“未知来源应用”，请允许 FitNote 安装应用后回到这里再次点击安装。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    if (!force) {
                        UpdateNeverRemindRow(
                            checked = neverRemind,
                            onCheckedChange = { neverRemind = it }
                        )
                    }
                    UpdateActionRow {
                        if (!force) {
                            LiquidGlassButton(
                                text = "稍后",
                                onClick = { UpdateCenter.dismiss(context, neverRemind) },
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        LiquidGlassButton(
                            text = "立即安装",
                            onClick = { UpdateCenter.installDownloaded(context) },
                            tint = colors.primary,
                            modifier = Modifier.weight(1f).testTag("update-install-downloaded")
                        )
                    }
                }

                is UpdatePhase.Failed -> {
                    val manifest = current.manifest
                    UpdateDialogHeader(
                        title = if (manifest != null) "更新下载失败" else "检查更新失败",
                        onClose = { UpdateCenter.dismiss(context) },
                        closeModifier = Modifier.testTag("update-failed-close")
                    )
                    Text(
                        current.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    UpdateActionRow {
                        LiquidGlassButton(
                            text = "重试",
                            onClick = {
                                if (manifest != null) UpdateCenter.startDownload(context)
                                else UpdateCenter.manualCheck(context)
                            },
                            tint = colors.primary,
                            modifier = Modifier.weight(1f).testTag("update-retry")
                        )
                    }
                }
            }
        }
    }
}

/** 统一标题区：左侧标题 + 可选副标题（版本/大小/进度），右侧可选圆形 × 关闭按钮。 */
@Composable
private fun UpdateDialogHeader(
    title: String,
    subtitle: String? = null,
    onClose: (() -> Unit)? = null,
    closeModifier: Modifier = Modifier
) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            UpdateDialogTitle(title)
            if (!subtitle.isNullOrBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (onClose != null) {
            DialogCloseIcon(
                onClick = onClose,
                modifier = closeModifier,
                size = 36.dp
            )
        }
    }
}

/** 底部操作区：等宽按钮并排铺满弹窗宽度，不再居中留大片空白。 */
@Composable
private fun UpdateActionRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        content()
    }
}

@Composable
private fun UpdateNeverRemindRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(end = 6.dp)
            .testTag("update-never-remind-row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        FitCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag("update-never-remind")
        )
        Text(
            text = "不再提醒此版本",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun UpdateDebugTestHint(modifier: Modifier = Modifier) {
    Text(
        "调试测试模式：可更新同版本号的 .debug 包（需同签名）",
        modifier = modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun UpdateDialogTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 26.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

/**
 * 更新说明卡片：
 * - 默认展示完整更新说明（最多 [COLLAPSED_NOTES_LINES] 行），常见 3 条说明不再被截断在固定高度里；
 * - 超出时以省略号收尾，并在卡片右上角提供「展开全部 / 收起」，展开后超出屏幕时可内部滚动。
 */
@Composable
private fun UpdateNotesBlock(notes: String) {
    val colors = MaterialTheme.colorScheme
    val content = remember(notes) { notes.trim().ifBlank { "问题修复与体验优化。" } }
    val notesStyle = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp)
    var expanded by remember(content) { mutableStateOf(false) }
    var collapsible by remember(content) { mutableStateOf(false) }
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val expandedMaxHeight = (screenHeight - 360.dp).coerceIn(300.dp, 480.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.primary.copy(alpha = 0.08f))
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 1.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "更新说明",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = colors.primary,
                fontWeight = FontWeight.SemiBold
            )
            if (collapsible) {
                Text(
                    text = if (expanded) "收起" else "展开全部",
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                        .testTag("update-notes-toggle"),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (expanded && collapsible) {
            Text(
                text = content,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = expandedMaxHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                style = notesStyle,
                color = colors.onSurface
            )
        } else {
            Text(
                text = content,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
                    .testTag("update-notes-text"),
                style = notesStyle,
                color = colors.onSurface,
                maxLines = COLLAPSED_NOTES_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result -> collapsible = result.hasVisualOverflow }
            )
        }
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
