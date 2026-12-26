package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.shapes.Capsule
import kotlin.math.roundToInt

/**
 * 顶部标签栏（#65）：纯文字 + 约 3dp 圆头下划线滑块，不再包玻璃胶囊、不折射、不占玻璃图层。
 * 选中项主色加粗、未选灰色；下划线用横向弹簧平滑滑到新位置。保留 [GlassSegmentedTabs] 给筛选等场景。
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
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val latestOnSelect by rememberUpdatedState(onSelect)
    val fitHaptics = rememberFitHaptics()
    val motionEnabled = LocalMotionEnabled.current
    val indicatorPos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex, motionEnabled) {
        if (motionEnabled) {
            indicatorPos.animateTo(selectedIndex.toFloat(), Motion.spec(Motion.Settle, 0.001f))
        } else {
            indicatorPos.snapTo(selectedIndex.toFloat())
        }
    }
    BoxWithConstraints(
        modifier.fillMaxWidth().height(barHeight),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val count = options.size.coerceAtLeast(1)
        val tabWidthPx = constraints.maxWidth.toFloat() / count
        val indicatorWidth = with(density) { 24.dp.toPx() }
        val indicatorHeight = with(density) { 3.dp.toPx() }
        val verticalPad = with(density) { 6.dp.toPx() }
        Row(Modifier.fillMaxHeight().fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RectangleShape)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                        ) {
                            if (index != selectedIndex) {
                                fitHaptics.selection()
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
                            color = if (selected) colors.primary else colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        val x = indicatorPos.value * tabWidthPx + (tabWidthPx - indicatorWidth) / 2f
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset { IntOffset((if (isLtr) x else constraints.maxWidth - x - indicatorWidth).roundToInt(), -(verticalPad).roundToInt()) }
                .width(24.dp)
                .height(3.dp)
                .background(colors.primary, Capsule())
        )
    }
}