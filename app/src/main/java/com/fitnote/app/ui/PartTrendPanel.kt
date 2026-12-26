package com.fitnote.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fitnote.app.domain.PartTrendBucket
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.Motion
import kotlin.math.abs
import kotlin.math.min

/** Bar chart over part-trend buckets (used by the training-sets page, sets dimension). */
@Composable
fun PartTrendBarChart(
    values: List<PartTrendBucket>,
    dimension: SummaryDimension,
    color: Color,
    modifier: Modifier = Modifier,
    /** 变化时重播生长（例如从统计另一个子页切回本子页）；数据本身变化（换部位/换月）也会重播。 */
    replayKey: Any? = null,
    /** 页面真正可见后才开始第一次生长：顶部大页轻推期间页面还在屏外，先保持 0 高度等待，避免动画在不可见时跑完。 */
    ready: Boolean = true
) {
    val numbers = values.map { it.value(dimension) }
    val max = numbers.maxOfOrNull { abs(it) }?.coerceAtLeast(1.0) ?: 1.0
    val motion = LocalMotionEnabled.current
    val count = numbers.size
    // 相邻柱子间隔：默认 45ms；桶数多时压缩，让整张图的总时长封顶在 BarGrowMaxTotal。
    val stepMs = if (count <= 1) 0f else min(
        Motion.BarGrowStep.toFloat(),
        ((Motion.BarGrowMaxTotal - Motion.BarGrowItem).coerceAtLeast(0)).toFloat() / (count - 1)
    )
    val totalMs = Motion.BarGrowItem + stepMs * (count - 1).coerceAtLeast(0)
    // 0→1 的线性总进度，由每根柱子按各自的 [index*step, index*step + BarGrowItem] 时间窗切成局部进度再套减速曲线。
    // 读取放在 Canvas 的 draw lambda 里，逐帧只重绘不重组。
    val growth = remember { Animatable(if (motion) 0f else 1f) }
    // 图表点选（#81）：点中一根柱子后其余淡化到 0.3，再点一次或点空白取消。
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
    Canvas(
        modifier.pointerInput(numbers.size, dimension) {
            detectTapGestures { down ->
                val gapPx = 5.dp.toPx()
                val countSafe = numbers.size.coerceAtLeast(1)
                val barWidth = ((size.width - gapPx * (countSafe - 1)) / countSafe).coerceAtLeast(1f)
                if (down.x < 0f || down.x > size.width || down.y < 0f || down.y > size.height) {
                    selectedBar = null
                } else {
                    val idx = (down.x / (barWidth + gapPx)).toInt()
                    if (idx !in numbers.indices || down.x > idx * (barWidth + gapPx) + barWidth) {
                        selectedBar = null
                    } else {
                        selectedBar = if (selectedBar == idx) null else idx
                    }
                }
            }
        }
    ) {
        val gap = 5.dp.toPx()
        val width = ((size.width - gap * (numbers.size - 1).coerceAtLeast(0)) /
            numbers.size.coerceAtLeast(1)).coerceAtLeast(1f)
        val elapsedMs = growth.value * totalMs
        numbers.forEachIndexed { index, value ->
            val fullHeight = (abs(value) / max * size.height).toFloat().coerceAtLeast(2f)
            val height = if (value <= 0.0) {
                // 0 组的柱子保持 2px 保底小条，不参与生长。
                2f
            } else {
                val local = ((elapsedMs - index * stepMs) / Motion.BarGrowItem).coerceIn(0f, 1f)
                (fullHeight * Motion.decelerate(local)).coerceAtLeast(2f)
            }
            drawRoundRect(
                color.copy(alpha = .78f * (barAlphas.getOrNull(index)?.value ?: 1f)),
                Offset(index * (width + gap), size.height - height),
                Size(width, height),
                CornerRadius(4f, 4f)
            )
        }
    }
}
