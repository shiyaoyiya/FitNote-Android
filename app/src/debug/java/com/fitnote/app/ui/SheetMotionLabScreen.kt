package com.fitnote.app.ui

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.FitSegmentedControl
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 仅调试包可进的「底部抽屉实验室」。
 *
 * 这里放的是全新的一套独立实验实现，不改动业务里的 GlassSheetHost，方便先把交互调顺：
 * - 抽屉高度只有一个连续状态 heightPx（不再拆成档位 + 拖动偏移两个状态机）；
 * - 把手/标题区和内容列表共用同一套跟手拖动，全部在用户手指按住期间实时改变高度；
 * - 列表滚到边界后自然交接给抽屉：上滑先把抽屉拉高，到顶再滚列表；下滑先滚列表，到顶再收抽屉；
 * - 松手后才决定落位（吸附档位 / 自由停靠 / 关闭）；
 * - 背景页缩放与黑色底完全由 heightPx 实时推导，拖动全程联动。
 */
@Composable
fun SheetMotionLabScreen(dark: Boolean, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val deviceCornerDp = rememberDeviceCornerRadiusDp()
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val scope = rememberCoroutineScope()
    val state = remember { LabSheetState() }
    val mochi = remember { MochiCompareState() }
    var freeStop by rememberSaveable { mutableStateOf(false) }
    state.freeStop = freeStop

    BackHandler(enabled = state.visible || mochi.visible) {
        if (mochi.visible) mochi.animateToDismiss(scope) else state.animateToDismiss(scope)
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag("sheet-motion-lab")
    ) {
        val heightPx = constraints.maxHeight.toFloat()
        state.screenHeightPx = heightPx
        mochi.screenHeightPx = heightPx
        val statusTopPx = with(density) {
            val inset = WindowInsets.statusBars.getTop(this)
            (if (inset > 0) inset else 24.dp.roundToPx()).toFloat()
        }
        mochi.largeTopPx = statusTopPx + with(density) { 12.dp.toPx() }
        mochi.rubberBandPx = with(density) { 48.dp.toPx() }
        mochi.minPullPx = with(density) { 24.dp.toPx() }
        mochi.cancelUpPx = with(density) { 120.dp.toPx() }
        mochi.downFlingPx = with(density) { 280.dp.toPx() }

        // 黑色底：只画在缩放后的底页外围，和 FitNoteRoot 的业务表现保持一致。
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val shrink = if (mochi.visible) mochi.pageShrink else state.pageShrink
                    if (shrink > 0.001f) drawRect(Color.Black)
                }
        )

        // 背景页面：完全模拟业务里的底页缩放（0.93 倍、下沉 22dp、顶部 32dp 圆角）。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val shrink = if (mochi.visible) mochi.pageShrink else state.pageShrink
                    val shrinkClamped = shrink.coerceIn(0f, 1f)
                    if (shrinkClamped > 0.001f) {
                        val s = 1f - 0.07f * shrinkClamped
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        translationY = shrinkClamped * 22.dp.toPx()
                        val corner = 32.dp * shrinkClamped
                        shape = RoundedCornerShape(
                            topStart = corner, topEnd = corner, bottomStart = 0.dp, bottomEnd = 0.dp
                        )
                        clip = true
                    }
                }
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassBackButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("sheet-motion-lab-back")
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "底部抽屉实验室",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "连续拖动 · 背景联动 · 屏幕 R 角 ${deviceCornerDp.value.roundToInt()}dp 自适应",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("松手后", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        FitSegmentedControl(
                            selectedIndex = if (freeStop) 1 else 0,
                            onSelect = { freeStop = it == 1 },
                            items = listOf("吸附档位", "自由停靠"),
                            modifier = Modifier.fillMaxWidth().testTag("sheet-lab-snap-mode")
                        )
                        Text(
                            if (freeStop) {
                                "松手停在手指放开的高度；低于最低高度会自动回弹，继续下滑超过阈值则关闭。"
                            } else {
                                "拖动全程连续跟手、不中途卡档；松手后才吸附到半屏或最高档，半屏继续下滑可关闭。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                LabScenario.entries.forEach { scenario ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                mochi.cancelImmediate()
                                state.open(scenario, scope)
                            }
                            .testTag("sheet-lab-open-${scenario.tag}")
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    scenario.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    scenario.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_chevron_right),
                                contentDescription = "打开",
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                Text(
                    "Mochi 底部面板（对照）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Text(
                    "按本地 mochi-compose 的 MochiSheet 源码复刻：两档停靠（半屏 / 全屏）、半屏是悬浮 8dp 圆角卡片、全屏段背景才缩到 0.93 倍并露黑底；整面可拖，列表滚到边界交给抽屉，松手按速度投影吸附或关闭。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                MochiCompareScenario.entries.forEach { scenario ->
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                state.cancelImmediate()
                                mochi.open(scenario, scope)
                            }
                            .testTag("sheet-lab-open-${scenario.tag}")
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    scenario.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    scenario.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_chevron_right),
                                contentDescription = "打开",
                                tint = colors.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // 背景预览：缩放时能明显看到这些色块跟着底页一起缩、一起下沉。
                Text(
                    "背景联动预览",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(
                        "训练" to colors.primary,
                        "模板" to colors.tertiary,
                        "统计" to colors.secondary
                    ).forEach { (label, color) ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = color.copy(alpha = 0.16f),
                            modifier = Modifier.weight(1f).height(92.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(label, fontWeight = FontWeight.Bold, color = color)
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth().height(140.dp)
                ) {
                    Box(Modifier.padding(18.dp), contentAlignment = Alignment.CenterStart) {
                        Text(
                            "这块背景会随抽屉高度实时缩放：\n从半屏往上拖 → 背景逐渐缩小、下沉；\n往下拖回半屏 → 背景逐渐恢复。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }

        // 顶部背景联动进度条（读的是绘制状态，不触发整页重组，方便观察跟手连续性）。
        if (state.visible || mochi.visible) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .drawBehind {
                        drawRect(color = colors.primary.copy(alpha = 0.16f))
                        val p = (if (mochi.visible) mochi.pageShrink else state.pageShrink).coerceIn(0f, 1f)
                        drawRect(
                            color = colors.primary,
                            size = Size(size.width * p, size.height)
                        )
                    }
            )
        }

        // 遮罩：点击关闭。
        if (state.visible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (dark) 0.45f else 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "关闭",
                        onClick = { state.animateToDismiss(scope) }
                    )
                    .testTag("sheet-lab-scrim")
            )
        }

        // 实验抽屉本体。
        LabSheet(
            scenario = state.scenario,
            state = state,
            scope = scope,
            deviceCornerDp = deviceCornerDp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Mochi 底部面板对照（按本地 mochi-compose MochiSheet 源码复刻，不引入 mochi 依赖）。
        MochiCompareSheet(
            state = mochi,
            scenario = mochi.scenario,
            dark = dark,
            scope = scope,
            deviceCornerDp = deviceCornerDp
        )
    }
}

/**
 * 读取设备物理屏幕的顶部 R 角，用于抽屉圆角自适应。
 *
 * Android 12+ 通过 rootWindowInsets.getRoundedCorner 获取；部分机型不提供或返回 0 时回退 36dp，
 * 并对读取值做 24–52dp 的安全夹取，避免系统上报异常值把抽屉圆角拉得过大或过小。
 */
@Composable
private fun rememberDeviceCornerRadiusDp(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var radiusPx by remember { mutableIntStateOf(0) }
    DisposableEffect(view) {
        fun update() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val insets = view.rootWindowInsets
                val topLeft = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val topRight = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val r = if (topLeft > 0) topLeft else topRight
                if (r != radiusPx) radiusPx = r
            }
        }
        update()
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        view.addOnLayoutChangeListener(listener)
        onDispose { view.removeOnLayoutChangeListener(listener) }
    }
    if (radiusPx <= 0) return 36.dp
    return with(density) { radiusPx.toDp() }.coerceIn(24.dp, 52.dp)
}

private enum class LabScenario(
    val tag: String,
    val title: String,
    val description: String,
    val minFraction: Float,
    val maxFraction: Float,
    val initialFraction: Float,
    val rowCount: Int,
    val form: Boolean
) {
    Half(
        tag = "half",
        title = "半屏起步 · 长列表",
        description = "初始半屏；可一路向上拖到最高档，也可松手后再拖、来回上下滑；半屏继续下滑关闭。",
        minFraction = 0.56f,
        maxFraction = 0.94f,
        initialFraction = 0.56f,
        rowCount = 28,
        form = false
    ),
    Full(
        tag = "full",
        title = "全屏起步 · 长列表",
        description = "初始最高档；按住内部内容下滑，一次手势可从全屏平滑经过半屏一直拖到关闭。",
        minFraction = 0.56f,
        maxFraction = 0.94f,
        initialFraction = 0.94f,
        rowCount = 28,
        form = false
    ),
    ShortContent(
        tag = "short",
        title = "内容高度 · 短表单",
        description = "高度贴合内容（约 44% 屏），上拖不会放大；按住表单内容下滑可直接关闭。",
        minFraction = 0.44f,
        maxFraction = 0.44f,
        initialFraction = 0.44f,
        rowCount = 0,
        form = true
    ),
    TallContent(
        tag = "tall",
        title = "内容高度 · 高于半屏",
        description = "高度贴合内容（约 76% 屏），没有档位可拉；拖动时背景随高度连续缩放恢复。",
        minFraction = 0.76f,
        maxFraction = 0.76f,
        initialFraction = 0.76f,
        rowCount = 9,
        form = false
    )
}

@Stable
private class LabSheetState {
    var visible by mutableStateOf(false)
    var scenario by mutableStateOf<LabScenario?>(null)
    var freeStop: Boolean = false
    var screenHeightPx: Float = 0f
    var minHeightPx: Float = 0f
    var maxHeightPx: Float = 0f
    val heightPx = mutableFloatStateOf(0f)
    var gestureMoved: Boolean = false
    var gestureSettled: Boolean = false
    private var animJob: Job? = null

    /** 背景缩放进度：只在绘制/图层阶段读取，跟 heightPx 连续联动。 */
    val pageShrink: Float
        get() {
            if (!visible || screenHeightPx <= 0f) return 0f
            val half = screenHeightPx * 0.56f
            val max = screenHeightPx * 0.94f
            if (max <= half) return 0f
            return ((heightPx.floatValue - half) / (max - half)).coerceIn(0f, 1f)
        }

    fun open(scenario: LabScenario, scope: CoroutineScope) {
        animJob?.cancel()
        this.scenario = scenario
        visible = true
        minHeightPx = screenHeightPx * scenario.minFraction
        maxHeightPx = screenHeightPx * scenario.maxFraction
        heightPx.floatValue = 0f
        gestureMoved = false
        gestureSettled = false
        animateHeight(
            scope = scope,
            target = (screenHeightPx * scenario.initialFraction).coerceIn(minHeightPx, maxHeightPx),
            spec = Motion.spec(Motion.Present),
            hideWhenDone = false
        )
    }

    fun cancelImmediate() {
        animJob?.cancel()
        animJob = null
        visible = false
        scenario = null
        heightPx.floatValue = 0f
    }

    fun animateToDismiss(scope: CoroutineScope) {
        if (!visible) return
        animateHeight(scope, target = 0f, spec = Motion.spec(Motion.Settle, 0.001f), hideWhenDone = true)
    }

    fun markDrag() {
        if (!gestureMoved) {
            gestureMoved = true
            animJob?.cancel()
        }
    }

    fun dragBy(deltaY: Float) {
        markDrag()
        heightPx.floatValue = (heightPx.floatValue - deltaY).coerceIn(0f, maxHeightPx)
    }

    fun animateHeight(scope: CoroutineScope, target: Float, spec: androidx.compose.animation.core.AnimationSpec<Float>, hideWhenDone: Boolean) {
        animJob?.cancel()
        val start = heightPx.floatValue
        var job: Job? = null
        job = scope.launch {
            try {
                animate(start, target, animationSpec = spec) { value, _ ->
                    heightPx.floatValue = value.coerceIn(0f, maxHeightPx)
                }
            } finally {
                if (animJob === job) {
                    heightPx.floatValue = target.coerceIn(0f, maxHeightPx)
                    if (hideWhenDone && target <= 0.5f) {
                        visible = false
                        scenario = null
                    }
                }
            }
        }
        animJob = job
    }

    fun onGestureEnd(scope: CoroutineScope, velocityY: Float) {
        if (!gestureMoved || gestureSettled) return
        gestureSettled = true
        val h = heightPx.floatValue
        if (h <= 0.5f) return
        val minH = minHeightPx
        val maxH = maxHeightPx
        val closeTravel = minH * 0.24f
        // 只有真正拖到最低高度以下一定距离，或已经在最低高度继续快速下滑，才直接关闭；
        // 从全屏一路往下快速甩，也先滑到半屏，不会一次从全屏直接消失。
        if (h <= minH - closeTravel || (h <= minH + 2f && velocityY > 1100f)) {
            animateHeight(scope, target = 0f, spec = Motion.spec(Motion.Settle, 0.001f), hideWhenDone = true)
            return
        }
        val canExpand = maxH > minH + 1f
        val target = if (canExpand && !freeStop) {
            when {
                velocityY < -650f -> maxH
                velocityY > 650f -> minH
                h > (minH + maxH) * 0.5f -> maxH
                else -> minH
            }
        } else {
            h.coerceIn(minH, maxH)
        }
        if (kotlin.math.abs(target - h) > 0.5f) {
            animateHeight(scope, target = target, spec = Motion.spec(Motion.Settle, 0.001f), hideWhenDone = false)
        } else {
            heightPx.floatValue = target
        }
    }
}

@Composable
private fun LabSheet(
    scenario: LabScenario?,
    state: LabSheetState,
    scope: CoroutineScope,
    deviceCornerDp: Dp,
    modifier: Modifier = Modifier
) {
    if (scenario == null) return
    val colors = MaterialTheme.colorScheme
    val velocityTracker = remember { VelocityTracker() }
    val nested = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 只接管手指输入；松手后的列表惯性 / 回弹不驱动抽屉，避免二次乱动。
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy >= 0f) return Offset.Zero
                val h = state.heightPx.floatValue
                val headroom = state.maxHeightPx - h
                if (headroom <= 0.5f) return Offset.Zero
                val expand = (-dy).coerceAtMost(headroom)
                state.markDrag()
                state.heightPx.floatValue = (h + expand).coerceAtMost(state.maxHeightPx)
                return Offset(0f, -expand)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = available.y
                if (dy <= 0f) return Offset.Zero
                val h = state.heightPx.floatValue
                if (h <= 0.5f) return Offset.Zero
                val shrink = dy.coerceAtMost(h)
                state.markDrag()
                state.heightPx.floatValue = h - shrink
                return Offset(0f, shrink)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = deviceCornerDp, topEnd = deviceCornerDp))
            .background(colors.surface)
            .then(
                // 读取 heightPx 只在布局阶段：拖动时只改外层高度与内容约束，不重组。
                Modifier.layout { measurable, constraints ->
                    val raw = state.heightPx.floatValue.roundToInt()
                        .coerceIn(0, constraints.maxHeight)
                    if (raw <= 0) {
                        layout(constraints.maxWidth, 0) {}
                    } else {
                        val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, raw))
                        layout(constraints.maxWidth, raw) { placeable.placeRelative(0, 0) }
                    }
                }
            )
            .nestedScroll(nested)
            .pointerInput(state) {
                // 统一旁观整张抽屉上的手势：记录速度，抬手时只落位一次。
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    velocityTracker.resetTracking()
                    state.gestureMoved = false
                    state.gestureSettled = false
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change != null) {
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                        }
                        pressed = event.changes.any { it.pressed }
                    }
                    val velocityY = velocityTracker.calculateVelocity().y
                    state.onGestureEnd(scope, velocityY)
                }
            }
            .testTag("sheet-lab-panel")
    ) {
        Column(Modifier.fillMaxSize()) {
            // 把手 + 标题区：整块都是可按住拖动的区域。
            Column(
                Modifier
                    .fillMaxWidth()
                    .pointerInput(state) {
                        detectVerticalDragGestures(
                            onDragStart = { state.markDrag() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                state.dragBy(dragAmount)
                            },
                            onDragEnd = {},
                            onDragCancel = {}
                        )
                    }
                    .padding(top = 10.dp)
                    .testTag("sheet-lab-header")
            ) {
                Box(
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(46.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.onSurfaceVariant.copy(alpha = 0.32f))
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            scenario.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (state.freeStop) "松手：自由停靠" else "松手：吸附档位",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    DialogCloseIcon(
                        onClick = { state.animateToDismiss(scope) },
                        modifier = Modifier.testTag("sheet-lab-close")
                    )
                }
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (scenario.form) {
                    LabFormBody()
                } else {
                    LabListBody(rowCount = scenario.rowCount)
                }
            }
        }
    }
}

@Composable
private fun LabListBody(rowCount: Int, listModifier: Modifier = Modifier, tag: String = "sheet-lab-list") {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = listModifier.fillMaxSize().testTag(tag),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(count = rowCount) { index ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth().height(62.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${index + 1}",
                        fontWeight = FontWeight.Bold,
                        color = colors.primary,
                        modifier = Modifier.width(30.dp)
                    )
                    Text("抽屉内部列表项 ${index + 1}", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun LabFormBody() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
            .testTag("sheet-lab-form"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("动作名称", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                Text("例如：上斜哑铃卧推", color = colors.onSurfaceVariant)
            }
        }
        Text("身体部位", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("胸部", "背部", "腿部").forEachIndexed { index, label ->
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (index == 0) colors.primary.copy(alpha = 0.18f) else colors.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            label,
                            fontWeight = FontWeight.SemiBold,
                            color = if (index == 0) colors.primary else colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
        Text(
            "这是一段短表单内容：整张抽屉高度刚好包住这些元素。按住表单里的任意位置上下拖，背景不缩放，下滑超过阈值就会关闭。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.primary,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text("保存（仅演示）", color = colors.onPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

private enum class MochiCompareScenario(
    val tag: String,
    val title: String,
    val description: String,
    val initialLarge: Boolean
) {
    Half(
        tag = "mochi-half",
        title = "Mochi 对照 · 半屏起步",
        description = "半屏是悬浮 8dp 的圆角卡片；上拖先展开到全屏，背景在全屏段才缩放；松手按速度投影吸附或关闭。",
        initialLarge = false
    ),
    Full(
        tag = "mochi-full",
        title = "Mochi 对照 · 全屏起步",
        description = "从全屏开始；按住面板或列表下滑，经过半屏继续下滑超过约 1/4 屏或快速甩动关闭。",
        initialLarge = true
    )
}

@Stable
private class MochiCompareState {
    var visible by mutableStateOf(false)
    var scenario by mutableStateOf<MochiCompareScenario?>(null)
    var screenHeightPx: Float = 0f
    var largeTopPx: Float = 0f
    var rubberBandPx: Float = 0f
    var minPullPx: Float = 0f
    var cancelUpPx: Float = 0f
    var downFlingPx: Float = 0f
    val topPx = mutableFloatStateOf(0f)
    var gestureMoved: Boolean = false
    var gestureSettled: Boolean = false
    var gestureStartTop: Float = 0f
    var dragRawTop: Float = 0f
    private var animJob: Job? = null

    val mediumTopPx: Float get() = screenHeightPx * 0.5f

    /** Mochi：presence 0..1 表示从屏幕底升到最低档（半屏）的进度。 */
    val presence: Float
        get() {
            if (!visible || screenHeightPx <= 0f) return 0f
            val top = topPx.floatValue
            if (!top.isFinite() || top >= screenHeightPx) return 0f
            val low = mediumTopPx
            return ((screenHeightPx - top) / (screenHeightPx - low).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }

    /** Mochi：largeness 只在半屏→全屏这一段从 0 走到 1，半屏开合阶段恒为 0。 */
    val largeness: Float
        get() {
            if (!visible || screenHeightPx <= 0f) return 0f
            val top = topPx.floatValue
            if (!top.isFinite()) return 0f
            val large = largeTopPx
            val medium = mediumTopPx
            if (medium <= large + 1f) return if (top <= large + 0.5f) 1f else 0f
            if (top >= medium) return 0f
            if (top <= large) return 1f
            val t = ((top - large) / (medium - large)).coerceIn(0f, 1f)
            return 1f - t * t * (3f - 2f * t)
        }

    val pageShrink: Float
        get() = if (visible) largeness.coerceIn(0f, 1f) else 0f

    fun open(scenario: MochiCompareScenario, scope: CoroutineScope) {
        animJob?.cancel()
        this.scenario = scenario
        visible = true
        gestureMoved = false
        gestureSettled = false
        topPx.floatValue = screenHeightPx.coerceAtLeast(1f)
        val target = if (scenario.initialLarge) largeTopPx else mediumTopPx
        val spec = Motion.spec(if (scenario.initialLarge) Motion.Present else Motion.Page, 0.001f)
        animateTop(scope, target, spec, hideWhenDone = false)
    }

    fun cancelImmediate() {
        animJob?.cancel()
        animJob = null
        visible = false
        scenario = null
        topPx.floatValue = screenHeightPx
    }

    fun animateToDismiss(scope: CoroutineScope) {
        if (!visible) return
        animateTop(scope, screenHeightPx, Motion.spec(Motion.Settle, 0.001f), hideWhenDone = true)
    }

    fun beginGesture() {
        gestureMoved = false
        gestureSettled = false
        gestureStartTop = topPx.floatValue
        dragRawTop = topPx.floatValue
    }

    fun beginDrag() {
        markDrag()
    }

    fun markDrag() {
        if (!gestureMoved) {
            gestureMoved = true
            animJob?.cancel()
        }
    }

    /** 手指直接拖面板（把手/标题区）：顶部越界时使用 Mochi 同款橡皮筋阻尼。 */
    fun dragBy(deltaY: Float) {
        markDrag()
        dragRawTop = (dragRawTop + deltaY).coerceAtMost(screenHeightPx)
        val raw = dragRawTop
        val shown = if (raw < largeTopPx) {
            largeTopPx - rubberBandValue(largeTopPx - raw, screenHeightPx, rubberBandPx)
        } else {
            raw
        }
        topPx.floatValue = shown.coerceIn(0f, screenHeightPx)
    }

    /** 列表滚到边界后的嵌套滚动（Mochi sheetScroll）：返回实际消耗的 top 位移。 */
    fun scrollBy(deltaY: Float): Float {
        if (!gestureMoved) dragRawTop = topPx.floatValue
        markDrag()
        val old = dragRawTop
        val next = (old + deltaY).coerceIn(largeTopPx, screenHeightPx)
        dragRawTop = next
        topPx.floatValue = next
        return next - old
    }

    fun animateTop(
        scope: CoroutineScope,
        target: Float,
        spec: androidx.compose.animation.core.AnimationSpec<Float>,
        hideWhenDone: Boolean
    ) {
        animJob?.cancel()
        val start = topPx.floatValue
        val safeTarget = target.coerceIn(0f, screenHeightPx.coerceAtLeast(1f))
        var job: Job? = null
        job = scope.launch {
            try {
                animate(start, safeTarget, animationSpec = spec) { value, _ ->
                    topPx.floatValue = value.coerceIn(0f, screenHeightPx.coerceAtLeast(1f))
                }
            } finally {
                if (animJob === job) {
                    topPx.floatValue = safeTarget
                    if (hideWhenDone && safeTarget >= screenHeightPx - 0.5f) {
                        visible = false
                        scenario = null
                    }
                }
            }
        }
        animJob = job
    }

    fun onGestureEnd(scope: CoroutineScope, velocityY: Float) {
        if (!gestureMoved || gestureSettled) return
        gestureSettled = true
        val shown = topPx.floatValue
        val height = screenHeightPx
        if (height <= 0f) return
        if (shown >= height - 0.5f) {
            visible = false
            scenario = null
            return
        }
        val detentTops = listOf(largeTopPx, mediumTopPx)
        val fromTop = detentTops.minBy { abs(it - gestureStartTop) }
        val projected = shown + velocityY * 0.22f
        var targetTop = detentTops.minBy { abs(it - projected) }
        val lowerTop = detentTops.filter { it > fromTop + 1f }.minOrNull()
        val pullDown = shown - fromTop
        // MochiSheet.settleDrag 的方向性拉动规则：明显向下拉时优先落到下一档。
        if (pullDown >= minPullPx && velocityY >= -cancelUpPx && lowerTop != null) {
            val stepSpan = (lowerTop - fromTop).coerceAtLeast(1f)
            if (targetTop <= fromTop + 0.5f &&
                (projected >= fromTop + stepSpan * 0.28f || velocityY >= downFlingPx)
            ) {
                targetTop = lowerTop
            }
        }
        val dismiss = abs(height - projected) < abs(targetTop - projected)
        if (dismiss) {
            animateTop(scope, height, Motion.spec(Motion.Settle, 0.001f), hideWhenDone = true)
        } else if (abs(targetTop - shown) > 0.5f) {
            val spec = Motion.spec(
                if (targetTop == mediumTopPx) Motion.Page else Motion.Present,
                0.001f
            )
            animateTop(scope, targetTop, spec, hideWhenDone = false)
        } else {
            topPx.floatValue = targetTop
        }
    }
}

private fun rubberBandValue(overshoot: Float, dimension: Float, max: Float): Float {
    if (max <= 0f || dimension <= 0f || overshoot <= 0f) return 0f
    val f = (1f - 1f / (overshoot * 0.55f / dimension + 1f)) * dimension
    return f / (1f + f / max)
}

@Composable
private fun MochiCompareSheet(
    state: MochiCompareState,
    scenario: MochiCompareScenario?,
    dark: Boolean,
    scope: CoroutineScope,
    deviceCornerDp: Dp
) {
    if (!state.visible || scenario == null) return
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val velocityTracker = remember { VelocityTracker() }
    val nested = remember(state) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y >= 0f) return Offset.Zero
                // Mochi：往上先拉高面板，到最高档后把剩余上滑交给内部列表。
                if (state.topPx.floatValue <= state.largeTopPx + 0.5f) return Offset.Zero
                val used = state.scrollBy(available.y)
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y <= 0f) return Offset.Zero
                // Mochi：列表回到顶后继续下拉，拖的是面板。
                if (state.topPx.floatValue >= state.screenHeightPx - 0.5f) return Offset.Zero
                val used = state.scrollBy(available.y)
                return Offset(0f, used)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        val scrimAlpha = if (dark) 0.5f else 0.3f
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = (0.7f * state.presence + 0.3f * state.largeness).coerceIn(0f, 1f)
                    if (a > 0f) drawRect(Color.Black, alpha = scrimAlpha * a)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = { state.animateToDismiss(scope) }
                )
                .testTag("sheet-lab-mochi-scrim")
        )

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val l = state.largeness.coerceIn(0f, 1f)
                            // 圆角跟随设备屏幕 R 角：半屏是屏幕 R 的 75%，展开到全屏后收齐到设备 R。
                            val halfR = deviceCornerDp * 0.75f
                            val topR = halfR + (deviceCornerDp - halfR) * l
                            val bottomR = halfR * (1f - l)
                            shape = RoundedCornerShape(
                                topStart = topR,
                                topEnd = topR,
                                bottomEnd = bottomR,
                                bottomStart = bottomR
                            )
                            clip = true
                        }
                        .background(colors.surface)
                        .nestedScroll(nested)
                        .pointerInput(state) {
                            // 与实验抽屉同样只旁观整张面板的手势速度，抬手时按 Mochi 规则落位一次。
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                velocityTracker.resetTracking()
                                state.beginGesture()
                                velocityTracker.addPosition(down.uptimeMillis, down.position)
                                var pressed = true
                                while (pressed) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (change != null) {
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    }
                                    pressed = event.changes.any { it.pressed }
                                }
                                val velocityY = velocityTracker.calculateVelocity().y
                                state.onGestureEnd(scope, velocityY)
                            }
                        }
                        .testTag("sheet-lab-mochi-panel")
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .pointerInput(state) {
                                    detectVerticalDragGestures(
                                        onDragStart = { state.beginDrag() },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            state.dragBy(dragAmount)
                                        },
                                        onDragEnd = {},
                                        onDragCancel = {}
                                    )
                                }
                                .padding(top = 6.dp)
                                .testTag("sheet-lab-mochi-header")
                        ) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .width(36.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.onSurfaceVariant.copy(alpha = 0.35f))
                            )
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        scenario.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "MochiSheet 源码复刻 · 两档停靠",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                                DialogCloseIcon(
                                    onClick = { state.animateToDismiss(scope) },
                                    modifier = Modifier.testTag("sheet-lab-mochi-close")
                                )
                            }
                        }

                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            LabListBody(
                                rowCount = 28,
                                tag = "sheet-lab-mochi-list"
                            )
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val top = state.topPx.floatValue.roundToInt().coerceIn(0, h)
            val l = state.largeness.coerceIn(0f, 1f)
            val insetPx = with(density) { 8.dp.toPx() }
            val gap = (insetPx * (1f - l)).roundToInt().coerceIn(0, (w / 2).coerceAtLeast(0))
            val panelW = (w - 2 * gap).coerceAtLeast(0)
            val panelH = (h - gap - top).coerceAtLeast(0)
            if (panelW <= 0 || panelH <= 0) {
                layout(w, h) {}
            } else {
                val placeable = measurables.first().measure(Constraints.fixed(panelW, panelH))
                layout(w, h) {
                    placeable.place(gap, top)
                }
            }
        }
    }
}
