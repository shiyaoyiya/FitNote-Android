package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * 弹簧档位（口径与 mochi-compose 一致）：响应周期 [responseSeconds]（秒）+ 阻尼比 [dampingRatio]。
 * 刚度由 `(2π / response)²` 换算，阈值是绝对像素（mochi 约定 0.0005）。
 */
data class MotionSpringLevel(
    val name: String,
    val responseSeconds: Float,
    val dampingRatio: Float,
    val visibilityThreshold: Float = 0.0005f,
) {
    val stiffness: Float get() = motionSpringStiffness(responseSeconds)
}

/** response（秒）→ stiffness：`(2π / response)²`。 */
internal fun motionSpringStiffness(responseSeconds: Float): Float {
    val omega = (2.0 * PI / responseSeconds).toFloat()
    return omega * omega
}

/**
 * FitNote 动效 token。
 *
 * - 弹簧统一为 8 档（口径与 mochi-compose 一致：response 周期秒数 + damping 阻尼比）：
 *   [Page] / [Present] / [Control] / [Settle] / [QuickSettle] / [Bounce] / [PressDown] / [PressRelease]；
 * - 时长固定三档 tween（120 / 220 / 320ms），另有一档专用于休息倒计时圆环每秒补间的
 *   线性 1000ms；
 * - 新动效只引用这里的 token，不再就地写时间数字或弹簧参数。
 */
object Motion {
    // —— 弹簧 8 档（stiffness = (2π / response)²，单位与 Compose spring(stiffness) 一致） ——

    /** 翻页 / 大块位移落位：临界阻尼，约 0.42s 收尾。 */
    val Page = MotionSpringLevel("Page", responseSeconds = 0.42f, dampingRatio = 1f)

    /** 弹窗、面板、卡片的展开与入场：约 0.42s，轻微回弹（5%）。 */
    val Present = MotionSpringLevel("Present", responseSeconds = 0.42f, dampingRatio = 0.86f)

    /** 选中 / 落位 / 滑杆值：约 0.34s，过冲 0.5%，落位有重量感。 */
    val Control = MotionSpringLevel("Control", responseSeconds = 0.34f, dampingRatio = 0.86f)

    /** 共享元素标题、一般位移落位：临界阻尼，约 0.28s。 */
    val Settle = MotionSpringLevel("Settle", responseSeconds = 0.28f, dampingRatio = 1f)

    /** 快速透明度 / 指示器变化：临界阻尼，约 0.16s。 */
    val QuickSettle = MotionSpringLevel("QuickSettle", responseSeconds = 0.16f, dampingRatio = 1f)

    /** 「弹一下」：卡片入场、节拍脉冲，约 0.34s，过冲 12.6%。 */
    val Bounce = MotionSpringLevel("Bounce", responseSeconds = 0.34f, dampingRatio = 0.55f)

    /** 按下：约 0.22s 起手，过冲 8.4%（按下的快速跟手）。 */
    val PressDown = MotionSpringLevel("PressDown", responseSeconds = 0.22f, dampingRatio = 0.62f)

    /** 松手回弹 / 按压缩放：约 0.38s，过冲 8.4%。 */
    val PressRelease = MotionSpringLevel("PressRelease", responseSeconds = 0.38f, dampingRatio = 0.62f)

    /** 全部 8 档，供单测与「全部常量都有对应换算」检查使用。 */
    val levels: List<MotionSpringLevel> = listOf(
        Page, Present, Control, Settle, QuickSettle, Bounce, PressDown, PressRelease
    )

    /** Float 弹簧：使用档位自带的绝对阈值（默认 0.0005）。 */
    fun spec(level: MotionSpringLevel): SpringSpec<Float> = spec(level, level.visibilityThreshold)

    /** 任意类型的弹簧：可传入该类型自己的可见性阈值（如 Offset.VisibilityThreshold）。 */
    fun <T> spec(level: MotionSpringLevel, visibilityThreshold: T): SpringSpec<T> =
        spring(dampingRatio = level.dampingRatio, stiffness = level.stiffness, visibilityThreshold = visibilityThreshold)

    const val Fast = 120
    const val Base = 220
    const val Slow = 320
    const val TimerTick = 1000

    /** 逐项铺开 / 收起：每一项自身的展开时长与相邻两项的起步间隔（毫秒）。 */
    const val StaggerItem = 180
    const val StaggerStep = 40

    /** 逐项铺开的总时长：第一项先走 [StaggerItem]，此后每隔 [StaggerStep] 多铺开一项。 */
    fun staggerTotalMs(count: Int): Int = StaggerItem + (count - 1).coerceAtLeast(0) * StaggerStep

    /** 阻尼弹簧（轻微回弹）：对应 [Bounce] 档（约 0.34s，过冲 12.6%），用于卡片 / 浮层入场。 */
    fun springBouncy(): SpringSpec<Float> = spec(Bounce)

    /** 阻尼弹簧（不回弹、更利落）：对应 [QuickSettle] 档（约 0.16s），用于位移与展开。 */
    fun springSnappy(): SpringSpec<Float> = spec(QuickSettle)

    // —— 生长 / 错峰入场（统计柱状图、动作历史页、日历→训练页共享元素转场） ——

    /** 统计柱状图：单根柱子从底部长到顶的时长、相邻柱子的起步间隔、整张图的总时长上限（毫秒）。 */
    const val BarGrowItem = 420
    const val BarGrowStep = 45
    const val BarGrowMaxTotal = 750

    /** 动作历史页：折线从左往右生长的时长；卡片从下方上浮淡入的时长与相邻卡片间隔（毫秒）。 */
    const val HistoryLineGrow = 600
    const val HistoryCardItem = 220
    const val HistoryCardStagger = 50

    /** 日历→训练页：模板名飞行（弹簧临界阻尼、不晃不弹）与内容从上到下错峰入场的间隔/单项时长（毫秒）。 */
    const val SharedStaggerStep = 50
    const val SharedItemEnter = 220
    const val SharedContentExit = 140

    /** 共享元素变形：对应 [Settle] 档（临界阻尼、约 0.28s 收尾），无过冲、无弹跳。 */
    fun springSharedElement(): SpringSpec<Float> = spec(Settle)

    // —— 日历→训练页容器变换（Container Transform：源日期格/今日胶囊的表面展开到全屏） ——

    /**
     * 容器表面展开到全屏的时长（毫秒）；反向收回源容器的时长（毫秒）。
     * 表面画的是与根环境底逐像素一致的底图（不是源格填充色），所以不需要颜色交叉淡化，也不会闪色块。
     * 时长给足并配对称缓动（而不是前段就几乎跑完的减速曲线），保证「从源格矩形逐渐长大 / 收回」肉眼看得出来。
     */
    const val SharedContainer = 500
    const val SharedContainerPop = 450

    /** 容器铺满前的内容起步阈值：接近铺满（0..1）才触发内容错峰入场，避免卡片跑到尚未盖住的日历上。 */
    const val SharedContentStartAt = 0.96f

    /** 容器展开/收回的缓动：FastOutSlowIn（起步慢、中段加速、收尾减速），全程都看得到矩形在变。 */
    private val ContainerEase = CubicBezierEasing(0.4f, 0.0f, 0.2f, 1.0f)

    /** 容器表面变形：对称缓动、无过冲（全屏容器不能回弹，区别于标题的弹簧）。 */
    fun <T> tweenSharedContainer(): TweenSpec<T> =
        tween(SharedContainer, easing = ContainerEase)

    /** 容器反向收缩：同样用对称缓动收回源容器，返回过程中能清楚看到圆角面缩回日历格/胶囊。 */
    fun <T> tweenSharedContainerPop(): TweenSpec<T> =
        tween(SharedContainerPop, easing = ContainerEase)

    /** 减速缓动（M3 emphasized decelerate），用于生长类动效：起步快、收尾稳，无回弹。 */
    fun decelerate(fraction: Float): Float = EmphasizedDecelerate.transform(fraction.coerceIn(0f, 1f))

    fun <T> tweenFast(): TweenSpec<T> = tween(Fast)

    fun <T> tweenBase(): TweenSpec<T> = tween(Base)

    fun <T> tweenSlow(): TweenSpec<T> = tween(Slow)

    /** 休息倒计时圆环的每秒补间：线性 1000ms，让弧线连续走下去而不是一秒跳一格。 */
    fun <T> tweenTimerTick(): TweenSpec<T> = tween(TimerTick, easing = LinearEasing)

    // —— 页面切换过渡（FitNoteRoot 的 NavHost + 顶部五页方向推入），全部为一次性时间轴动画、无回弹 ——

    /**
     * 顶部五页互切：按点击方向整排轻推（旧页向左/右移出，新页从反侧滑入并轻微淡入）的时长（毫秒）。
     * 落在 300~400ms 区间内取 320ms。
     */
    const val PageTabSlide = 320

    /**
     * 顶部五页互切时 NavHost 过渡的占位时长（墙钟毫秒）：本身无视觉变化（淡入 0.99→1），
     * 只负责在整排轻推期间让 NavHost 保留旧页（滑出侧）继续组合，直到新页滑入结束。
     * 需 ≥ 首帧耗时 + PageTabSlide，留余量取 720ms。
     */
    const val PageTabHold = 720

    /** 沉浸页左右滑动：进入（新页从右盖上来）/ 返回（当前页向右滑出）的时长（毫秒）。 */
    const val PagePushIn = 280
    const val PagePopOut = 240

    /**
     * 进入沉浸页时 NavHost 过渡的占位时长（毫秒）：本身不产生任何视觉变化（淡入 0.99→1），
     * 只用来让 NavHost 在这段时间里继续保留旧页静止垫底。真正的整宽滑入由 ImmersivePage
     * 在新页首帧（含首次组合/绘制的卡顿）画完后才开始计时，因此占位需 ≥ 首帧耗时 + PagePushIn；
     * 同时返回要能“立刻”滑走：占位期内返回由 ImmersivePage 自绘向右滑出（旧页被占位保留在底下），
     * 所以占位要在滑入结束后再留一段窗口给“进入后马上返回”，现在设为 1200ms。
     * 该值按“墙钟毫秒”计；tween 会乘系统动画缩放，FitNoteRoot 使用时会除以系统 animator duration scale。
     */
    const val PagePushHold = 1200

    /** M3 emphasized 曲线：滑出用加速，滑入用减速。 */
    private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /**
     * 把“设计墙钟时长”换算成 tween 时长。Compose 的动画会把 tween 时长乘系统 animator duration scale
     * （本机常见 0.5×），直接写设计值在 0.5× 下只剩一半：切换过渡会闪一下、返回滑出 240ms 只剩 120ms
     * 看起来像直接消失。除回 scale 后，过渡在墙钟上恒等于设计时长。
     */
    private fun <T> pageTween(wallMs: Int, scale: Float, easing: Easing): TweenSpec<T> =
        tween((wallMs / scale.coerceIn(0.1f, 3f)).roundToInt(), easing = easing)

    fun <T> tweenPageTabSlide(animatorScale: Float = 1f, wallMs: Int = PageTabSlide): TweenSpec<T> =
        pageTween(wallMs, animatorScale, EmphasizedDecelerate)

    /**
     * 顶部五页轻推的墙钟（真实毫秒）缓动：FitNoteRoot 用逐帧 withFrameNanos 手写进度（便于随时折返、不重叠过渡），
     * 直接取同一条 EmphasizedDecelerate 曲线，保证观感与之前 tween 版本一致。
     */
    fun pageTabSlideEase(fraction: Float): Float =
        EmphasizedDecelerate.transform(fraction.coerceIn(0f, 1f))

    fun <T> tweenPagePushIn(animatorScale: Float = 1f): TweenSpec<T> = pageTween(PagePushIn, animatorScale, EmphasizedDecelerate)

    fun <T> tweenPagePopOut(animatorScale: Float = 1f, wallMs: Int = PagePopOut): TweenSpec<T> = pageTween(wallMs, animatorScale, EmphasizedAccelerate)
}

/**
 * 应用内是否允许播放动效。系统关闭动画（Animator duration scale = 0）时为 false：
 * 所有新动效直接落到终态，只保留状态变化，不做位移、缩放、淡入淡出。
 */
val LocalMotionEnabled = compositionLocalOf { true }

/**
 * 每秒节拍脉冲：当 [beat] 变化且 [active] 时，缩放 1 → [peak] → 1 一次。
 * 用在休息倒计时最后 5 秒的秒数脉冲上；读取返回值请放在 graphicsLayer / Canvas 等
 * 延迟读取的 lambda 里，避免逐帧重组。
 */
@Composable
fun rememberTickPulse(beat: Int, active: Boolean, peak: Float = 1.08f): State<Float> {
    val motion = LocalMotionEnabled.current
    val scale = remember { Animatable(1f) }
    var lastBeat by remember { mutableIntStateOf(Int.MIN_VALUE) }
    LaunchedEffect(beat, active, motion) {
        if (!active || !motion) {
            scale.snapTo(1f)
            lastBeat = Int.MIN_VALUE
            return@LaunchedEffect
        }
        if (beat != lastBeat) {
            lastBeat = beat
            scale.snapTo(1f)
            scale.animateTo(peak, Motion.tweenFast())
            scale.animateTo(1f, Motion.springBouncy())
        }
    }
    return scale.asState()
}

/**
 * 柔和强调进度：当 [active] 变为 true 时用 slow 档 tween 从 0 走到 1；变为 false 时复位。
 * 用在休息结束时的文字放大与圆环扩散上。
 */
@Composable
fun rememberFinishEmphasis(active: Boolean): State<Float> {
    val motion = LocalMotionEnabled.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(active, motion) {
        if (active && motion) {
            progress.snapTo(0f)
            progress.animateTo(1f, Motion.tweenSlow())
        } else if (!active) {
            progress.snapTo(0f)
        }
    }
    return progress.asState()
}

/**
 * 新组行的入场：高度从 0 展开 + 10dp 上移淡入，随后短暂高亮主色再回落。
 * 只在首次组合且 [animateIn] 为 true 时播放；关闭动效时直接是普通行。
 */
@Composable
fun AnimatedSetRow(
    animateIn: Boolean,
    highlightColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionEnabled.current
    val play = remember { animateIn && motion }
    val appear = remember { Animatable(if (play) 0f else 1f) }
    val flash = remember { Animatable(if (play) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (play) {
            launch { appear.animateTo(1f, Motion.springSnappy()) }
            delay(160)
            flash.animateTo(0f, Motion.tweenSlow())
        }
    }
    val density = LocalDensity.current
    val slidePx = with(density) { 10.dp.toPx() }
    val cornerPx = with(density) { 14.dp.toPx() }
    Box(
        modifier
            .graphicsLayer {
                val p = appear.value.coerceIn(0f, 1f)
                clip = true
                alpha = p
                translationY = (1f - p) * slidePx
            }
            .drawWithContent {
                drawContent()
                val f = flash.value
                if (f > 0.001f) {
                    drawRoundRect(
                        color = highlightColor.copy(alpha = 0.16f * f),
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )
                }
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val p = appear.value.coerceIn(0f, 1f)
                val h = (placeable.height * p).roundToInt().coerceAtLeast(0)
                layout(placeable.width, h) {
                    placeable.placeRelative(0, 0)
                }
            }
    ) { content() }
}

/**
 * 新动作卡的插入：淡入 + 16dp 上移，使用轻微回弹的阻尼弹簧。
 * 只在首次组合且 [animateIn] 为 true 时播放。
 */
@Composable
fun AnimatedCardEnter(
    animateIn: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionEnabled.current
    val play = remember { animateIn && motion }
    val appear = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (play) appear.animateTo(1f, Motion.springBouncy())
    }
    val density = LocalDensity.current
    val liftPx = with(density) { 16.dp.toPx() }
    Box(
        modifier.graphicsLayer {
            val p = appear.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * liftPx
        }
    ) { content() }
}

/**
 * 逐项展开 / 收起的状态（动作卡片展开时组数据逐行往下铺开，收起时逐行往上收起）。
 *
 * 用一个 0..1 的总进度驱动全部条目：第 i 项只在自己的时间窗 [start, start + StaggerItem] 内展开，
 * 相邻项按 [Motion.StaggerStep] 依次起步。展开按从上到下、收起按从下到上的顺序排时间窗，
 * 所以收起时最后一行先收、上面的行依次跟上。
 */
@Stable
class StaggerRevealState internal constructor(initialVisible: Boolean) {
    internal val progress = Animatable(if (initialVisible) 1f else 0f)

    /** 是否还需要保留内容（收起动画播完之前一直为 true）。 */
    var rendered: Boolean by mutableStateOf(initialVisible)
        internal set

    /** 收起方向：true 时最后一项先收、第一项最后收。 */
    internal var reverse: Boolean by mutableStateOf(false)

    /** 当前总进度下第 [index] 项（共 [count] 项）的展开比例 0..1。读取时机在 layout / graphicsLayer 里，不触发重组。 */
    fun fractionOf(index: Int, count: Int): Float {
        val order = if (reverse) count - 1 - index else index
        val total = Motion.staggerTotalMs(count)
        val start = order * Motion.StaggerStep
        return ((progress.value * total - start) / Motion.StaggerItem).coerceIn(0f, 1f)
    }
}

@Composable
fun rememberStaggerReveal(visible: Boolean, itemCount: Int): StaggerRevealState {
    val motion = LocalMotionEnabled.current
    val state = remember { StaggerRevealState(visible) }
    LaunchedEffect(visible, motion, itemCount) {
        if (!motion) {
            state.progress.snapTo(if (visible) 1f else 0f)
            state.rendered = visible
            return@LaunchedEffect
        }
        if (visible) {
            state.reverse = false
            state.rendered = true
            if (state.progress.value < 1f) {
                state.progress.animateTo(1f, tween(Motion.staggerTotalMs(itemCount), easing = LinearEasing))
            }
        } else if (state.rendered) {
            state.reverse = true
            state.progress.animateTo(0f, tween(Motion.staggerTotalMs(itemCount), easing = LinearEasing))
            state.rendered = false
        }
    }
    return state
}

/**
 * 逐项展开列表里的一个条目：高度按 [StaggerRevealState.fractionOf] 裁剪（展开时从顶部往下露出，
 * 收起时从底部往上卷回）+ 6dp 回位 + 淡入。条目间距用 [bottomGap] 放在条目内部，
 * 这样还没轮到展开的条目不会提前占位，也不会出现空隙。
 */
@Composable
fun StaggerRevealItem(
    state: StaggerRevealState,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    bottomGap: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionEnabled.current
    if (!motion) {
        Box(modifier.padding(bottom = bottomGap)) { content() }
        return
    }
    val slidePx = with(LocalDensity.current) { 6.dp.toPx() }
    Box(
        modifier
            .graphicsLayer {
                val t = state.fractionOf(index, count)
                clip = true
                alpha = (t * 1.5f).coerceIn(0f, 1f)
                translationY = -(1f - t) * slidePx
            }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val t = state.fractionOf(index, count)
                val h = if (t <= 0f) 0 else (placeable.height * t).roundToInt().coerceAtLeast(0)
                layout(placeable.width, h) {
                    placeable.placeRelative(0, 0)
                }
            }
    ) {
        Box(Modifier.padding(bottom = bottomGap)) { content() }
    }
}