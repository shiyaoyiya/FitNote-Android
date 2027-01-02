package com.fitnote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.backup.AutoBackupChannelStatus
import com.fitnote.app.backup.AutoBackupCheckResult
import com.fitnote.app.backup.AutoBackupOutcome
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val autoBackupClockFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val autoBackupDateFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

private fun formatAutoBackupTime(day: String?, atMillis: Long, today: String): String {
    if (atMillis <= 0L) return ""
    val zone = ZoneId.systemDefault()
    val time = autoBackupClockFormatter.format(Instant.ofEpochMilli(atMillis).atZone(zone))
    return when {
        day == today -> "今天 $time"
        day != null -> autoBackupDateFormatter.format(Instant.ofEpochMilli(atMillis).atZone(zone))
        else -> time
    }
}

private fun shortReason(message: String?): String {
    val text = message?.trim().orEmpty()
    if (text.isEmpty()) return "未知原因"
    return if (text.length > 16) text.take(15) + "…" else text
}

private fun shortTrailingMessage(message: String?): String {
    val text = message?.trim().orEmpty()
    return when {
        text.isEmpty() -> "未知原因"
        text.contains("未登录") -> "未登录"
        text.contains("未选择备份目录") -> "未选目录"
        text.contains("只读") -> "目录只读"
        text.length > 8 -> text.take(7) + "…"
        else -> text
    }
}

/** 日历「更多」弹窗里“自动备份”行尾的简短状态（行尾空间有限，只放一眼能读完的字）。 */
internal fun autoBackupMoreTrailing(state: AutoBackupState, today: String = LocalDate.now().toString()): String {
    if (!state.enabled) return "未开启"
    if (state.running) return "备份中…"
    val channels = listOf(state.cloud, state.local)
    val todaySuccess = channels
        .filter { it.successDay == today && it.successAtMillis > 0L }
        .maxByOrNull { it.successAtMillis }
    if (todaySuccess != null) {
        val time = formatAutoBackupTime(todaySuccess.successDay, todaySuccess.successAtMillis, today)
        val label = if (todaySuccess.outcome == AutoBackupOutcome.SUCCESS && todaySuccess.manual) "已手动备份" else "成功"
        return if (time.isEmpty()) label else "$time $label"
    }
    val latest = channels.filter { it.outcome != null }.maxByOrNull { it.atMillis } ?: return "已开启"
    val prefix = formatAutoBackupTime(latest.day, latest.atMillis, today)
    val label = when (latest.outcome) {
        AutoBackupOutcome.SUCCESS -> if (latest.manual) "手动备份完成" else "成功"
        AutoBackupOutcome.FAILED -> "失败：${shortTrailingMessage(latest.message)}"
        AutoBackupOutcome.SKIPPED -> "跳过：${shortTrailingMessage(latest.message)}"
        null -> return "已开启"
    }
    return if (prefix.isEmpty()) label else "$prefix $label"
}

/** 备份页本地/云端两页的只读小字提示。 */
internal fun autoBackupBackupPageHint(state: AutoBackupState, today: String = LocalDate.now().toString()): String {
    if (!state.enabled) return "自动备份：未开启（可在日历右上角「更多」里开启）"
    val summary = autoBackupSummary(state, today)
    return "自动备份：已开启，每次打开时检查 · " +
        if (state.running) "正在备份…" else (summary?.let { "上次：$it" } ?: "尚未执行")
}

/** 汇总两个通道最近一次结果：今天有成功优先展示成功；否则展示最近一次失败/跳过。 */
internal fun autoBackupSummary(state: AutoBackupState, today: String = LocalDate.now().toString()): String? {
    val channels = listOf(state.cloud, state.local)
    val todaySuccess = channels
        .filter { it.outcome == AutoBackupOutcome.SUCCESS && it.day == today }
        .maxByOrNull { it.atMillis }
    if (todaySuccess != null) {
        return "${formatAutoBackupTime(todaySuccess.day, todaySuccess.atMillis, today)} " +
            if (todaySuccess.manual) "已手动备份" else "成功"
    }
    val latest = channels.filter { it.outcome != null }.maxByOrNull { it.atMillis } ?: return null
    val prefix = formatAutoBackupTime(latest.day, latest.atMillis, today)
    val label = when (latest.outcome) {
        AutoBackupOutcome.SUCCESS -> if (latest.manual) "手动备份完成" else "成功"
        AutoBackupOutcome.FAILED -> "失败：${shortReason(latest.message)}"
        AutoBackupOutcome.SKIPPED -> "已跳过：${shortReason(latest.message)}"
        null -> return null
    }
    return if (prefix.isEmpty()) label else "$prefix $label"
}

/** 设置弹窗里单个通道的详细状态：最近备份结果 + 最近一次检查的结果（两行）。 */
internal fun autoBackupChannelLine(
    label: String,
    status: AutoBackupChannelStatus,
    today: String = LocalDate.now().toString()
): String {
    val backupText = when (status.outcome) {
        null -> "尚未备份"
        AutoBackupOutcome.SUCCESS -> {
            val whenText = formatAutoBackupTime(status.day, status.atMillis, today)
            val timePart = if (whenText.isEmpty()) "" else "$whenText "
            "$timePart${if (status.manual) "手动备份完成" else "自动备份完成"}"
        }
        AutoBackupOutcome.FAILED -> {
            val whenText = formatAutoBackupTime(status.day, status.atMillis, today)
            val timePart = if (whenText.isEmpty()) "" else "$whenText "
            "${timePart}失败（${shortReason(status.message)}）"
        }
        AutoBackupOutcome.SKIPPED -> {
            val whenText = formatAutoBackupTime(status.day, status.atMillis, today)
            val timePart = if (whenText.isEmpty()) "" else "$whenText "
            "${timePart}已跳过（${shortReason(status.message)}）"
        }
    }
    val checkText = status.checkResult?.let { result ->
        val whenText = formatAutoBackupTime(status.checkDay, status.checkAtMillis, today)
        val timePart = if (whenText.isEmpty()) "" else "$whenText · "
        val labelText = when (result) {
            AutoBackupCheckResult.BACKED_UP -> "已备份"
            AutoBackupCheckResult.NO_CHANGE -> "无新内容"
            AutoBackupCheckResult.FAILED -> "失败（${shortReason(status.checkMessage)}）"
            AutoBackupCheckResult.SKIPPED -> "已跳过（${shortReason(status.checkMessage)}）"
            AutoBackupCheckResult.DEFERRED -> "训练中，结束后自动备份"
        }
        "${label}最近检查：$timePart$labelText"
    } ?: "${label}最近检查：尚未检查"
    return "${label}最近备份：$backupText\n$checkText"
}

@Composable
internal fun AutoBackupSettingsDialogContent(
    state: AutoBackupState,
    onEnabledChange: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val today = LocalDate.now().toString()
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("auto-backup-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "自动备份",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("auto-backup-close"))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("开启自动备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "每次打开软件时检查，有新增内容才备份；训练中顺延到训练结束",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            LiquidGlassToggle(
                checked = state.enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.testTag("auto-backup-toggle")
            )
        }
        HorizontalDivider(color = colors.primary.copy(alpha = 0.18f))
        Text("规则说明", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        AutoBackupRuleLine("云端：已登录时上传一份完整快照；云端合计最多保留 10 份（手动 + 自动），超出由服务端自动删除最旧的。")
        AutoBackupRuleLine("本地：已选择备份目录且可写时保存一份完整快照；只清理自动文件、保留最近 10 份，手动文件不会被自动删除。")
        AutoBackupRuleLine("检查规则：每次打开软件（以及训练结束）时会与上一次成功备份对比，有变化才备份；没有变化不生成文件；只改深色模式、液态玻璃这类本机外观不算变化。")
        AutoBackupRuleLine("手动备份：手动备份同样会更新对比基准，之后没变化不会重复自动备份。")
        AutoBackupRuleLine("失败与跳过：失败等下次打开软件时自动重试；未登录/未选目录会跳过并显示原因；不弹通知、不弹窗。")
        AutoBackupRuleLine("开关只保存在本机，不随备份迁移。")
        HorizontalDivider(color = colors.primary.copy(alpha = 0.18f))
        Text("最近结果", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
        Text(
            autoBackupChannelLine("云端", state.cloud, today),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.testTag("auto-backup-cloud-status")
        )
        Text(
            autoBackupChannelLine("本地", state.local, today),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            modifier = Modifier.testTag("auto-backup-local-status")
        )
        if (state.enabled) {
            Spacer(Modifier.height(2.dp))
            LiquidGlassButton(
                text = if (state.running) "备份中…" else "立即检查并备份",
                onClick = onRetry,
                enabled = !state.running,
                compact = true,
                modifier = Modifier.testTag("auto-backup-retry")
            )
        }
    }
}

@Composable
private fun AutoBackupRuleLine(text: String) {
    Text(
        "• $text",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}