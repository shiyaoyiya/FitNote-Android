package com.fitnote.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.fitnote.app.R

/** 举报理由：与后端 ReportSubmitDTO.reason 的 1..5 对应。 */
val REPORT_REASONS: List<Pair<Int, String>> = listOf(
    1 to "广告引流",
    2 to "垃圾信息",
    3 to "不良信息",
    4 to "侵权抄袭",
    5 to "其他"
)

/**
 * 「···」更多菜单：点开后在按钮下方弹出实底玻璃菜单，当前只有「举报」一项。
 * 广场卡片和详情弹窗共用，未登录时由调用方先引导登录。
 */
@Composable
fun ReportMenuButton(
    onReport: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null,
    buttonSize: androidx.compose.ui.unit.Dp = 34.dp,
    menuTestTag: String? = null
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        LiquidGlassIconButton(
            iconRes = R.drawable.ic_more_vertical,
            contentDescription = "更多操作",
            onClick = { expanded = true },
            size = buttonSize,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
        if (expanded) {
            Popup(
                alignment = Alignment.BottomEnd,
                offset = IntOffset(0, 6),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                GlassPanel(
                    modifier = if (menuTestTag != null) Modifier.testTag(menuTestTag) else Modifier,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(4.dp),
                    solidSurface = true
                ) {
                    Row(
                        Modifier
                            .widthIn(min = 108.dp)
                            .clickable {
                                expanded = false
                                onReport()
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "举报",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/** 举报弹层：关闭统一走右上角 ×；理由必选，补充说明可选（≤200 字）。 */
@Composable
fun ReportDialog(
    targetName: String,
    submitting: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSubmit: (reason: Int, detail: String) -> Unit,
    testTag: String = "report-dialog"
) {
    var reason by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    GlassDialog(visible = true, onDismissRequest = { if (!submitting) onDismiss() }) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "举报内容",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(
                    onClick = { if (!submitting) onDismiss() },
                    enabled = !submitting,
                    modifier = Modifier.testTag("$testTag-close")
                )
            }
            if (targetName.isNotBlank()) {
                Text(
                    "“$targetName”",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text("请选择举报理由", fontWeight = FontWeight.SemiBold)
            REPORT_REASONS.forEach { (code, label) ->
                val selected = reason == code
                Row(
                    Modifier
                        .fillMaxWidth()
                        .fitLiquidGlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            blurRadius = 2.dp,
                            refractionHeight = 8.dp,
                            refractionAmount = 12.dp,
                            depthEffect = false,
                            shadowEnabled = false,
                            surfaceColor = if (selected) colors.primary.copy(alpha = .22f) else null,
                            fallbackColor = colors.surfaceVariant.copy(alpha = .35f)
                        )
                        .clickable(enabled = !submitting) { reason = code }
                        .testTag("$testTag-reason-$code")
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier
                            .size(16.dp)
                            .background(
                                if (selected) colors.primary else colors.onSurface.copy(alpha = .18f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Box(
                                Modifier
                                    .size(6.dp)
                                    .background(colors.surface, CircleShape)
                            )
                        }
                    }
                    Text(
                        label,
                        color = if (selected) colors.primary else colors.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
            GlassInputField(
                value = detail,
                onValueChange = { if (it.length <= 200 && !submitting) detail = it },
                label = "补充说明（可选）",
                placeholder = "例如：涉嫌广告引流，请管理员核实",
                enabled = !submitting,
                minLines = 2,
                maxLines = 4,
                inputModifier = Modifier.testTag("$testTag-detail"),
                supportingText = {
                    Text(
                        "${detail.length}/200",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            )
            error?.takeIf { it.isNotBlank() }?.let {
                Text(
                    it,
                    color = colors.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("$testTag-error")
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LiquidGlassButton(
                    text = "取消",
                    onClick = onDismiss,
                    enabled = !submitting,
                    modifier = Modifier.weight(1f).testTag("$testTag-cancel")
                )
                LiquidGlassButton(
                    text = if (submitting) "正在提交…" else "提交举报",
                    onClick = { if (reason != 0) onSubmit(reason, detail) },
                    enabled = reason != 0 && !submitting,
                    tint = colors.error,
                    modifier = Modifier.weight(1f).testTag("$testTag-submit")
                )
            }
        }
    }
}

/** 分享链接打不开等轻提示弹窗：只有右上角 × 关闭。 */
@Composable
fun NoticeDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    testTag: String = "notice-dialog"
) {
    GlassDialog(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag(testTag)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("$testTag-close"))
            }
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 操作成功的轻量提示胶囊（举报已提交等），几秒后由调用方自动清除。 */
@Composable
fun TransientMessagePill(message: String, modifier: Modifier = Modifier, testTag: String = "transient-message") {
    Box(
        modifier
            .fitLiquidGlassSurface(
                shape = RoundedCornerShape(percent = 50),
                blurRadius = 4.dp,
                refractionHeight = 12.dp,
                refractionAmount = 18.dp,
                shadowRadius = 8.dp,
                shadowOffsetY = 2.dp,
                surfaceColor = MaterialTheme.colorScheme.primary.copy(alpha = .20f),
                fallbackColor = MaterialTheme.colorScheme.surface
            )
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
    }
}