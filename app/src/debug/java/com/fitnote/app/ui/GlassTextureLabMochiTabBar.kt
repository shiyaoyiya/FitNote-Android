package com.fitnote.app.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.fitGlassEdgeHighlight
import com.fitnote.app.ui.components.rememberFitHaptics
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 玻璃质感调试页专用：用 FitNote 自己的 kyant backdrop 引擎 + 统一边框（fitGlassEdgeHighlight）
 * 手写复刻 mochi-compose 的玻璃底栏 MochiGlassTabBar（不调用真实 MochiTabBar 组件）。
 *
 * 复刻要点（数值来自本地 mochi 源码 GlassTabBarMetrics / GlassTabCells / MochiGlassTabBar / TabBarState）：
 * - 尺寸：高 64dp、四周内缩 4dp，选中药丸高 56dp = 每格整宽；图标 26dp 盒（24dp 实心图标）+ 2dp 间距 + 10sp 半粗标签；
 * - 玻璃：vibrancy + blur 8dp + lens(24dp, 24dp) + 高光/内阴影/柔和投影 + 白 34%（深色 #26262A 56%）染色；
 *   最外层再叠统一边框：深色贴边内收高光（上下最亮、向左右渐隐），浅色同款高光 + 左右外侧柔影；
 * - 选中块：浅色黑 10% / 深色黑 30%，选中图标与文字换主题主色，且主色被选中块轮廓裁住（药丸滑过去时一半主色一半正文色）；
 * - 药丸动效：位置弹簧 0.40s / 0.85（带一点过冲），由瞬时移速驱动的果冻拉伸 0.60s / 0.21（横向拉长、纵向压扁，上下限 ±20%）；
 * - 按住：选中药丸横纵各外扩 13dp（探出底栏）、整条底栏放大 1.0355、被手指带着阻尼平移（最大 5dp）并横向拉长；
 *   药丸渐隐成透明玻璃泡（lens 10dp / 14dp 带色散 + 高光 + 外阴影 + 8dp 内阴影），里面的图标放大 1.22 倍；
 * - 按住滑选：吸附按下格 → 4dp 拖动阈值 → 16dp 接手续追手指，首尾用 tanh 橡皮筋（最大 0.22 格），滑过换格震动；
 * - 松手：药丸沿同一根弹簧滑回最近项并带刻度震动；未拖动点击直接切项。
 * - 所有动画时钟统一除以 [GlassDialogDebugMotion.timeScale]，受调试页「慢放倍率」控制（0.25× 更慢）。
 */
private val LabBarHeight = 64.dp
private val LabBarInset = 4.dp
private val LabIndicatorHeight = 56.dp
private val LabLensGrow = 13.dp
private val LabDragSlop = 4.dp
private val LabDragHandoffSpan = 16.dp
private const val LabBarPressScale = 0.0355f
private val LabBarMaxDragShift = 5.dp
private val LabBarDragSpan = 140.dp
private const val LabBarDragStretchX = 0.0000206f
private const val LabBarDragStretchY = 0.0000404f
private const val LabLensStretchX = 0.128f
private const val LabLensStretchY = 0.194f
private const val LabMaxLensStretchDeform = 0.20f
private const val LabStretchDamping = 0.21f
private const val LabMaxEdgeOverdrag = 0.22f
private const val LabEdgeOverdragSlope = 1.8f
private const val LabIconPressScale = 0.22f

private fun labBarLensStretchScaleX(u: Float): Float =
    1f + (LabLensStretchX * u).coerceIn(-LabMaxLensStretchDeform, LabMaxLensStretchDeform)

private fun labBarLensStretchScaleY(u: Float): Float =
    1f - (LabLensStretchY * u).coerceIn(-LabMaxLensStretchDeform, LabMaxLensStretchDeform)

private fun labBarDampEdgeIndex(index: Float, last: Float): Float {
    val upper = last.coerceAtLeast(0f)
    return when {
        index < 0f -> tanh(index * LabEdgeOverdragSlope) * LabMaxEdgeOverdrag
        index > upper -> upper + tanh((index - upper) * LabEdgeOverdragSlope) * LabMaxEdgeOverdrag
        else -> index
    }
}

/**
 * 药丸 / 底栏 / 按压泡的弹簧状态，移植自 mochi GlassTabState：
 * 单槽帧驱动二阶弹簧解析积分（不是每帧重启 Animatable），连续更新目标、保留瞬时速度。
 */
@Stable
private class LabMochiBarState(private val scope: CoroutineScope, initial: Float) {
    private var posTarget = initial
    private var posVel = 0f
    private var posResp = PositionResponse
    private var posDamp = PositionDamping

    private var pressTarget = 0f
    private var pressVel = 0f
    private var pressResp = PressInResponse
    private var pressDamp = PressInDamping

    private var growTarget = 0f
    private var growVel = 0f
    private var growResp = GrowInResponse
    private var growDamp = GrowInDamping

    private var barTarget = 0f
    private var barVel = 0f
    private var barResp = BarInResponse
    private var barDamp = BarInDamping

    private var panTarget = 0f
    private var panVel = 0f
    private var panResp = PanInResponse
    private var panDamp = PanInDamping

    private var stretchVel = 0f
    private var motionJob: Job? = null
    private val stepOut = FloatArray(2)

    var last = 0f
    var unitDp = 1f
    var held by mutableStateOf(false)
        private set

    var stretch by mutableFloatStateOf(0f)
        private set
    var value by mutableFloatStateOf(initial)
        private set
    var target by mutableFloatStateOf(initial)
        private set
    var pressProgress by mutableFloatStateOf(0f)
        private set
    var growProgress by mutableFloatStateOf(0f)
        private set
    var barProgress by mutableFloatStateOf(0f)
        private set
    var panValue by mutableFloatStateOf(0f)
        private set

    fun press(index: Float, x: Float) {
        held = true
        val damped = labBarDampEdgeIndex(index, last)
        target = damped
        posTarget = damped
        pressTarget = 1f
        pressResp = PressInResponse
        pressDamp = PressInDamping
        growTarget = 1f
        growResp = GrowInResponse
        growDamp = GrowInDamping
        barTarget = 1f
        barResp = BarInResponse
        barDamp = BarInDamping
        panTarget = 0f
        panResp = PanInResponse
        panDamp = PanInDamping
        posResp = PositionResponse
        posDamp = PositionDamping
        ensureMotionLoop()
    }

    fun drag(index: Float, dx: Float, x: Float) {
        val damped = labBarDampEdgeIndex(index, last)
        target = damped
        posTarget = damped
        posResp = FollowResponse
        posDamp = FollowDamping
        panTarget = dx
        panResp = PanInResponse
        panDamp = PanInDamping
        ensureMotionLoop()
    }

    fun release(index: Float) {
        held = false
        val maxIndex = last.roundToInt().coerceAtLeast(0)
        val settled = index.roundToInt().coerceIn(0, maxIndex).toFloat()
        target = settled
        posTarget = settled
        pressTarget = 0f
        pressResp = PressOutResponse
        pressDamp = PressOutDamping
        growTarget = 0f
        growResp = PressOutResponse
        growDamp = PressOutDamping
        barTarget = 0f
        barResp = BarOutResponse
        barDamp = BarOutDamping
        panTarget = 0f
        panResp = BarOutResponse
        panDamp = BarOutDamping
        posResp = PositionResponse
        posDamp = PositionDamping
        ensureMotionLoop()
    }

    fun slideTo(index: Float) {
        val clamped = index.coerceIn(0f, last.coerceAtLeast(0f))
        target = clamped
        posTarget = clamped
        posResp = PositionResponse
        posDamp = PositionDamping
        ensureMotionLoop()
    }

    private fun ensureMotionLoop() {
        if (motionJob?.isActive == true) return
        var launched: Job? = null
        launched = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                var prevNanos = withFrameNanos { it }
                var idleHoldFrames = 0
                while (true) {
                    val now = withFrameNanos { it }
                    val rawDt = ((now - prevNanos) / 1e9f).coerceIn(1e-4f, 0.05f)
                    prevNanos = now
                    // timeScale 是「时长倍率」：1f 正常、4f = 0.25× 速度；慢放时每帧推进的物理时间要除以它。
                    val dt = rawDt / GlassDialogDebugMotion.timeScale.coerceAtLeast(0.01f)
                    if (stepFrame(dt)) {
                        idleHoldFrames = 0
                    } else if (!held || ++idleHoldFrames >= 6) {
                        break
                    }
                }
            } finally {
                if (motionJob === launched) motionJob = null
            }
        }
        if (launched.isActive) motionJob = launched
    }

    private fun stepFrame(dt: Float): Boolean {
        val prevPos = value
        var active = false
        if (stepSpring(value, posVel, posTarget, posResp, posDamp, dt, 0.0005f, stepOut)) active = true
        if (value != stepOut[0]) value = stepOut[0]
        posVel = stepOut[1]
        if (stepSpring(pressProgress, pressVel, pressTarget, pressResp, pressDamp, dt, 0.0005f, stepOut)) active = true
        if (pressProgress != stepOut[0]) pressProgress = stepOut[0]
        pressVel = stepOut[1]
        if (stepSpring(growProgress, growVel, growTarget, growResp, growDamp, dt, 0.0005f, stepOut)) active = true
        if (growProgress != stepOut[0]) growProgress = stepOut[0]
        growVel = stepOut[1]
        if (stepSpring(barProgress, barVel, barTarget, barResp, barDamp, dt, 0.0005f, stepOut)) active = true
        if (barProgress != stepOut[0]) barProgress = stepOut[0]
        barVel = stepOut[1]
        if (stepSpring(panValue, panVel, panTarget, panResp, panDamp, dt, 0.05f, stepOut)) active = true
        if (panValue != stepOut[0]) panValue = stepOut[0]
        panVel = stepOut[1]
        val speed = abs(value - prevPos) * unitDp / dt / 1000f
        val stretchResp = if (!held && speed < 0.02f) StretchSettleResponse else StretchResponse
        val stretchDamp = if (!held && speed < 0.02f) StretchSettleDamping else LabStretchDamping
        if (stepSpring(stretch, stretchVel, speed, stretchResp, stretchDamp, dt, 0.0001f, stepOut) || speed > 1e-3f) {
            active = true
        }
        if (stretch != stepOut[0]) stretch = stepOut[0]
        stretchVel = stepOut[1]
        return active
    }

    private companion object {
        const val PositionResponse = 0.40f
        const val PositionDamping = 0.85f
        const val FollowResponse = 0.10f
        const val FollowDamping = 0.86f
        const val PressInResponse = 0.20f
        const val PressInDamping = 0.88f
        const val PressOutResponse = 0.26f
        const val PressOutDamping = 0.92f
        const val GrowInResponse = 0.26f
        const val GrowInDamping = 0.74f
        const val BarInResponse = 0.30f
        const val BarInDamping = 0.64f
        const val BarOutResponse = 0.44f
        const val BarOutDamping = 0.63f
        const val PanInResponse = 0.18f
        const val PanInDamping = 0.86f
        const val StretchResponse = 0.60f
        const val StretchSettleResponse = 0.24f
        const val StretchSettleDamping = 0.85f
    }
}

/** 二阶谐振子闭合解析步进（质量 1），返回是否仍在运动，收敛时精确吸附到 target。 */
private fun stepSpring(
    current: Float,
    velocity: Float,
    target: Float,
    response: Float,
    dampingRatio: Float,
    dt: Float,
    threshold: Float,
    out: FloatArray
): Boolean {
    val x0 = current - target
    if (x0 == 0f && velocity == 0f) {
        out[0] = target
        out[1] = 0f
        return false
    }
    val omega = 2f * PI.toFloat() / response
    val nextX: Float
    val nextV: Float
    if (dampingRatio < 0.9999f) {
        val zeta = dampingRatio.coerceAtLeast(0f)
        val omegaD = omega * sqrt(1f - zeta * zeta)
        val b = (velocity + zeta * omega * x0) / omegaD
        val env = exp(-zeta * omega * dt)
        val angle = omegaD * dt
        val c = cos(angle)
        val s = sin(angle)
        nextX = target + env * (x0 * c + b * s)
        nextV = env * ((b * omegaD - zeta * omega * x0) * c - (x0 * omegaD + zeta * omega * b) * s)
    } else {
        val b = velocity + omega * x0
        val env = exp(-omega * dt)
        val term = x0 + b * dt
        nextX = target + env * term
        nextV = env * (b - omega * term)
    }
    if (abs(nextX - target) <= threshold && abs(nextV) <= threshold * omega) {
        out[0] = target
        out[1] = 0f
        return false
    }
    out[0] = nextX
    out[1] = nextV
    return true
}

@Composable
fun LabOwnMochiTabBar(
    backdrop: Backdrop,
    tabs: List<LiquidTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val n = tabs.size
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val accent = colors.primary
    val contentColor = colors.onSurface
    // mochi 玻璃栏自适应配方：选中块始终是半透明黑（浅色 10%，深色 30%），玻璃越暗越深一点
    val indicatorColor = if (dark) Color.Black.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.10f)
    val haptics = rememberFitHaptics()
    val scope = rememberCoroutineScope()
    val currentSelected by rememberUpdatedState(selectedIndex)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val state = remember(scope) { LabMochiBarState(scope, selectedIndex.toFloat()) }
    state.last = (n - 1).toFloat()
    val density = LocalDensity.current
    val capsuleShape = remember { Capsule() }
    val tabsBackdrop = rememberLayerBackdrop()
    val lensBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val insetPx = with(density) { LabBarInset.toPx() }
    val growPx = with(density) { LabLensGrow.toPx() }
    val indicatorHpx = with(density) { LabIndicatorHeight.toPx() }

    LaunchedEffect(selectedIndex, n, tabs) {
        state.last = (n - 1).toFloat()
        if (!state.held && state.target != selectedIndex.toFloat()) {
            state.slideTo(selectedIndex.toFloat())
        }
    }

    fun barScaleX(): Float = 1f + LabBarPressScale * state.barProgress +
        LabBarDragStretchX * abs(state.panValue) / density.density

    fun barScaleY(): Float = 1f + LabBarPressScale * state.barProgress -
        LabBarDragStretchY * abs(state.panValue) / density.density

    fun barShift(): Float =
        if (state.panValue == 0f) 0f
        else tanh(state.panValue / with(density) { LabBarDragSpan.toPx() }) * with(density) { LabBarMaxDragShift.toPx() }

    fun selectedness(i: Int): Float = (1f - abs(state.value.coerceIn(0f, (n - 1).toFloat()) - i)).coerceIn(0f, 1f)

    // 把各项按 cellLeft（4dp 内缩 + 等宽格）排好的图标 / 标签；tint 统一给色
    @Composable
    fun BarCells(tint: Color, withPressScale: Boolean, modifier: Modifier = Modifier) {
        Row(
            modifier
                .fillMaxSize()
                .padding(horizontal = LabBarInset),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                LabMochiCell(
                    tab = tab,
                    tint = tint,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (withPressScale) {
                                Modifier.graphicsLayer {
                                    val s = 1f + LabIconPressScale * state.pressProgress.coerceAtLeast(0f) * selectedness(index)
                                    scaleX = s
                                    scaleY = s
                                }
                            } else Modifier
                        )
                )
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(LabBarHeight)
            // 整条底栏（玻璃 + 图标 + 药丸）一起按压放大、被拖动手指带着阻尼平移并略微拉伸
            .graphicsLayer {
                translationX = barShift()
                scaleX = barScaleX()
                scaleY = barScaleY()
                transformOrigin = TransformOrigin.Center
            }
            .pointerInput(n, tabs) {
                fun tabPx(): Float = ((size.width.toFloat() - insetPx * 2f).coerceAtLeast(1f)) / n
                fun indexAt(x: Float): Float = (x - insetPx) / tabPx() - 0.5f
                val slop = LabDragSlop.toPx()
                val handoff = LabDragHandoffSpan.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val initial = indexAt(down.position.x).roundToInt().coerceIn(0, n - 1)
                    state.press(initial.toFloat(), down.position.x)
                    var dragging = false
                    var dragged = false
                    val downX = down.position.x
                    var lastX = downX
                    var curIdx = initial.toFloat()
                    var tick = initial
                    var released = false
                    try {
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                released = true
                                ch.consume()
                                break
                            }
                            val x = ch.position.x
                            if (!dragging) {
                                val dx = x - downX
                                if (abs(dx) > slop) {
                                    dragging = true
                                    dragged = true
                                    lastX = downX + if (dx >= 0f) slop else -slop
                                }
                            }
                            if (dragging) {
                                val stepPx = abs(x - lastX)
                                if (stepPx > 0f) {
                                    val rawPrev = indexAt(lastX)
                                    val rawCur = indexAt(x)
                                    lastX = x
                                    val oldGap = curIdx - rawPrev
                                    curIdx = if (abs(oldGap) <= 1e-4f) {
                                        rawCur
                                    } else {
                                        val deltaRaw = rawCur - rawPrev
                                        if (oldGap * deltaRaw > 0f) {
                                            val candidate = curIdx + deltaRaw * 0.25f
                                            if ((candidate - rawCur) * oldGap <= 0f) rawCur else candidate
                                        } else {
                                            val catchup = (stepPx / handoff.coerceAtLeast(1f)) * 0.6f
                                            val newGap = if (oldGap > 0f) {
                                                (oldGap - catchup).coerceAtLeast(0f)
                                            } else {
                                                (oldGap + catchup).coerceAtMost(0f)
                                            }
                                            rawCur + newGap
                                        }
                                    }
                                    val rawDx = x - downX
                                    val effDx = when {
                                        rawDx > slop -> rawDx - slop
                                        rawDx < -slop -> rawDx + slop
                                        else -> 0f
                                    }
                                    state.drag(curIdx, effDx, x)
                                    val t = state.target.roundToInt().coerceIn(0, n - 1)
                                    if (t != tick) {
                                        tick = t
                                        haptics.tick()
                                    }
                                }
                            }
                            ch.consume()
                        }
                    } finally {
                        val target = if (released) state.target.roundToInt().coerceIn(0, n - 1) else currentSelected
                        state.release(target.toFloat())
                        if (released && target != currentSelected) {
                            if (!dragged) haptics.tick()
                            currentOnSelect(target)
                        }
                    }
                }
            }
    ) {
        // 1) 底栏玻璃胶囊：kyant 真实采样背景（vibrancy + blur + 边缘折射）+ 统一边框
        Box(
            Modifier
                .matchParentSize()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsuleShape },
                    effects = {
                        vibrancy()
                        blur(8.dp.toPx())
                        lens(
                            refractionHeight = 24.dp.toPx(),
                            refractionAmount = 24.dp.toPx(),
                            depthEffect = true
                        )
                    },
                    highlight = { Highlight.Default.copy(alpha = if (dark) 0.45f else 1f) },
                    shadow = {
                        Shadow(
                            radius = 22.dp,
                            offset = DpOffset(0.dp, 8.dp),
                            color = Color.Black.copy(alpha = if (dark) 0.45f else 0.16f)
                        )
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) 0.08f else 0.50f)
                        )
                    },
                    onDrawSurface = {
                        if (dark) {
                            drawRect(Color(0xFF26262A).copy(alpha = 0.56f))
                        } else {
                            drawRect(Color.White.copy(alpha = 0.34f))
                        }
                    }
                )
                // 统一边框：上下高光、向左右渐隐；浅色再加一条只贴左右弧面的外侧柔影
                .then(
                    Modifier.fitGlassEdgeHighlight(
                        shape = capsuleShape,
                        alpha = 0.30f,
                        light = !dark,
                        lightShadowAlpha = if (dark) 0f else 0.14f
                    )
                )
        )

        // 2) 玻璃泡采样源：一份隐藏的主色图标层，录进 tabsBackdrop，按下时药丸玻璃泡折射它（mochi 同款做法）
        BarCells(
            tint = accent,
            withPressScale = true,
            modifier = Modifier
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(tabsBackdrop)
        )

        // 3) 正文色图标层（底）
        BarCells(tint = contentColor, withPressScale = true)

        // 4) 主色图标层（上）：被选中块（含按压外扩与拉伸）的胶囊轮廓裁住，药丸滑过去时图标颜色一半主色一半正文色
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = (1f - state.pressProgress).coerceIn(0f, 1f) }
                .drawWithContent {
                    val w = size.width
                    val h = size.height
                    val tab = ((w - insetPx * 2f).coerceAtLeast(1f)) / n
                    val pos = state.value
                    val grow = state.growProgress.coerceAtLeast(0f)
                    val sx = labBarLensStretchScaleX(state.stretch)
                    val sy = labBarLensStretchScaleY(state.stretch)
                    val pw = (tab + growPx * 2f * grow) * sx
                    val ph = (indicatorHpx + growPx * 2f * grow) * sy
                    val cx = insetPx + (pos + 0.5f) * tab
                    val rr = minOf(pw, ph) / 2f
                    val clip = Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                Rect(cx - pw / 2f, h / 2f - ph / 2f, cx + pw / 2f, h / 2f + ph / 2f),
                                CornerRadius(rr, rr)
                            )
                        )
                    }
                    clipPath(clip) { this@drawWithContent.drawContent() }
                }
        ) {
            BarCells(tint = accent, withPressScale = true)
        }

        // 5) 选中药丸 / 按压玻璃泡
        Box(
            Modifier
                .layout { measurable, constraints ->
                    val w = constraints.maxWidth.toFloat()
                    val tab = ((w - insetPx * 2f).coerceAtLeast(1f)) / n
                    val grow = state.growProgress.coerceAtLeast(0f)
                    val pw = (tab + growPx * 2f * grow).roundToInt().coerceAtLeast(1)
                    val ph = (indicatorHpx + growPx * 2f * grow).roundToInt().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(pw, ph))
                    val cx = insetPx + (state.value + 0.5f) * tab
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.place(
                            (cx - pw / 2f).roundToInt(),
                            ((constraints.maxHeight - ph) / 2f).roundToInt()
                        )
                    }
                }
                .graphicsLayer {
                    scaleX = labBarLensStretchScaleX(state.stretch)
                    scaleY = labBarLensStretchScaleY(state.stretch)
                    transformOrigin = TransformOrigin.Center
                }
        ) {
            val lensActive = state.held || state.pressProgress > 0.001f || state.growProgress > 0.001f
            if (lensActive) {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBackdrop(
                            backdrop = lensBackdrop,
                            shape = { capsuleShape },
                            effects = {
                                val p = state.pressProgress.coerceIn(0f, 1f)
                                if (p > 0.002f) {
                                    vibrancy()
                                    lens(
                                        refractionHeight = 10.dp.toPx() * p,
                                        refractionAmount = 14.dp.toPx() * p,
                                        chromaticAberration = true
                                    )
                                }
                            },
                            highlight = {
                                val p = state.pressProgress.coerceIn(0f, 1f)
                                if (p > 0.002f) Highlight.Default.copy(alpha = p) else null
                            },
                            shadow = {
                                val p = state.pressProgress.coerceIn(0f, 1f)
                                if (p > 0.002f) Shadow(alpha = p) else null
                            },
                            innerShadow = {
                                val p = state.pressProgress.coerceIn(0f, 1f)
                                if (p > 0.002f) InnerShadow(radius = 8.dp * p, alpha = p) else null
                            },
                            onDrawSurface = {
                                val p = state.pressProgress.coerceIn(0f, 1f)
                                if (p < 0.999f) drawRect(indicatorColor, alpha = 1f - p)
                                if (p > 0.001f) drawRect(Color.Black.copy(alpha = 0.03f * p))
                            }
                        )
                )
            } else {
                Box(
                    Modifier
                        .matchParentSize()
                        .drawBehind {
                            drawRoundRect(
                                color = indicatorColor,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            )
                        }
                )
            }
        }
    }
}

@Composable
private fun LabMochiCell(
    tab: LiquidTab,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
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
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
