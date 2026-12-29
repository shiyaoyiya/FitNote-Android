package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 全局通用的容器变换（Container Transform）时间参数：
 * 去掉弹簧，进入/收回共用显式时长 tween + 对称 CubicBezier(0.4, 0, 0.2, 1)，总时长 420ms。
 * 收回从当前进度开始，只用剩余进度 × 总时长，保证被手势或返回打断后节奏一致。
 */
object ContainerMotion {
    const val DurationMs = 420
    private const val MinMs = 1

    val Ease = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** 收回用「时间反转」的对称曲线：把进入曲线镜像，返回时几何轨迹与进入完全对齐。 */
    val ReverseEase = Easing { fraction ->
        val f = fraction.coerceIn(0f, 1f)
        1f - Ease.transform(1f - f)
    }

    fun enterSpec(animatorScale: Float, motionScale: Float): TweenSpec<Float> =
        tween(durationMs(animatorScale, motionScale, 1f), easing = Ease)

    fun exitSpec(animatorScale: Float, motionScale: Float, fromProgress: Float): TweenSpec<Float> =
        tween(durationMs(animatorScale, motionScale, fromProgress), easing = ReverseEase)

    private fun durationMs(animatorScale: Float, motionScale: Float, fraction: Float): Int {
        val slow = motionScale.coerceIn(0.25f, 8f)
        val anim = animatorScale.coerceIn(0.1f, 3f)
        // 除以系统 animator duration scale 补偿：墙钟时长恒等于 420ms × 慢放倍率 × 剩余进度。
        val ms = (DurationMs * slow * fraction.coerceIn(0.02f, 1f) / anim).roundToInt()
        return ms.coerceAtLeast(MinMs)
    }
}

/** 调试页慢放倍率：只有 `lab/container/{key}` 测试子页读取它（由调试页滑杆写入），业务页恒为 1×。 */
val LocalContainerMotionScale = compositionLocalOf { 1f }

/** 根布局下发系统 animator duration scale，用于时长补偿（墙钟时长不受系统动画缩放影响）。 */
val LocalContainerAnimatorScale = compositionLocalOf { 1f }

/**
 * 容器变换的来源：被点击控件的屏幕矩形、按控件真实形状算出的圆角、底色以及可选的图层快照。
 * 图层快照由 [Modifier.containerSource] 持续录制，让开场第一帧就是真实卡片内容。
 */
@Stable
data class ContainerTransformOrigin(
    val bounds: Rect,
    val cornerPx: Float,
    val cardColor: Color,
    val layer: GraphicsLayer? = null,
    /** 点击当帧就拷好的来源元素像素快照（来源页退出组合后图层会被回收，不能等到目的页再去录）。 */
    val snapshot: ImageBitmap? = null
)

/**
 * 容器变换页暴露给根布局的“同一条进度”句柄：
 * 进入展开、预测性返回拖动、松手取消、松手提交、点返回按钮全部驱动同一个 [progress]。
 */
@Stable
class ContainerProgressHandle(
    val progress: Animatable<Float, AnimationVector1D>,
    val hasOrigin: Boolean
)

/** 根布局与子页共享的一次容器变换状态：动画期间底层顶部页必须保持绘制，不能提前停画。 */
@Stable
class ContainerTransitionState {
    var keepUnderlying by mutableStateOf(false)

    /** 容器页正在收回/落定（返回按钮或预测性返回），底部页面的底栏据此随容器缩回提前淡入。 */
    var returning by mutableStateOf(false)

    /** 当前容器变换页的进度句柄；没有容器变换页时为 null。 */
    var activeHandle by mutableStateOf<ContainerProgressHandle?>(null)
}

val LocalContainerTransitionState = staticCompositionLocalOf<ContainerTransitionState?> { null }

/** 子页统一返回入口：容器变换页会先反向收回来源再真正出栈；没有来源时从占位方块收回。 */
val LocalContainerTransformBack = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * 全应用唯一的页面容器变换引擎（对齐 mochi 的 MaterialContainerTransform 来源变形）：
 * - 来源由 [sourceKey] 在进场时向 [ContainerSourceRegistry] 解析（实时锚点 → 点击记录 → 无来源占位 72dp 方块）；
 * - 被点击元素本身就是容器：容器矩形从元素原位放大到全屏，起始圆角取控件真实形状；
 * - 元素自身的画面跟着容器一起放大并交叉淡出，目的页整页从同一矩形长出来、逐渐铺满全屏，不额外套悬浮卡片；
 * - 背景在展开过程逐渐压暗，容器铺满后交给目的页背景；
 * - 进入/收回同一条 [progress]（0=来源，1=全屏），预测性返回拖动由根布局统一接管（与训练页同款浮层），
 *   松手提交 = 剩余进度 × 总时长 × 慢放倍率；取消则回弹到整屏。
 */
@Composable
fun ContainerTransformPage(
    sourceKey: String?,
    onPopBack: () -> Unit,
    modifier: Modifier = Modifier,
    placeholderColor: Color = MaterialTheme.colorScheme.surface,
    /** 收回时只画底色圆角卡片、不把整页内容压扁进来源矩形（来源是又宽又扁的胶囊时，压扁的内容会变成一道细条闪一下）。 */
    solidReverse: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val motionOn = LocalMotionEnabled.current
    val motionScale = LocalContainerMotionScale.current
    val animatorScale = LocalContainerAnimatorScale.current
    val containerState = LocalContainerTransitionState.current
    val pageBackground = MaterialTheme.colorScheme.background
    val density = LocalDensity.current
    val placeholderSizePx = with(density) { 72.dp.toPx() }
    val placeholderCornerPx = with(density) { 18.dp.toPx() }
    val origin = remember(sourceKey) {
        if (motionOn) ContainerSourceRegistry.resolveOrigin(sourceKey) else null
    }
    val hasOrigin = origin != null
    // 被点击元素自己的像素快照：点击当帧已由 ContainerSource.record() 同步拷进 origin.snapshot；
    // 这里再兜底从图层拷一次（来源页退出组合后图层可能被回收，所以不能只靠这里）。
    var sourceSnapshot by remember(sourceKey) { mutableStateOf(origin?.snapshot) }

    // 本页是否已经完成过一次展开。从上层容器子页返回时 NavHost 会重新组合这一页，
    // 若不记住状态 progress 会回到 0 重播一遍展开动画（表现为返回时整页又弹一下）。
    // rememberSaveable 跟随 backstack entry 保存，只在当前这次停留在页面内有效。
    var alreadyEntered by rememberSaveable(sourceKey) { mutableStateOf(!motionOn) }

    val progress = remember(sourceKey) { Animatable(if (!motionOn || alreadyEntered) 1f else 0f) }
    // settled：处于全屏静止态（可响应预测性返回手势）。拖动/自动进出期间为 false。
    var settled by remember(sourceKey) { mutableStateOf(!motionOn || alreadyEntered) }
    var reversing by remember(sourceKey) { mutableStateOf(false) }
    var gestureActive by remember(sourceKey) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val handle = remember(progress, hasOrigin) { ContainerProgressHandle(progress, hasOrigin) }
    DisposableEffect(handle, containerState) {
        containerState?.activeHandle = handle
        onDispose {
            if (containerState?.activeHandle === handle) containerState?.activeHandle = null
            containerState?.keepUnderlying = false
        }
    }

    // 进入：先让来源矩形这一帧真正上屏，再从来源展开到全屏。
    LaunchedEffect(sourceKey, motionOn) {
        if (!motionOn) {
            progress.snapTo(1f)
            settled = true
            containerState?.keepUnderlying = false
            return@LaunchedEffect
        }
        if (alreadyEntered) {
            // 从更深的容器子页返回：本页已经展开过，直接恢复整屏终态，不再重播展开。
            progress.snapTo(1f)
            settled = true
            containerState?.keepUnderlying = false
            return@LaunchedEffect
        }
        containerState?.keepUnderlying = true
        settled = false
        if (sourceSnapshot == null) {
            origin?.layer?.let { layer ->
                runCatching { layer.toImageBitmap() }.getOrNull()?.let { sourceSnapshot = it }
            }
        }
        withFrameNanos { }
        progress.animateTo(1f, ContainerMotion.enterSpec(animatorScale, motionScale))
        if (!reversing && !gestureActive && progress.value >= 0.999f) {
            settled = true
            alreadyEntered = true
            containerState?.keepUnderlying = false
        }
    }

    val latestOnPop by rememberUpdatedState(onPopBack)
    val finishAndPop: () -> Unit = {
        // 容器落回来源后恢复现场（弹窗行进入的页面在这里重开弹窗、保持高亮）。
        ContainerSourceRegistry.invokeReturnAction(sourceKey)
        latestOnPop()
    }

    val requestBack: () -> Unit = {
        when {
            !motionOn -> finishAndPop()
            reversing -> Unit
            else -> {
                reversing = true
                settled = false
                gestureActive = false
                containerState?.keepUnderlying = true
                containerState?.returning = true
                scope.launch {
                    if (progress.value > 0.01f) {
                        val from = progress.value.coerceIn(0.02f, 1f)
                        progress.animateTo(0f, ContainerMotion.exitSpec(animatorScale, motionScale, from))
                    }
                    // 收回来源落定的一帧再出栈，避免出栈早于最后一帧导致跳回整屏。
                    withFrameNanos { }
                    finishAndPop()
                }
            }
        }
    }
    val backStable = rememberUpdatedState(requestBack)

    // 预测性返回（拖动未松手 → 浮层随左右边缘偏移 → 松手收回到来源）统一由根布局接管，
    // 与训练页同一套：这里不再自建 PredictiveBackHandler，保证每个页面返回手感一致。

    val boxModifier = modifier
        .fillMaxSize()
        .drawWithContent {
            val p = progress.value.coerceIn(0f, 1f)
            if (!motionOn || p >= 0.999f) {
                drawRect(pageBackground)
                drawContent()
            } else if (reversing && p <= 0.002f) {
                // 收回落定帧（p=0）：本页不画任何东西，直接露出底下的来源页/弹窗现场。
                // 返回出栈后旧页可能还会在组合里残留一两帧，这一帧若画内容会在来源行上多出一块白色页头（闪一下）。
                // 只在收回时透明：进场 p=0 首帧仍要画出源头小卡片，避免从弹窗行起飞时先露一帧空日历。
            } else {
                // 变形期间目的页层不铺整屏底色：底层列表必须透出来被压暗，来源元素才像从列表里悬浮放大。
                // 背景遮罩全屏均匀连续，不做底栏挖空/底部裁切；底栏在快照里随背景一起自然压暗。
                drawRect(Color.Black.copy(alpha = 0.36f * p))
                drawContainerMorph(
                    origin = origin,
                    sourceSnapshot = sourceSnapshot,
                    pageBackground = pageBackground,
                    placeholderColor = placeholderColor,
                    placeholderSizePx = placeholderSizePx,
                    placeholderCornerPx = placeholderCornerPx,
                    p = p,
                    drawPage = true,
                    pageFade = if (solidReverse && reversing) ((p - 0.15f) / 0.35f).coerceIn(0f, 1f) else 1f
                )
            }
        }

    val blockTouches = motionOn && !settled && !gestureActive

    CompositionLocalProvider(
        LocalContainerTransformBack provides { backStable.value() }
    ) {
        Box(boxModifier) {
            content()
            if (blockTouches) {
                // 容器展开/收回期间屏蔽目的页触摸，避免点到底下正在变换的内容。
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        }
                )
            }
        }
    }
}

/** [ContainerTransformRoute] 内容区域如何补系统栏内边距（与原 ImmersivePage 规则一致）。 */
enum class ContainerTransformInsets {
    /** 普通沉浸页：状态栏 + 导航栏内边距。 */
    SystemBars,
    /** 自己用 TopChrome 处理状态栏的页面：只补导航栏内边距。 */
    NavigationBarsOnly,
    /** 页面完全自管内边距。 */
    None,
}

/**
 * 业务页统一的容器变换组件封装。
 *
 * 用法：路由注册处把 `ImmersivePage(containerTransform = true)` 替换成本组件，
 * 页面只需要接收 `back` 作为返回按钮回调，不用再自己写 ContainerTransformPage、
 * 也不用在 content 里读取 LocalContainerTransformBack：
 *
 * ```
 * ContainerTransformRoute(
 *     sourceKey = ContainerRoutes.sourceKey("account"),
 *     onPopBack = immediateContainerPop,
 * ) { back ->
 *     AccountConnectionScreen(..., onBack = back)
 * }
 * ```
 *
 * 来源侧配套：给被点击的元素挂 `Modifier.containerSource(source)`，
 * 点击时调用 `source.record()`（或 `source.recordThen { ... }`）再导航。
 */
@Composable
fun ContainerTransformRoute(
    sourceKey: String?,
    onPopBack: () -> Unit,
    modifier: Modifier = Modifier,
    insets: ContainerTransformInsets = ContainerTransformInsets.SystemBars,
    placeholderColor: Color = MaterialTheme.colorScheme.surface,
    solidReverse: Boolean = false,
    content: @Composable BoxScope.(back: () -> Unit) -> Unit
) {
    ContainerTransformPage(
        sourceKey = sourceKey,
        onPopBack = onPopBack,
        modifier = modifier,
        placeholderColor = placeholderColor,
        solidReverse = solidReverse
    ) {
        val back = LocalContainerTransformBack.current ?: onPopBack
        val insetModifier = when (insets) {
            ContainerTransformInsets.SystemBars -> Modifier.statusBarsPadding().navigationBarsPadding()
            ContainerTransformInsets.NavigationBarsOnly -> Modifier.navigationBarsPadding()
            ContainerTransformInsets.None -> Modifier
        }
        Box(Modifier.fillMaxSize().then(insetModifier)) {
            content(back)
        }
    }
}

private fun ContentDrawScope.drawContainerMorph(
    origin: ContainerTransformOrigin?,
    sourceSnapshot: ImageBitmap?,
    pageBackground: Color,
    placeholderColor: Color,
    placeholderSizePx: Float,
    placeholderCornerPx: Float,
    p: Float,
    drawPage: Boolean = true,
    pageFade: Float = 1f
) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) {
        drawContent()
        return
    }
    val src: Rect
    val srcCorner: Float
    val baseColor: Color
    val layer: GraphicsLayer?
    if (origin != null) {
        src = origin.bounds
        srcCorner = origin.cornerPx
        baseColor = origin.cardColor
        layer = origin.layer
    } else {
        // 无来源占位：屏幕水平居中、垂直约 40% 的 72×72dp 圆角方块。
        val left = (w - placeholderSizePx) / 2f
        val top = h * 0.4f - placeholderSizePx / 2f
        src = Rect(left, top, left + placeholderSizePx, top + placeholderSizePx)
        srcCorner = placeholderCornerPx
        baseColor = placeholderColor
        layer = null
    }

    // 容器矩形 = 被点击元素本身：从元素原位/原尺寸一路长到全屏（mochi MaterialContainerTransform 同款几何）。
    val rect = Rect(
        lerpF(src.left, 0f, p),
        lerpF(src.top, 0f, p),
        lerpF(src.right, w, p).coerceAtLeast(lerpF(src.left, 0f, p) + 1f),
        lerpF(src.bottom, h, p).coerceAtLeast(lerpF(src.top, 0f, p) + 1f)
    )
    val corner = (srcCorner * (1f - p)).coerceIn(0f, min(rect.width, rect.height) * 0.5f)

    // 元素被“拿到半空”时背景逐渐压暗，不额外造卡片、不画悬浮投影：变化的始终是元素自己这个容器。
    // 压暗与进度成正比（而不是在 p<0.28 才快速撤掉）：返回时最后 100ms 才不会从深灰突然跳亮闪一下。
    val dimAlpha = 0.36f * p
    // 背景压暗在 ContainerTransformPage 里用全屏均匀 drawRect 画（不挖空底栏、不裁底部），这里只画容器本体。

    val path = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(corner, corner)))
    }
    // 交叉淡化不能出现“两边半透明叠一起”的中间帧：容器本身必须不透明（来源底色先压到目的页底色上，
    // 半透明来源色如 primary@10% 直接画会漏出底层来源页，浅色页就是一片白闪），
    // 目的页整页从第一帧起就垫在不透明底上，来源元素画面再叠在它上面渐隐——总覆盖恒为 100%。
    val bgMix = smoothstep(0.16f, 0.58f, p)
    val containerBase = androidx.compose.ui.graphics.lerp(
        baseColor.compositeOver(pageBackground),
        pageBackground,
        bgMix
    )
    val pageScale = rect.width / w
    // 来源画面从 p=0 的 1 很快淡出；目的页在 p<=0.06 内就淡入到完全不透明。
    // 之前目的页到 p=0.52 才淡满：菜单行这种又宽又扁的来源在 p≈0.2 时容器已经很高，
    // 里面大半截还是空白底色，缩回/展开时就像一张白卡在菜单上闪一下。提前把目的页画满，
    // 整个变形过程始终是完整页面内容，只在最后不到 30ms（p<0.06，卡片还很小）交还来源行本身
    // （p=0 时目的页 alpha=0，不会在行里透出子页页头）。
    val sourceAlpha = 1f - smoothstep(0.10f, 0.48f, p)
    val pageAlpha = smoothstep(0f, 0.06f, p) * pageFade.coerceIn(0f, 1f)
    val kCard = rect.width / src.width.coerceAtLeast(1f)

    clipPath(path) {
        // 不透明容器底：来源元素底色过渡到目的页背景色，盖住底层来源页。
        drawRect(
            color = containerBase,
            topLeft = rect.topLeft,
            size = rect.size
        )

        // 目的页整页从同一个矩形里缩放长出来：整页内容随容器一起放大，最后自然铺满全屏。
        // 目的页按 pageAlpha 淡入；0 帧只留不透明底色 + 来源元素内容，落定不会透出子页页头。
        if (drawPage && pageScale > 0.0001f && pageAlpha > 0.001f) {
            translate(left = rect.left, top = rect.top) {
                clipRect(left = 0f, top = 0f, right = rect.width, bottom = rect.height) {
                    if (pageAlpha >= 0.999f) {
                        scale(scaleX = pageScale, scaleY = pageScale, pivot = Offset.Zero) {
                            this@drawContainerMorph.drawContent()
                        }
                    } else {
                        drawIntoCanvas { canvas ->
                            canvas.saveLayer(Rect(0f, 0f, rect.width, rect.height), Paint().apply {
                                alpha = pageAlpha.coerceIn(0f, 1f)
                            })
                            scale(scaleX = pageScale, scaleY = pageScale, pivot = Offset.Zero) {
                                this@drawContainerMorph.drawContent()
                            }
                            canvas.restore()
                        }
                    }
                }
            }
        }

        // 被点击元素自己的画面跟着容器一起放大并逐渐淡出，与目的页交叉过渡（不是另造一张悬浮卡片）。
        if (sourceAlpha > 0.001f && (sourceSnapshot != null || layer != null)) {
            translate(left = rect.left, top = rect.top) {
                clipRect(left = 0f, top = 0f, right = rect.width, bottom = rect.height) {
                    scale(scaleX = kCard, scaleY = kCard, pivot = Offset.Zero) {
                        if (sourceAlpha >= 0.999f) {
                            if (sourceSnapshot != null) {
                                drawImage(sourceSnapshot, topLeft = Offset.Zero)
                            } else {
                                layer?.let { drawLayer(it) }
                            }
                        } else {
                            drawIntoCanvas { canvas ->
                                canvas.saveLayer(
                                    Rect(0f, 0f, src.width, src.height),
                                    Paint().apply { alpha = sourceAlpha.coerceIn(0f, 1f) }
                                )
                                if (sourceSnapshot != null) {
                                    drawImage(sourceSnapshot, topLeft = Offset.Zero)
                                } else {
                                    layer?.let { drawLayer(it) }
                                }
                                canvas.restore()
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}