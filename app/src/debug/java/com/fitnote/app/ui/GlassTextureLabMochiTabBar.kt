package com.fitnote.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.rememberFitHaptics
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * 玻璃质感调试页专用：按本地 mochi-compose 的 MochiGlassTabBar 源码复刻的底栏（不引入 mochi 依赖）。
 *
 * 对照要点（原版数值来自 GlassTabBarMetrics / MochiGlassTabBar / GlassTabCells）：
 * - 高度 64dp（FitNote 现版 LiquidBottomBar 为 72dp），四周内缩 4dp → 选中药丸高 56dp；
 * - 选中块是黑 10%（浅色）/ 白 16%（深色）的半透明胶囊，选中图标与文字换成主题主色；
 * - 按住时选中药丸横纵各外扩 13dp（LensGrowX/Y）探出底栏、整条放大到 1.0355；
 * - 拖动切 tab 时药丸跟手滑动并随速度横向拉伸，跨项与松手带刻度/确认震动；
 * - 图标 26dp、下方 10sp 标签；玻璃：vibrancy + blur 8dp + lens(24dp, 24dp) + 高光/内阴影/柔和投影。
 */
@Composable
fun LabMochiTabBar(
    backdrop: Backdrop,
    tabs: List<LiquidTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val haptics = rememberFitHaptics()
    val scope = rememberCoroutineScope()
    val n = tabs.size
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)

    var pressed by remember { mutableStateOf(false) }
    val press by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 584f),
        label = "labMochiTabPress"
    )
    val barPress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 438f),
        label = "labMochiBarPress"
    )
    val pos = remember { Animatable(selectedIndex.toFloat()) }
    // 拖动期间的手指位置（不在 awaitEachGesture 受限协程里直接 suspend 写 Animatable）。NaN = 未拖动。
    var dragPos by remember { mutableFloatStateOf(Float.NaN) }
    // 外部切换（如页面其它按钮改了选中项）时同步药丸。
    LaunchedEffect(selectedIndex) {
        if (!pressed && pos.targetValue != selectedIndex.toFloat()) {
            pos.animateTo(selectedIndex.toFloat(), spring(dampingRatio = 0.85f, stiffness = 246.7f))
        }
    }
    // 药丸瞬时移速驱动的横向拉伸（Mochi Stretch 弹簧的轻量近似）。
    var stretch by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var lastPos = if (dragPos.isNaN()) pos.value else dragPos
        var lastT = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                val dt = ((now - lastT) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                val cur = if (dragPos.isNaN()) pos.value else dragPos
                val v = abs(cur - lastPos) / dt
                val target = (v * 0.035f).coerceIn(0f, 0.16f)
                stretch += (target - stretch) * 0.35f
                if (stretch < 0.0005f) stretch = 0f
                lastPos = cur
                lastT = now
            }
        }
    }

    val indicatorColor = if (dark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)
    val selectedColor = colors.primary
    val unselectedColor = colors.onSurface
    val glassTint = if (dark) Color(0xFF1C1C1E).copy(alpha = 0.52f) else Color.White.copy(alpha = 0.38f)

    Box(
        modifier
            .height(64.dp)
            .graphicsLayer {
                val s = 1f + 0.0355f * barPress
                scaleX = s
                scaleY = s
            }
            .pointerInput(n) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val cellW = size.width.toFloat() / n.coerceAtLeast(1)
                    val downIdx = (down.position.x / cellW).toInt().coerceIn(0, n - 1)
                    pressed = true
                    scope.launch { pos.animateTo(downIdx.toFloat(), spring(dampingRatio = 0.85f, stiffness = 246.7f)) }
                    if (downIdx != currentSelected) {
                        currentOnSelect(downIdx)
                        haptics.tick()
                    }
                    var dragging = false
                    var lastDragP = pos.value
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            val idx = (change.position.x / cellW).toInt().coerceIn(0, n - 1)
                            if (idx != currentSelected) {
                                currentOnSelect(idx)
                                haptics.tick()
                            }
                            // 松手：先把药丸瞬移到手指最后位置再接回弹弹簧，避免跳回旧选中项。
                            val startP = if (dragging) lastDragP else pos.value
                            dragPos = Float.NaN
                            pressed = false
                            scope.launch {
                                pos.snapTo(startP)
                                pos.animateTo(idx.toFloat(), spring(dampingRatio = 0.85f, stiffness = 246.7f))
                            }
                            change.consume()
                            break
                        } else {
                            val raw = change.position.x / cellW - 0.5f
                            val last = (n - 1).toFloat()
                            val p = when {
                                raw < 0f -> tanh(raw * 1.8f) * 0.22f
                                raw > last -> last + tanh((raw - last) * 1.8f) * 0.22f
                                else -> raw
                            }
                            if (!dragging && abs(p - pos.value) > 0.15f) dragging = true
                            if (dragging) {
                                dragPos = p
                                lastDragP = p
                            }
                            val hover = p.roundToInt().coerceIn(0, n - 1)
                            if (dragging && hover != currentSelected) {
                                currentOnSelect(hover)
                                haptics.tick()
                            }
                            change.consume()
                        }
                    }
                }
            }
    ) {
        // 底栏玻璃：vibrancy + blur + lens，外加高光/内阴影/柔和投影（Mochi 玻璃 Regular 观感）。
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { RoundedCornerShape(percent = 50) },
                    effects = {
                        vibrancy()
                        blur(8.dp.toPx())
                        lens(refractionHeight = 24.dp.toPx(), refractionAmount = 24.dp.toPx(), depthEffect = true)
                    },
                    highlight = { Highlight.Default.copy(alpha = if (dark) 0.45f else 1f) },
                    shadow = {
                        Shadow(
                            radius = 20.dp,
                            offset = DpOffset(0.dp, 8.dp),
                            color = Color.Black.copy(alpha = if (dark) 0.45f else 0.16f)
                        )
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) 0.08f else 0.45f)
                        )
                    },
                    onDrawSurface = { drawRect(glassTint) }
                )
        )

        // 选中药丸（Mochi 玻璃泡）：按住时四周外扩 13dp 探出底栏。
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val density = this
                    val cellW = constraints.maxWidth.toFloat() / n.toFloat()
                    val growPx = with(density) { 13.dp.toPx() } * press
                    val baseInset = with(density) { 4.dp.toPx() }
                    val baseH = with(density) { 56.dp.toPx() }
                    val w = (cellW - baseInset * 2f + growPx * 2f).roundToInt().coerceAtLeast(1)
                    val h = (baseH + growPx * 2f).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(w, h))
                    val curPos = if (dragPos.isNaN()) pos.value else dragPos
                    val cx = (curPos + 0.5f) * cellW
                    val cy = constraints.maxHeight / 2f
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place((cx - w / 2f).roundToInt(), (cy - h / 2f).roundToInt())
                    }
                }
                .graphicsLayer {
                    scaleX = 1f + stretch
                    scaleY = 1f - stretch * 0.35f
                }
                .drawBehind {
                    val radius = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = indicatorColor, cornerRadius = radius)
                    if (press > 0.01f) {
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.16f * press),
                            cornerRadius = radius,
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
                        )
                    }
                }
        )

        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val tint = if (selected) selectedColor else unselectedColor
                val iconScale = if (selected) lerp(1f, 1.22f, press) else 1f
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    androidx.compose.foundation.layout.Spacer(Modifier.height(0.dp))
                    Box(
                        Modifier
                            .size(26.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        tab.iconRes?.let { res ->
                            Icon(
                                painter = painterResource(res),
                                contentDescription = tab.label,
                                tint = tint,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.graphicsLayer {
                            translationY = (-1).dp.toPx()
                        }
                    )
                }
            }
        }
    }
}
