package com.fitnote.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.domain.PartTrendBucket
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.rememberFitHaptics
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * 部位趋势柱状图：补全横/纵轴刻度，长按选中并左右拖动切换柱子（每切一根短震一次），
 * 选中柱顶部浮出组数详情，其余柱淡到 0.3。
 */
@Composable
fun PartTrendBarChart(
    values: List<PartTrendBucket>,
    dimension: SummaryDimension,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
    replayKey: Any? = null,
    ready: Boolean = true
) {
    val numbers = values.map { it.value(dimension) }
    val rawMax = numbers.maxOfOrNull { abs(it) } ?: 1.0
    val tickCount = 4
    val tickStep = ceil(rawMax / tickCount).coerceAtLeast(1.0)
    val axisMax = tickStep * tickCount
    val motion = LocalMotionEnabled.current
    val count = numbers.size
    val stepMs = if (count <= 1) 0f else min(
        Motion.BarGrowStep.toFloat(),
        ((Motion.BarGrowMaxTotal - Motion.BarGrowItem).coerceAtLeast(0)).toFloat() / (count - 1)
    )
    val totalMs = Motion.BarGrowItem + stepMs * (count - 1).coerceAtLeast(0)
    val growth = remember { Animatable(if (motion) 0f else 1f) }
    var selectedBar by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(numbers, dimension) { selectedBar = null }
    val barAlphas = numbers.indices.map { i ->
        animateFloatAsState(
            targetValue = if (selectedBar == null || selectedBar == i) 1f else 0.3f,
            animationSpec = tween(180),
            label = "barAlpha$i"
        )
    }
    LaunchedEffect(numbers, dimension, replayKey, motion, ready) {
        if (!motion || count == 0) {
            growth.snapTo(1f)
            return@LaunchedEffect
        }
        if (!ready) {
            growth.snapTo(0f)
            return@LaunchedEffect
        }
        growth.snapTo(0f)
        growth.animateTo(1f, tween(totalMs.toInt().coerceAtLeast(1), easing = LinearEasing))
    }
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val haptics = rememberFitHaptics()
    val axisColor = colors.onSurfaceVariant.copy(alpha = 0.45f)
    val tickStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = 9.sp)
    val tooltipStyle = TextStyle(color = colors.background, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    Canvas(
        modifier.pointerInput(numbers.size, dimension) {
            val leftPad = 24.dp.toPx()
            fun pick(x: Float): Int? {
                if (x < leftPad) return null
                val gapPx = 5.dp.toPx()
                val countSafe = numbers.size.coerceAtLeast(1)
                val barWidth = ((size.width - leftPad - gapPx * (countSafe - 1)) / countSafe).coerceAtLeast(1f)
                val idx = ((x - leftPad) / (barWidth + gapPx)).toInt()
                return idx.takeIf { it in numbers.indices }
            }
            // 长按阈值比系统默认的 ~500ms 更短：280ms 就浮出详情并震动，再左右拖动切换柱子。
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val held = withTimeoutOrNull(280L) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                            ?: return@withTimeoutOrNull false
                        if (!change.pressed || change.isConsumed ||
                            (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) {
                            return@withTimeoutOrNull false
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    false
                } == null
                if (!held) return@awaitEachGesture
                val startIdx = pick(down.position.x)
                if (startIdx != null) {
                    selectedBar = startIdx
                    haptics.longPress()
                }
                down.consume()
                drag(down.id) { change ->
                    change.consume()
                    val idx = pick(change.position.x)
                    if (idx != null && idx != selectedBar) {
                        selectedBar = idx
                        haptics.tick()
                    }
                }
                selectedBar = null
            }
        }
    ) {
        val gap = 5.dp.toPx()
        val leftPad = 24.dp.toPx()
        val topPad = 20.dp.toPx()
        val bottomPad = 4.dp.toPx()
        val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)
        val plotWidth = (size.width - leftPad).coerceAtLeast(1f)
        val bottomY = size.height - bottomPad
        val barWidth = ((plotWidth - gap * (numbers.size - 1).coerceAtLeast(0)) /
            numbers.size.coerceAtLeast(1)).coerceAtLeast(1f)

        // 纵轴 + 刻度线/刻度值（0 ~ 取整后的最大值，共 4 格）
        drawLine(axisColor, Offset(leftPad, topPad), Offset(leftPad, bottomY), strokeWidth = 1.dp.toPx())
        for (i in 0..tickCount) {
            val y = bottomY - plotHeight * i / tickCount
            drawLine(axisColor, Offset(leftPad - 3.dp.toPx(), y), Offset(leftPad, y), strokeWidth = 1.dp.toPx())
            if (i > 0) {
                drawLine(
                    colors.onSurfaceVariant.copy(alpha = 0.12f),
                    Offset(leftPad, y), Offset(size.width, y), strokeWidth = 1.dp.toPx()
                )
            }
            val layout = measurer.measure((tickStep * i).toInt().toString(), tickStyle)
            drawText(layout, topLeft = Offset(leftPad - layout.size.width - 5.dp.toPx(), y - layout.size.height / 2f))
        }
        // 横轴
        drawLine(axisColor, Offset(leftPad, bottomY), Offset(size.width, bottomY), strokeWidth = 1.dp.toPx())

        val elapsedMs = growth.value * totalMs
        numbers.forEachIndexed { index, value ->
            val fullHeight = (abs(value) / axisMax * plotHeight).toFloat().coerceAtLeast(2f)
            val height = if (value <= 0.0) {
                2f
            } else {
                val local = ((elapsedMs - index * stepMs) / Motion.BarGrowItem).coerceIn(0f, 1f)
                (fullHeight * Motion.decelerate(local)).coerceAtLeast(2f)
            }
            val left = leftPad + index * (barWidth + gap)
            val top = bottomY - height
            drawRoundRect(
                color.copy(alpha = .82f * (barAlphas.getOrNull(index)?.value ?: 1f)),
                Offset(left, top),
                Size(barWidth, height),
                CornerRadius(4f, 4f)
            )
            if (selectedBar == index) {
                drawRoundRect(
                    color.copy(alpha = 0.9f),
                    Offset(left, top),
                    Size(barWidth, height),
                    CornerRadius(4f, 4f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
        // 浮层统一在全部柱子画完之后再画，避免右侧更高的柱子盖住选中柱的提示。
        val selected = selectedBar?.takeIf { it in numbers.indices }
        if (selected != null) {
            val value = numbers[selected]
            val fullHeight = (abs(value) / axisMax * plotHeight).toFloat().coerceAtLeast(2f)
            val height = if (value <= 0.0) {
                2f
            } else {
                val local = ((elapsedMs - selected * stepMs) / Motion.BarGrowItem).coerceIn(0f, 1f)
                (fullHeight * Motion.decelerate(local)).coerceAtLeast(2f)
            }
            val left = leftPad + selected * (barWidth + gap)
            val top = bottomY - height
            val bucket = values.getOrNull(selected)
            val line1 = bucket?.label ?: ""
            val line2 = "${value.toInt()}组 · ${String.format("%.0f", bucket?.volumeKg ?: 0.0)}kg"
            val layout1 = measurer.measure(line1, tooltipStyle)
            val layout2 = measurer.measure(line2, tooltipStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Normal))
            val boxW = maxOf(layout1.size.width, layout2.size.width) + 16.dp.toPx()
            val boxH = layout1.size.height + layout2.size.height + 10.dp.toPx()
            val centerX = left + barWidth / 2f
            val boxLeft = (centerX - boxW / 2f).coerceIn(0f, (size.width - boxW).coerceAtLeast(0f))
            val boxTop = (top - boxH - 4.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                colors.onSurface,
                Offset(boxLeft, boxTop),
                Size(boxW, boxH),
                CornerRadius(10.dp.toPx(), 10.dp.toPx())
            )
            drawText(
                layout1,
                topLeft = Offset(boxLeft + (boxW - layout1.size.width) / 2f, boxTop + 4.dp.toPx())
            )
            drawText(
                layout2,
                topLeft = Offset(boxLeft + (boxW - layout2.size.width) / 2f, boxTop + 4.dp.toPx() + layout1.size.height)
            )
        }
    }
}


