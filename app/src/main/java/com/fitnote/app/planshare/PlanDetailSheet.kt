package com.fitnote.app.planshare

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassMorphDialog
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.ReportMenuButton
import com.fitnote.app.ui.components.fitFlatCardSurface
import com.fitnote.app.ui.colorFromHex

/**
 * 计划详情弹窗：与模板广场详情（TemplateSquareDetailDialog）同一套液态玻璃模态风格。
 * 收藏入口已随计划广场下线而移除；底部只保留「使用这份计划」，关闭按钮（× 圆形玻璃图标）放在弹窗右上角、
 * 模式徽标右侧。
 */
@Composable
fun PlanDetailDialog(
    detail: PlanSquareDetailState,
    sourceBounds: Rect,
    importing: Boolean,
    importError: String?,
    signedIn: Boolean,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onLogin: () -> Unit,
    onRequestImport: () -> Unit,
    onReport: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val actionSurface = if (dark) Color(0xFF1C1C1C) else Color.White
    val summary = detail.summary
    val canImport = !detail.loading && detail.days.isNotEmpty() && !importing
    val detailContent: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("plan-detail-dialog")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 标题行：封面色点 + 计划名 + 模式徽标（循环 N 天 / 周计划）。
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .size(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colorFromHex(summary.coverColor, Color(0xFF378BFF)))
                )
                Text(
                    summary.name,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.primary, RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        summary.modeLabel,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                // 更多（举报）与关闭按钮放在弹窗右上角（模式徽标右侧），底部不再保留关闭按钮。
                if (summary.id > 0L) {
                    ReportMenuButton(
                        onReport = onReport,
                        testTag = "plan-detail-report",
                        menuTestTag = "plan-detail-report-menu"
                    )
                }
                DialogCloseIcon(
                    onClick = onClose,
                    modifier = Modifier.testTag("plan-detail-close")
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "作者：${summary.authorLabel}",
                    Modifier.weight(1f).testTag("plan-detail-author"),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "浏览 ${summary.viewCount} · 下载 ${summary.downloadCount}",
                    modifier = Modifier.testTag("plan-detail-counts"),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            PlanStrip(summary.dayStrip)
            Text(
                "动作 ${summary.actionCount} · 组数 ${summary.totalSets}",
                modifier = Modifier.testTag("plan-detail-totals"),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            // 限高滚动区：说明 + 逐天安排都在弹窗内部滚动，长计划不会把按钮顶出屏幕。
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 356.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (summary.description.isNotBlank()) {
                    Text("说明", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        summary.description,
                        modifier = Modifier.testTag("plan-detail-description"),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text("逐天安排", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                when {
                    detail.loading && detail.days.isEmpty() -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("plan-detail-loading"))
                        Text("正在加载详情…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }

                    detail.error != null && detail.days.isEmpty() -> Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(detail.error, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        LiquidGlassButton(
                            "重试",
                            onClick = onRetry,
                            compact = true,
                            modifier = Modifier.testTag("plan-detail-retry")
                        )
                    }

                    detail.days.isEmpty() -> Text(
                        "这份计划暂无日程安排",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )

                    else -> {
                        if (detail.error != null) {
                            Text(
                                if (detail.fromCache) "详情未更新，当前显示缓存（非实时）" else detail.error,
                                color = colors.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        detail.days.forEach { day ->
                            PlanDetailDayCard(day = day, actionSurface = actionSurface)
                        }
                    }
                }
            }
            importError?.let {
                Text(
                    it,
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("plan-import-error")
                )
            }
            LiquidGlassButton(
                text = when {
                    !signedIn -> "登录后使用"
                    importing -> "正在导入…"
                    else -> "使用这份计划"
                },
                onClick = { if (signedIn) onRequestImport() else onLogin() },
                enabled = canImport,
                tint = colors.primary,
                modifier = Modifier.fillMaxWidth().testTag("plan-detail-import")
            )
        }
    }
    if (sourceBounds.width > 0f && sourceBounds.height > 0f) {
        GlassMorphDialog(
            visible = true,
            sourceBounds = sourceBounds,
            onDismissRequest = onClose,
            maxWidth = 560.dp,
            verticalMargin = 24.dp,
            contentPadding = 0.dp,
            panelCornerRadius = 30.dp,
            adaptiveMotion = true
        ) { detailContent() }
    } else {
        GlassDialog(visible = true, onDismissRequest = onClose) { detailContent() }
    }
}

/** 单天卡片：第一行「第 N 天 · 模板名 · N 个动作」，下面逐行动作名 + 目标组数。 */
@Composable
private fun PlanDetailDayCard(day: PlanDetailDay, actionSurface: Color) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .fitFlatCardSurface(
                shape = RoundedCornerShape(14.dp),
                color = actionSurface,
                shadowElevation = 0.dp
            )
            .testTag("plan-detail-day-${day.day}")
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "第 ${day.day} 天",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
            if (day.isTraining) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(colorFromHex(day.color ?: "", Color(0xFF378BFF)))
                )
                Text(
                    day.templateName ?: "训练日",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${day.actions.size} 个动作",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant
                )
            } else {
                Text(
                    "休息日",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
        }
        if (day.isTraining) {
            day.actions.forEachIndexed { index, action ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .testTag("plan-detail-day-${day.day}-action-$index"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        action.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${action.targetSets} 组",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }
            }
        }
    }
}

@Composable
fun PlanImportDialog(
    state: PlanSquareUiState,
    onConfirm: () -> Unit,
    onCancel: () -> Unit
) {
    val preview = state.importPreview ?: return
    GlassDialog(visible = true, onDismissRequest = onCancel) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp).testTag("plan-import-dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("确认导入这份计划", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
            if (preview.repeated) {
                Text(
                    "这份计划之前导入过：将再生成一套新模板并替换当前计划。",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            val snapshot = preview.snapshot
            Text(
                "将替换你当前的 ${if (snapshot.mode == "weekly") "周" else "循环"} 计划（共 ${snapshot.length} 天）；" +
                    "另一种模式的计划不受影响。",
                style = MaterialTheme.typography.bodySmall
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                snapshot.days.forEach { day ->
                    Text(
                        "第 ${day.day} 天：" + if (day.isTraining) {
                            val actions = day.actions.joinToString("、") { "${it.name}×${it.targetSets}" }
                            "${day.templateName}（$actions）"
                        } else "休息日",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            state.importError?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidGlassButton(
                    "取消",
                    onClick = onCancel,
                    modifier = Modifier.weight(1f).testTag("plan-import-cancel")
                )
                LiquidGlassButton(
                    "确认导入",
                    onClick = onConfirm,
                    enabled = !state.importing,
                    modifier = Modifier.weight(1f).testTag("plan-import-confirm")
                )
            }
        }
    }
}

@Composable
fun PlanImportMessageDialog(
    message: String,
    onDismiss: () -> Unit
) {
    GlassDialog(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp).testTag("plan-import-message-dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 纯完成提示：右上角 × 关闭（保留原「好的」按钮的 testTag），底部不再保留文字按钮。
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "导入完成",
                    Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("plan-import-message-dismiss"))
            }
            Text(message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("plan-import-message"))
        }
    }
}