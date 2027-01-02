package com.fitnote.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 独立 V4 弹窗宿主：完整搬入原 V4（V1 内核 [GlassMorphDialog]）的玻璃面板、液滴吐出/飞回、
 * 锚点挖空、拖影与内容显影实现，但只使用本文件内的符号，不依赖 V1 的任何类、函数或 CompositionLocal。
 * 可与现有 V4 并排对比，确认后再决定业务是否切换。
 */
@Stable
class GlassV4StandaloneDialogHostState {
    internal class Entry(val token: Any) {
        var anchorWindow by mutableStateOf(Rect.Zero)
        // 无触发控件（空锚点 / Rect.Zero）：液滴起点与回收到屏幕中心，而不是某个按钮位置。
        var centerAnchor by mutableStateOf(false)
        var maxWidth by mutableStateOf(320.dp)
        var maxHeightReduction by mutableStateOf(0.dp)
        var verticalMargin by mutableStateOf(16.dp)
        var contentPadding by mutableStateOf(20.dp)
        var panelCornerRadius by mutableStateOf(28.dp)
        var anchorCornerRadius by mutableStateOf<Dp?>(null)
        // 距离中心越远的弹窗展开/收起越慢，并在飞行阶段补上路径拖影；近距离弹窗保持原节奏。
        var adaptiveMotion by mutableStateOf(false)
        var onDismissRequest by mutableStateOf<() -> Unit>({})
        var instant by mutableStateOf(false)
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
    }

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var visible by mutableStateOf(false)
        private set

    /** 宿主每次重新挂载后已经画出的帧数（非 State，仅用于等玻璃层画稳再撤返回封面）。 */
    var drawnFrames: Int = 0
        internal set

    /** 返回封面等待期间逐帧自增，强制宿主重画以把液态玻璃底画稳（不参与界面状态）。 */
    var warmTick by mutableIntStateOf(0)
        internal set

    fun show(
        token: Any,
        anchorWindow: Rect,
        maxWidth: Dp,
                onDismissRequest: () -> Unit,
        maxHeightReduction: Dp = 0.dp,
        verticalMargin: Dp = 16.dp,
        contentPadding: Dp = 20.dp,
        panelCornerRadius: Dp = 28.dp,
        anchorCornerRadius: Dp? = null,
        adaptiveMotion: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val e = entry?.takeIf { it.token === token } ?: Entry(token)
        e.anchorWindow = anchorWindow
        e.centerAnchor = anchorWindow.width <= 0f || anchorWindow.height <= 0f
        e.maxWidth = maxWidth
        e.maxHeightReduction = maxHeightReduction
        e.verticalMargin = verticalMargin
        e.contentPadding = contentPadding
        e.panelCornerRadius = panelCornerRadius
        e.anchorCornerRadius = anchorCornerRadius
        e.adaptiveMotion = adaptiveMotion
        e.onDismissRequest = onDismissRequest
        e.content = content
        if (entry !== e) entry = e
        visible = true
    }

    fun hide(token: Any? = null) {
        val cur = entry ?: return
        if (token == null || cur.token === token) visible = false
    }

    internal fun clear(token: Any?) {
        val cur = entry ?: return
        if (!visible && (token == null || cur.token === token)) entry = null
    }

    internal fun dismissFromHost() {
        val e = entry ?: return
        hide(e.token)
        e.onDismissRequest()
    }

    /** 返回来源后宿主重新接管时直接落终态，不重播液滴展开动画。 */
    fun markInstant() {
        entry?.instant = true
    }
}

@Composable
fun rememberGlassV4StandaloneDialogHostState(): GlassV4StandaloneDialogHostState = remember { GlassV4StandaloneDialogHostState() }

val LocalGlassV4StandaloneDialog = compositionLocalOf<GlassV4StandaloneDialogHostState?> { null }

/**
 * 独立 V4 声明式弹窗：在 [GlassV4StandaloneDialogHost] 存在时走液态滴出弹窗；缺失时退回普通 [GlassDialog]。
 * [sourceBounds] 是触发控件在窗口里的位置；传 null 或空矩形/Rect.Zero 时视为无触发按钮，
 * 液滴起点与回收到屏幕中心。需要页面根布局挂载 [GlassV4StandaloneDialogHost]（FitNoteRoot 已统一挂载）。
 */
@Composable
fun GlassV4StandaloneDialog(
    visible: Boolean,
    sourceBounds: Rect?,
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 320.dp,
    maxHeightReduction: Dp = 0.dp,
    verticalMargin: Dp = 16.dp,
    contentPadding: Dp = 20.dp,
    panelCornerRadius: Dp = 28.dp,
    anchorCornerRadius: Dp? = null,
    adaptiveMotion: Boolean = false,
    content: @Composable () -> Unit
) {
    val host = LocalGlassV4StandaloneDialog.current
    if (host == null) {
        GlassDialog(
            visible = visible,
            onDismissRequest = onDismissRequest,
            maxWidth = maxWidth,
            maxHeightReduction = maxHeightReduction
        ) { content() }
        return
    }
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    if (visible) {
        SideEffect {
            host.show(
                token = token,
                anchorWindow = sourceBounds ?: Rect.Zero,
                maxWidth = maxWidth,
                onDismissRequest = { latestDismiss() },
                maxHeightReduction = maxHeightReduction,
                verticalMargin = verticalMargin,
                contentPadding = contentPadding,
                panelCornerRadius = panelCornerRadius,
                anchorCornerRadius = anchorCornerRadius,
                adaptiveMotion = adaptiveMotion
            ) { latestContent() }
        }
    }
    LaunchedEffect(visible, host) {
        if (!visible) host.hide(token)
    }
    DisposableEffect(token, host) {
        onDispose { host.hide(token) }
    }
}

@Composable
fun GlassV4StandaloneDialogHost(
    state: GlassV4StandaloneDialogHostState,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    skipIntro: Boolean = false
) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val windowSnapshot = rememberFitDialogWindowSnapshot(visible, entry.token, dark)

    // 距离自适应：锚点离屏幕中心越远，飞行路径越长。近距离保持原节奏，远距离放慢并延长“吐泡脱离”阶段，
    // 否则 1000px 的位移被压进 200 多毫秒，即使 60fps 一直满帧也会因每帧位移过大而像闪现。
    val config = LocalConfiguration.current
    val screenW = config.screenWidthDp * density.density
    val screenH = config.screenHeightDp * density.density
    val anchorCenterX = entry.anchorWindow.center.x
    val anchorCenterY = entry.anchorWindow.center.y
    val distX = anchorCenterX - screenW / 2f
    val distY = anchorCenterY - screenH / 2f
    val distPx = sqrt(distX * distX + distY * distY)
    val nearDistPx = 140f * density.density
    val farDistPx = 420f * density.density
    val farT = if (entry.adaptiveMotion) {
        ((distPx - nearDistPx) / (farDistPx - nearDistPx)).coerceIn(0f, 1f)
    } else 0f
    val openStiffness = lerp(185f, 90f, farT)
    val closeStiffness = lerp(165f, 110f, farT)
    // 弹簧参数与下拉菜单对齐：展开快、中段形变大、末端轻微过冲回弹；收起稍软像被吸回按钮。
    val openSpec = remember(openStiffness) {
        spring(dampingRatio = 0.76f, stiffness = openStiffness, visibilityThreshold = 0.0005f)
    }
    val closeSpec = remember(closeStiffness) {
        spring(dampingRatio = 0.80f, stiffness = closeStiffness, visibilityThreshold = 0.0005f)
    }
    val progress = remember(entry.token) {
        Animatable(if (!interactive || skipIntro || entry.instant) 1f else 0f)
    }
    val wallClockMotion = LocalGlassDialogWallClockMotion.current
    val debugTimeScale = GlassDialogDebugMotion.timeScale
    LaunchedEffect(visible, motion, wallClockMotion, debugTimeScale, entry.token, interactive, skipIntro, entry.instant) {
        when {
            !interactive || skipIntro -> progress.snapTo(1f)
            !motion -> {
                progress.snapTo(if (visible) 1f else 0f)
                if (!visible) state.clear(entry.token)
            }
            visible -> {
                if (entry.instant) progress.snapTo(1f)
                else if (progress.value < 1f) {
                    withGlassDialogWallClockMotion(wallClockMotion, debugTimeScale) {
                        progress.animateTo(1f, openSpec)
                    }
                }
            }
            else -> {
                withGlassDialogWallClockMotion(wallClockMotion, debugTimeScale) {
                    progress.animateTo(0f, closeSpec)
                }
                state.clear(entry.token)
            }
        }
    }

    // 收起后半段内容透明度已归零，但弹簧还在回原位；此时卸载可点击内容，避免点到看不见的弹窗行，
    // 同时让原位置的触发按钮可以立刻被再次点击（高频重播）。阈值与内容 alpha 的 0.66 对齐。
    val contentActive by remember(entry.token, progress) {
        derivedStateOf { state.visible || progress.value > 0.66f }
    }

    // 只有真正展开态才拦截返回键：收起动画播放期间（visible=false）返回键要正常给页面用；静态场景也不接管。
    if (interactive) {
        BackHandler(enabled = visible) { state.dismissFromHost() }
    }

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    var hostSize by remember { mutableStateOf(IntSize.Zero) }
    val holeSlop = with(density) { 2.dp.toPx() }
    val anchorHoleLocal = if (entry.centerAnchor) {
        Rect(
            hostSize.width / 2f,
            hostSize.height / 2f,
            hostSize.width / 2f,
            hostSize.height / 2f
        )
    } else {
        Rect(
            entry.anchorWindow.left - hostOrigin.x - holeSlop,
            entry.anchorWindow.top - hostOrigin.y - holeSlop,
            entry.anchorWindow.right - hostOrigin.x + holeSlop,
            entry.anchorWindow.bottom - hostOrigin.y + holeSlop
        )
    }
    val scrimTarget = if (dark) 0.45f else 0.28f
    androidx.compose.runtime.DisposableEffect(state) {
        state.drawnFrames = 0
        onDispose { }
    }
    Box(
        modifier
            .fillMaxSize()
            .semantics { dialog() }
            .onGloballyPositioned {
                hostOrigin = it.positionInWindow()
                hostSize = it.size
            }
            .then(
                Modifier.drawWithContent {
                    state.warmTick
                    drawContent()
                    state.drawnFrames++
                }
            )
    ) {
        // 暗幕只负责视觉，不再整屏吞点击：展开时只在按钮四周铺可点区域（按钮本身留洞），
        // 收起动画期间完全放行触摸，这样展开中/收起途中都能继续点按钮，实现高频重播/打断。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimTarget * v4StandaloneSmoothstep(0.30f, 0.86f, progress.value)
                }
                .background(Color.Black)
        )
        if (visible && interactive) {
            OutsideTapScrim(
                anchorLocal = anchorHoleLocal,
                onClick = { state.dismissFromHost() }
            )
        }
        V4StandaloneMorphDialogLayer(
            entry = entry,
            hostOrigin = hostOrigin,
            progress = { progress.value },
            showContent = contentActive,
            blockContentInput = interactive && !visible,
            windowSnapshot = windowSnapshot
        )
        // 收起动画期间在弹窗之上铺一层透明拦截：除了原位触发按钮的洞，其它位置的点击全部吞掉，
        // 既不会点到正在缩回的弹窗内容，也不会穿透到弹窗下面的页面控件；按钮洞仍可立刻再次点开（高频重播）。
        if (interactive && !visible) {
            OutsideTapScrim(
                anchorLocal = anchorHoleLocal,
                onClick = {}
            )
        }
    }
}

@Composable
private fun V4StandaloneMorphDialogLayer(
    entry: GlassV4StandaloneDialogHostState.Entry,
    hostOrigin: Offset,
    progress: () -> Float,
    showContent: Boolean,
    blockContentInput: Boolean,
    windowSnapshot: FitDialogWindowSnapshot
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val visual = LocalVisualEffects.current
    val staticGlass = LocalStaticGlassStyle.current
    val backdrop = LocalGlassBackdrop.current
    val dark = colors.background.luminance() < 0.5f
    val shaderSupported = remember { isRuntimeShaderSupported() }
    val liquid = backdrop != null && !visual.useOpaqueFallback && shaderSupported && !staticGlass
    val useGlass = backdrop != null && !visual.useOpaqueFallback

    val panelPosRef = remember(entry.token) { arrayOfNulls<Offset>(1) }
    val morphOffsetRef = remember(entry.token) { FloatArray(2) }
    // 弹簧过冲（p > 1）时面板实际外框尺寸大于最终卡片，内容层/贴边高光必须按同一比例同步放大，
    // 否则高光边框会停在最终位置不跟着外弹，看起来边框先落位、与弹窗分成两层。
    val morphScaleRef = remember(entry.token) { FloatArray(2) { 1f } }
    val liquidGeom = remember(entry.token) { FloatArray(24) }
    val trailState = remember(entry.token) { V4StandaloneTrailState() }
    // 收起后半段内容已卸载，仍要按原来的内容高度算面板几何，避免液滴/面板尺寸跳变。
    val cachedPanelH = remember(entry.token) { floatArrayOf(0f) }
    val cornerPx = with(density) { entry.panelCornerRadius.toPx() }
    val seedSizePx = with(density) { 36.dp.toPx() }
    val padPx = with(density) { 30.dp.toPx() }
    val rimWidthPx = with(density) { 2.2.dp.toPx() }
    val rimStrength = if (dark) 0.10f else 0.55f
    val tintColor = if (dark) FitDarkPalette.DialogTint else Color.White
    val tintAlpha = if (dark) FitDarkPalette.DialogTintAlpha else 0.55f
    val liquidShadowAlpha = if (dark) FitNewDialogGlassLook.shadowAlphaDark else FitNewDialogGlassLook.shadowAlphaLight
    val shadowSpreadPx = with(density) { FitNewDialogGlassLook.shadowRadiusDp.dp.toPx() }
    val shadowOffsetYPx = with(density) { FitNewDialogGlassLook.shadowOffsetYDp.dp.toPx() }
    // 玻璃膜保持均匀纯色（不再叠整面顶部 sheen，避免大弹窗出现明显上下渐变）。
    val sheenStrength = 0f
    val marginPx = with(density) { 16.dp.toPx() }
    val verticalMarginPx = with(density) { entry.verticalMargin.toPx() }
    val maxHeightReductionPx = with(density) { entry.maxHeightReduction.toPx() }
    val blendMaxPx = with(density) { 28.dp.toPx() }
    // 挖空真实圆形按钮时多让出一点边距，避免外沿高光贴着按钮画出一圈残影。
    val holeMarginPx = with(density) { 1.5.dp.toPx() }
    // 统一用新版弹窗玻璃：10dp 模糊 + 1.06 倍中心放大背景快照，动画（液滴/拖影/弹簧）保持原样。
    val glassBlurPx = with(density) { FitNewDialogGlassLook.blurDp.dp.toPx() }
    val snapGeom = remember(entry.token) { FloatArray(4) }
    val snapshotBackdrop = remember(windowSnapshot, hostOrigin, entry.token, backdrop, dark) {
        if (backdrop != null && (windowSnapshot.image == null || windowSnapshot.dark != dark)) {
            FitLiveZoomedBackdrop(backdrop, snapGeom)
        } else {
            FitDialogSnapshotBackdrop(windowSnapshot.image, hostOrigin, snapGeom)
        }
    }

    val liquidSurface: Modifier = if (liquid && backdrop != null) {
        Modifier.drawPlainBackdrop(
            backdrop = snapshotBackdrop,
            shape = { RectangleShape },
            effects = {
                vibrancy()
                blur(glassBlurPx)
                runtimeShaderEffect(
                    key = "FitNoteGlassV4StandaloneDialogLiquid",
                    shaderString = GLASS_MENU_LIQUID_SHADER,
                    uniformShaderName = "content"
                ) {
                    progress()
                    val g = liquidGeom
                    setFloatUniform("boxSize", size.width, size.height)
                    setFloatUniform("coordOffset", glassBlurPx, glassBlurPx)
                    // a = 真实圆形按钮（挖空），b = 正在吐出/飞向屏幕中心的液滴→弹窗
                    setFloatUniform("aCenter", g[0], g[1])
                    setFloatUniform("aHalf", g[2], g[3])
                    setFloatUniform("aRadius", g[4])
                    setFloatUniform("bCenter", g[5], g[6])
                    setFloatUniform("bHalf", g[7], g[8])
                    setFloatUniform("bRadius", g[9])
                    setFloatUniform("fuse", g[10])
                    // 远距离弹窗飞行时，把上一帧到当前帧之间的两个中间形态也并入玻璃轮廓，
                    // 相当于 3 个子帧的时间超采样：路径空隙被液态拖影补上，不再一帧一个孤立泡泡。
                    setFloatUniform("t1Center", g[11], g[12])
                    setFloatUniform("t1Half", g[13], g[14])
                    setFloatUniform("t1Radius", g[15])
                    setFloatUniform("t2Center", g[16], g[17])
                    setFloatUniform("t2Half", g[18], g[19])
                    setFloatUniform("t2Radius", g[20])
                    setFloatUniform("trailWeight", g[21])
                    setFloatUniform("trailSoft", g[22])
                    setFloatUniform("trailOpacity", g[23])
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintAlpha", tintAlpha)
                    setFloatUniform("sheen", sheenStrength)
                    setFloatUniform("rimWidth", rimWidthPx)
                    // 液滴还贴在按钮/卡片上时挖空触发物（保留实体与融合颈）；脱离之后把锚点权重降到 0，
                    // 只保留 B 面板本身，不在触发按钮/卡片位置残留玻璃模糊，也不会被触发器形状的洞咬掉一块。
                    val holeT = v4StandaloneSmoothstep(0.30f, 0.44f, progress())
                    setFloatUniform("holeMargin", holeMarginPx)
                    // 无触发控件（中心锚点）没有要挖空的按钮，锚点权重恒为 0。
                    setFloatUniform("anchorWeight", if (entry.centerAnchor) 0f else 1f - holeT)
                    setFloatUniform("rimStrength", rimStrength)
                    // 投影随收/展进度一起减弱、收窄：弹窗缩成小液滴时不再顶着和整块面板一样大的黑影，
                    // 展开到 p=1 时仍保持原来的满投影。
                    val shadowT = v4StandaloneSmoothstep(0.06f, 0.68f, progress())
                    setFloatUniform("shadowAlpha", liquidShadowAlpha * shadowT)
                    setFloatUniform("shadowOffset", 0f, shadowOffsetYPx * lerp(0.35f, 1f, shadowT))
                    setFloatUniform("shadowSpread", shadowSpreadPx * lerp(0.22f, 1f, shadowT))
                    // 最后一帧落到 0 时一起淡掉投影，避免按钮先被暗影罩住再恢复。
                    setFloatUniform("vAlpha", v4StandaloneSmoothstep(0.0f, 0.04f, progress()))
                }
            }
        )
    } else Modifier

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val viewportW = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val panelW = min(entry.maxWidth.toPx(), viewportW - marginPx * 2f).coerceAtLeast(120.dp.toPx())
        val maxH = (viewportH - verticalMarginPx * 2f - maxHeightReductionPx).coerceAtLeast(120.dp.toPx())

        val cachedH = cachedPanelH[0]
        val contentPlaceable = subcompose("morph-dialog-content", {
            if (showContent) {
                // 与旧 GlassDialogHost 一致：把弹窗背后的页面 backdrop 透传给弹窗内部控件。
                // 否则弹窗内的嵌套液态玻璃（如「我的」弹窗里的账号卡片）只能采样到根层的纯色环境底，
                // 失去透明度、变成一块实心蓝色/灰色。
                CompositionLocalProvider(
                    LocalSurfaceBackdrop provides (if (useGlass) backdrop else null),
                    LocalGlassBackdrop provides (if (useGlass) backdrop else null),
                    LocalGlassOnGlass provides useGlass,
                    LocalFitGlassInsideDialog provides true
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (blockContentInput) {
                                    // 收起动画一开始就吞掉所有触摸，避免缩回过程中继续点到正在消失的弹窗按钮/行。
                                    Modifier.pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                } else Modifier
                            )
                            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                            .graphicsLayer {
                                val p = progress()
                                // 与下拉菜单同节奏：泡泡展开中后段内容才由糊缩变清晰，收起时先退场再缩回液滴。
                                // ease-out 展开让外框在 0.62 前已能包住内容（覆盖率≈1），蓝板随面板显影、不再晚一步/悬空。
                                alpha = v4StandaloneSmoothstep(0.62f, 0.90f, p)
                                if (p > 1f) {
                                    // 跟随面板弹簧过冲：外框被弹大多少，内容和贴边高光就同步放大多少。
                                    scaleX = morphScaleRef[0]
                                    scaleY = morphScaleRef[1]
                                } else {
                                    val s = lerp(0.78f, 1f, v4StandaloneSmoothstep(0.52f, 0.98f, p))
                                    scaleX = s
                                    scaleY = s
                                }
                                transformOrigin = TransformOrigin.Center
                                translationX = morphOffsetRef[0]
                                translationY = morphOffsetRef[1]
                            }
                            // 高光必须画在 graphicsLayer 内部，才会跟随面板缩放、位移和内容淡入；
                            // 放在外面会在液滴还没展开时就以最终面板矩形画在屏幕中心，收起时也会残留一圈。
                            .then(
                                when {
                                    dark -> Modifier.fitGlassEdgeHighlight(RoundedCornerShape(entry.panelCornerRadius), alpha = 0.30f)
                                    else -> Modifier
                                }
                            )
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(if (entry.contentPadding > 0.dp) Modifier.padding(entry.contentPadding) else Modifier)
                        ) {
                            entry.content?.invoke()
                        }
                    }
                }
            } else {
                // 内容已完全透明但弹簧还在收尾：只保留同样高度的空占位，不再挂任何 clickable / pointerInput，
                // 这样点击会落到原位置的触发按钮上，而不是看不见的弹窗内容。
                Box(Modifier.fillMaxWidth())
            }
        }).first().measure(
            if (showContent || cachedH <= 0f) {
                Constraints(
                    minWidth = panelW.toInt().coerceAtLeast(1),
                    maxWidth = panelW.toInt().coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = maxH.toInt().coerceAtLeast(1)
                )
            } else {
                Constraints.fixed(panelW.toInt().coerceAtLeast(1), cachedH.roundToInt().coerceAtLeast(1))
            }
        )
        val panelH = if (showContent) {
            contentPlaceable.height.toFloat().also { cachedPanelH[0] = it }
        } else cachedH.coerceAtLeast(1f)
        val pos = Offset((viewportW - panelW) / 2f, (viewportH - panelH) / 2f)
        panelPosRef[0] = pos
        val panelRect = Rect(pos.x, pos.y, pos.x + panelW, pos.y + panelH)
        val viewportCenter = Offset(viewportW / 2f, viewportH / 2f)
        val anchorLocal = if (entry.centerAnchor) {
            Rect(viewportCenter.x, viewportCenter.y, viewportCenter.x, viewportCenter.y)
        } else {
            Rect(
                entry.anchorWindow.left - hostOrigin.x,
                entry.anchorWindow.top - hostOrigin.y,
                entry.anchorWindow.right - hostOrigin.x,
                entry.anchorWindow.bottom - hostOrigin.y
            )
        }

        val pRaw = progress().coerceAtLeast(0f).coerceAtMost(1.25f)
        // 与下拉菜单一致的两段式：
        // 阶段一（0→0.42）：从圆形按钮朝向屏幕中心的那条边先鼓出一颗小圆泡，沿按钮→中心方向滑出脱离；
        // 阶段二（0.42→1）：脱离后的泡泡一路飞向屏幕中心，同时摊开成圆角矩形弹窗，末段轻微过冲回弹。
        // 收起自动走逆过程：面板先缩成泡泡、沿原路飞回按钮边，再被按钮吸回去。
        // 无触发控件时：没有按钮可依附，种子液滴直接以屏幕中心为圆心，展开与收回都以屏幕中心为起点/终点。
        val seedRect = if (entry.centerAnchor) {
            Rect(
                viewportCenter.x - seedSizePx / 2f,
                viewportCenter.y - seedSizePx / 2f,
                viewportCenter.x + seedSizePx / 2f,
                viewportCenter.y + seedSizePx / 2f
            )
        } else {
            v4StandaloneSeed(anchorLocal, panelRect, seedSizePx)
        }
        val frame = v4StandaloneMorphRect(
            anchor = anchorLocal,
            seed = seedRect,
            panel = panelRect,
            panelCornerPx = cornerPx,
            progress = pRaw,
            cornerProgress = v4StandaloneCornerProgress(pRaw),
            density = density.density
        )
        val frameRect = Rect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height)
        morphOffsetRef[0] = frameRect.center.x - panelRect.center.x
        morphOffsetRef[1] = frameRect.center.y - panelRect.center.y
        if (panelRect.width > 0f && panelRect.height > 0f) {
            morphScaleRef[0] = frameRect.width / panelRect.width
            morphScaleRef[1] = frameRect.height / panelRect.height
        }

        val prevP = if (entry.adaptiveMotion && liquid) trailState.previousOf(pRaw) else null
        val trailActive = prevP != null &&
            abs(pRaw - prevP) > 0.0015f &&
            pRaw > 0.05f && pRaw < 0.86f
        var trail1Radius = 0f
        val trail1Rect: Rect? = if (trailActive) {
            val r = v4StandaloneMorphRect(
                anchor = anchorLocal,
                seed = seedRect,
                panel = panelRect,
                panelCornerPx = cornerPx,
                progress = prevP!!,
                cornerProgress = v4StandaloneCornerProgress(prevP),
                density = density.density
            )
            trail1Radius = r.radiusPx
            Rect(r.left, r.top, r.left + r.width, r.top + r.height)
        } else null
        var trail2Radius = 0f
        val trail2Rect: Rect? = if (trailActive) {
            val midP = (prevP!! + pRaw) * 0.5f
            val r = v4StandaloneMorphRect(
                anchor = anchorLocal,
                seed = seedRect,
                panel = panelRect,
                panelCornerPx = cornerPx,
                progress = midP,
                cornerProgress = v4StandaloneCornerProgress(midP),
                density = density.density
            )
            trail2Radius = r.radiusPx
            Rect(r.left, r.top, r.left + r.width, r.top + r.height)
        } else null

        if (liquid) {
            var left = min(anchorLocal.left, frameRect.left)
            var top = min(anchorLocal.top, frameRect.top)
            var right = max(anchorLocal.right, frameRect.right)
            var bottom = max(anchorLocal.bottom, frameRect.bottom)
            if (trail1Rect != null) {
                left = min(left, trail1Rect.left); top = min(top, trail1Rect.top)
                right = max(right, trail1Rect.right); bottom = max(bottom, trail1Rect.bottom)
            }
            if (trail2Rect != null) {
                left = min(left, trail2Rect.left); top = min(top, trail2Rect.top)
                right = max(right, trail2Rect.right); bottom = max(bottom, trail2Rect.bottom)
            }
            left -= padPx; top -= padPx; right += padPx; bottom += padPx
            val boxW = (right - left).roundToInt().coerceAtLeast(1)
            val boxH = (bottom - top).roundToInt().coerceAtLeast(1)
            val g = liquidGeom
            g[0] = anchorLocal.center.x - left
            g[1] = anchorLocal.center.y - top
            g[2] = anchorLocal.width / 2f
            g[3] = anchorLocal.height / 2f
            val fullRoundAnchor = min(anchorLocal.width, anchorLocal.height) / 2f
            g[4] = if (entry.centerAnchor) 0f else entry.anchorCornerRadius?.let { min(it.toPx(), fullRoundAnchor) } ?: fullRoundAnchor
            g[5] = frameRect.center.x - left
            g[6] = frameRect.center.y - top
            g[7] = frameRect.width / 2f
            g[8] = frameRect.height / 2f
            g[9] = frame.radiusPx
            val dx = max(0f, max(anchorLocal.left - frameRect.right, frameRect.left - anchorLocal.right))
            val dy = max(0f, max(anchorLocal.top - frameRect.bottom, frameRect.top - anchorLocal.bottom))
            val gap = sqrt(dx * dx + dy * dy)
            val neck = v4StandaloneSmoothstep(0.02f, 0.12f, pRaw) * (1f - v4StandaloneSmoothstep(0.30f, 0.52f, pRaw))
            val proximity = 1f - v4StandaloneSmoothstep(16.dp.toPx() * 0.35f, 16.dp.toPx() * 2.6f, gap)
            val dropMin = min(frameRect.width, frameRect.height)
            g[10] = if (entry.centerAnchor) 0f else min(blendMaxPx, dropMin * 0.6f) * neck * proximity
            // 路径拖影：把上一帧与中间形态当作额外的 B 轮廓并进玻璃场，形成连续的时间超采样拖尾。
            val t1 = trail1Rect
            val t2 = trail2Rect
            if (t1 != null && t2 != null) {
                g[11] = t1.center.x - left; g[12] = t1.center.y - top
                g[13] = t1.width / 2f; g[14] = t1.height / 2f; g[15] = trail1Radius
                g[16] = t2.center.x - left; g[17] = t2.center.y - top
                g[18] = t2.width / 2f; g[19] = t2.height / 2f; g[20] = trail2Radius
                g[21] = 1f
                g[22] = 10.dp.toPx()
                g[23] = 0.55f
            } else {
                g[11] = 0f; g[12] = 0f; g[13] = 0f; g[14] = 0f; g[15] = 0f
                g[16] = 0f; g[17] = 0f; g[18] = 0f; g[19] = 0f; g[20] = 0f
                g[21] = 0f; g[22] = 10.dp.toPx(); g[23] = 0.55f
            }
            snapGeom[0] = left
            snapGeom[1] = top
            snapGeom[2] = g[5] // frame center X (box local)
            snapGeom[3] = g[6] // frame center Y (box local)
            val glassPlaceable = subcompose("morph-dialog-glass", {
                Box(Modifier.fillMaxSize().then(liquidSurface))
            }).first().measure(Constraints.fixed(boxW, boxH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(left.roundToInt(), top.roundToInt())
                contentPlaceable.place(pos.x.roundToInt(), pos.y.roundToInt())
            }
        } else {
            val shape = RoundedCornerShape(with(density) { frame.radiusPx.toDp() })
            val fallback: Modifier = when {
                useGlass && backdrop != null -> Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(glassBlurPx)
                        lens(
                            refractionHeight = 14.dp.toPx(),
                            refractionAmount = 26.dp.toPx(),
                            depthEffect = true
                        )
                    },
                    highlight = { if (dark) null else Highlight.Default },
                    shadow = {
                        Shadow(
                            radius = 20.dp,
                            offset = DpOffset(0.dp, 6.dp),
                            color = Color.Black.copy(alpha = if (dark) 0.42f else 0.16f)
                        )
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) 0.06f else 0.52f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(if (dark) FitDarkPalette.DialogTint.copy(alpha = FitDarkPalette.DialogTintAlpha) else Color.White.copy(alpha = 0.56f))
                    }
                )
                staticGlass && !visual.useOpaqueFallback -> Modifier.fitStaticGlassSurface(
                    shape = shape,
                    dark = dark,
                    shadowRadius = 20.dp,
                    shadowOffsetY = 6.dp,
                    shadowAlpha = if (dark) 0.42f else 0.16f
                )
                else -> Modifier.background(colors.surface, shape)
            }
            val glassW = frame.width.roundToInt().coerceAtLeast(1)
            val glassH = frame.height.roundToInt().coerceAtLeast(1)
            val glassPlaceable = subcompose("morph-dialog-glass", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = v4StandaloneSmoothstep(0.02f, 0.14f, progress()) }
                        .then(fallback)
                )
            }).first().measure(Constraints.fixed(glassW, glassH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(frame.left.roundToInt(), frame.top.roundToInt())
                contentPlaceable.place(pos.x.roundToInt(), pos.y.roundToInt())
            }
        }
    }
}

/** 圆角进度：前中段保持圆泡，后段才收成面板圆角（与下拉菜单同一节奏）。 */
private fun v4StandaloneCornerProgress(p: Float): Float = v4StandaloneSmoothstep(0.42f, 0.98f, p)

/**
 * 从圆形按钮边缘「朝向屏幕中心」长出来的小液滴种子（与下拉菜单的 anchorEdgeSeed 同一做法）：
 * 种子中心落在按钮朝屏幕中心那条半径上、往里缩半个种子，这样液滴会从按钮面向中心的那侧边鼓出来，
 * 方向随按钮位置变化（左按钮向右吐、右按钮向左吐、上方按钮向下吐……）。
 */
private fun v4StandaloneSeed(anchor: Rect, panel: Rect, seedSizePx: Float): Rect {
    val s = min(seedSizePx, min(anchor.width, anchor.height)).coerceAtLeast(1f)
    val half = s * 0.5f
    val dx = panel.center.x - anchor.center.x
    val dy = panel.center.y - anchor.center.y
    val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val ux = dx / dist
    val uy = dy / dist
    // 圆形按钮与矩形卡片/菜单行都通用：沿「锚点中心 → 弹窗中心」射线，算出锚点边界距离，
    // 让种子边缘正好贴在锚点朝向屏幕中心的那条边上（圆形时退化为 R - 种子半径，与旧版完全一致）。
    val halfW = anchor.width / 2f
    val halfH = anchor.height / 2f
    val tx = if (abs(ux) > 0.0001f) halfW / abs(ux) else Float.MAX_VALUE
    val ty = if (abs(uy) > 0.0001f) halfH / abs(uy) else Float.MAX_VALUE
    val edgeDist = min(tx, ty)
    val reach = (edgeDist - half).coerceAtLeast(0f)
    val cx = anchor.center.x + ux * reach
    val cy = anchor.center.y + uy * reach
    return Rect(cx - half, cy - half, cx + half, cy + half)
}

/**
 * 按钮吐出液滴 → 飞向屏幕中心 → 摊开成弹窗的几何（与下拉菜单 [glassMenuMorphRect] 同一套节奏）：
 * - 阶段 1（0→0.32）：按钮边缘先鼓出一颗小圆泡（略纵向拉长像水滴），沿按钮→中心方向滑出脱离；
 * - 阶段 2（0.32→1）：脱离后的泡泡一边飞向屏幕中心、一边以 ease-out 摊开成圆角矩形，末段才从圆泡收成面板圆角；
 * - 收起走逆过程：弹窗先缩回泡泡、沿原路回到按钮边，再缩小被按钮吸回去；
 * - 弹簧过冲时 progress 可略大于 1，表现为落定时的轻微放大过冲与回弹。
 */
private fun v4StandaloneMorphRect(
    anchor: Rect,
    seed: Rect,
    panel: Rect,
    panelCornerPx: Float,
    progress: Float,
    cornerProgress: Float,
    density: Float
): V4StandaloneMorphRect {
    val raw = progress.coerceAtLeast(0f)
    val settleT = raw.coerceIn(0f, 1f)
    val detachEnd = 0.32f
    val detach = v4StandaloneSmoothstep(0f, detachEnd, settleT)
    val exRaw = if (raw <= detachEnd) 0f else ((raw - detachEnd) / (1f - detachEnd)).coerceAtLeast(0f)
    // 尺寸/位移展开用 ease-out（先快后慢）：让面板在内容开始淡入（p≈0.62）前就长到接近最终大小，
    // 避免高面板（如「我的」弹窗）内容淡入时外框还只有一半，账号蓝色玻璃板顶出面板外悬空再被包住。
    // 弹簧过冲段（exRaw > 1）保持线性，落定时轻微放大回弹的手感不变。
    val ex = if (exRaw <= 1f) 1f - (1f - exRaw) * (1f - exRaw) else exRaw
    val moveT = ex.coerceIn(0f, 1f)
    val cardW = panel.width.coerceAtLeast(1f)
    val cardH = panel.height.coerceAtLeast(1f)
    val seedMin = min(seed.width, seed.height).coerceAtLeast(1f)
    val dxDir = panel.center.x - seed.center.x
    val dyDir = panel.center.y - seed.center.y
    val dist = sqrt(dxDir * dxDir + dyDir * dyDir).coerceAtLeast(1f)
    val detachTravel = min(42f * density, dist * 0.36f)
    val detachedCx = seed.center.x + dxDir / dist * detachTravel * detach
    val detachedCy = seed.center.y + dyDir / dist * detachTravel * detach
    // 阶段 1 只在按钮边缘长成一颗近圆小液滴，不提前扯成大片。
    val bubbleW = lerp(seedMin * 0.42f, seedMin * 0.96f, detach)
    val bubbleH = bubbleW * lerp(1f, 1.08f, detach)
    val width = lerp(bubbleW, cardW, ex).coerceAtLeast(1f)
    val height = lerp(bubbleH, cardH, ex).coerceAtLeast(1f)
    val cx = lerp(detachedCx, panel.center.x, moveT)
    // 飞向屏幕中心时带一点沿运动方向的柔性冲量，首尾为 0，连续不跳变。
    val travelDir = if (panel.center.y >= seed.center.y) 1f else -1f
    val dip = travelDir * min(6f * density, abs(panel.center.y - seed.center.y) * 0.08f) *
        sin(PI.toFloat() * moveT)
    val cy = lerp(detachedCy, panel.center.y, moveT) + dip
    val corners = panelCornerPx + cardW * 0.48f * (1f - cornerProgress.coerceIn(0f, 1f))
    val finalRadius = min(cardH / 2f, corners)
    val bubbleRadius = min(bubbleW, bubbleH) / 2f
    val radius = lerp(bubbleRadius, finalRadius, cornerProgress.coerceIn(0f, 1f))
        .coerceIn(0f, min(width, height) / 2f)
    return V4StandaloneMorphRect(cx - width / 2f, cy - height / 2f, width, height, radius)
}

/**
 * 记录上一帧的动画进度，供运动拖影做子帧超采样：当前帧把「上一帧形态 → 中间形态 → 当前形态」
 * 三个时间点并进同一块液态玻璃轮廓，屏幕上连续两帧之间的路径空隙就被拖影填上。
 * 同一帧内可能多次 measure（进度不变或极小变化）时不推进历史。
 */
private class V4StandaloneTrailState {
    private var lastP: Float? = null
    private var prevP: Float? = null
    fun previousOf(p: Float): Float? {
        val last = lastP
        if (last == null) {
            lastP = p
            return null
        }
        if (abs(p - last) < 0.0015f) return prevP
        prevP = last
        lastP = p
        return prevP
    }
}

private class V4StandaloneMorphRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val radiusPx: Float
)

private fun v4StandaloneSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

