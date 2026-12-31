package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * 统一玻璃提醒 / 警告确认框（#68 / #69）：替代系统默认 AlertDialog 外观。
 * 布局：警示图标（描线动画）+ 标题 + 关闭 × + 说明 + 底部操作按钮（取消 / 红色删除由调用方传入）。
 * 关闭仍走右上角圆形 ×，点遮罩 / 系统返回都触发 onDismissRequest，不执行确认动作。
 */
@Composable
fun GlassAlert(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    GlassDialog(visible = true, onDismissRequest = onDismissRequest) {
        GlassAlertContent(
            onDismissRequest = onDismissRequest,
            title = title,
            text = text,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
        )
    }
}

/** GlassAlert / GlassAlertV4 共用的警示图标 + 标题 + 说明 + 操作按钮内容。 */
@Composable
internal fun GlassAlertContent(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val motionEnabled = LocalMotionEnabled.current
    val iconStroke = remember { Animatable(0f) }
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        started = true
        if (motionEnabled) {
            iconStroke.animateTo(1f, tween(360))
        } else {
            iconStroke.snapTo(1f)
        }
    }
    Column(modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Canvas(Modifier.size(34.dp)) {
                    val stroke = 2.2.dp.toPx()
                    val radius = size.minDimension / 2f - stroke
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val sweep = 360f * (if (started) iconStroke.value else 0f)
                    drawArc(
                        color = colors.error,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - radius, center.y - radius),
                        size = androidx.compose.ui.geometry.Size(radius * 2f, radius * 2f),
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )
                    if (iconStroke.value > 0.35f) {
                        val a = ((iconStroke.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                        drawLine(
                            color = colors.error,
                            start = Offset(center.x, center.y - radius * 0.52f),
                            end = Offset(center.x, center.y + radius * 0.12f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                            alpha = a,
                        )
                        drawCircle(
                            color = colors.error,
                            radius = stroke * 0.65f,
                            center = Offset(center.x, center.y + radius * 0.48f),
                            alpha = a,
                        )
                    }
                }
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) { title() }
                DialogCloseIcon(onClick = onDismissRequest, size = 36.dp)
            }
            Spacer(Modifier.height(10.dp))
            text()
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
}