package com.fitnote.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 顶部标签栏（#65）：纯文字 + 约 3dp 圆头下划线，不再包玻璃胶囊、不折射、不占玻璃图层。
 * 下划线动效对齐 mochi MochiTabRow：每个标签各自一条居中下划线，选中时用同一根弹簧从中心向两侧长出，
 * 取消选中时缩回中心（不再整条横移）；文字颜色随选中进度在主色与灰色之间连续过渡。
 */
@Composable
fun UnderlineTextTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "template-tab",
    barHeight: Dp = 44.dp,
    tabTestTags: List<String>? = null
) {
    val colors = MaterialTheme.colorScheme
    val latestOnSelect by rememberUpdatedState(onSelect)
    val fitHaptics = rememberFitHaptics()
    val motionEnabled = LocalMotionEnabled.current
    BoxWithConstraints(
        modifier.fillMaxWidth().height(barHeight),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val count = options.size.coerceAtLeast(1)
        val tabWidthPx = constraints.maxWidth.toFloat() / count
        // 与 mochi MochiTabRow 一致：每侧最多占标签宽度的 32%（整条约 64% 标签宽），
        // 选中时从中心向两侧长出，肉眼能明确看出是「长出来」而不是一条从别处滑过去的短线。
        val indicatorHalf = with(density) { tabWidthPx * 0.32f }
        val indicatorHeight = with(density) { 3.dp.toPx() }
        val verticalPad = with(density) { 6.dp.toPx() }
        Row(Modifier.fillMaxHeight().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val progress by animateFloatAsState(
                    targetValue = if (selected) 1f else 0f,
                    animationSpec = if (motionEnabled) Motion.spec(Motion.Settle, 0.001f) else snap(),
                    label = "underlineTab-$index"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RectangleShape)
                        .drawBehind {
                            if (progress > 0.001f) {
                                val y = size.height - verticalPad - indicatorHeight / 2f
                                val half = indicatorHalf * progress
                                drawLine(
                                    color = colors.primary,
                                    start = Offset(center.x - half, y),
                                    end = Offset(center.x + half, y),
                                    strokeWidth = indicatorHeight,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (index != selectedIndex) {
                                fitHaptics.tick()
                                latestOnSelect(index)
                            }
                        }
                        .semantics { this.selected = selected }
                        .testTag(tabTestTags?.getOrNull(index) ?: "$testTagPrefix-$index"),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(
                            color = lerp(colors.onSurfaceVariant, colors.primary, progress),
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}