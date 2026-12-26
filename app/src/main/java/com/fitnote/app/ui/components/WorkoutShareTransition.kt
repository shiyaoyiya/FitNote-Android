package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * 日历 → 训练页的「共享元素 + 错峰入场」转场状态。
 *
 * 流程：
 * 1. 日历里点到模板名（今日胶囊标题 / 日历格模板名小字 / 模板选择 Sheet 行）时先记下那段文字的屏幕位置、
 *    字号、颜色，[beginLaunch] 建立会话，然后立刻导航到 workout/{date}；
 * 2. FitNoteRoot 看到会话后抑制训练页的整页右滑，新页首帧把环境底设为透明、内容（顶栏、休息卡、动作卡）
 *    全部隐藏；训练页顶栏标题 Text 布局完成后通过 [ShareSession.reportTarget] 上报最终位置；
 * 3. 根布局同时做三段并行：面（容器变换 —— 源日期格/今日胶囊的圆角面从源位置展开到全屏、圆角收敛到 0；
 *    表面画的是与根环境底逐像素一致的底图，不带源格颜色，所以不闪色块。日历不做整页淡出，
 *    留在底下被容器逐步盖住，铺满阈值处同帧交接给训练页环境底）、
 *    点（飞行文字从源位置连续变形到顶栏标题位置，用临界阻尼弹簧收尾）、
 *    体（容器接近铺满后，页面框架与内容 —— 顶栏 → 休息卡 → 动作卡 → …，间隔 50ms —— 错峰上浮淡入）；
 *    变形期间转场全程屏蔽触摸，避免透明中的训练页截获点击。
 * 4. 返回时先让详情内容淡出，再反向把标题飞回日历里的源位置、铺满的容器表面收缩回源容器（逐步露出日历），
 *    动画结束才真正移除训练页。
 */
/** 反向返回时飞行文字的落点选择。 */
enum class ShareReturnTarget {
    /** 回到起飞时的原始文字位置（胶囊 / 日历格标签）。 */
    SOURCE,
    /** 模板 Sheet 入口：Sheet 已收起，落到日历今日胶囊的模板名。 */
    TODAY_PILL,
    /** 模板 Sheet 入口（非今天）：落到该日期日历格里的模板名小字。 */
    DATE_LABEL
}

/**
 * 容器变换的源容器：被点击的日期格 / 今日胶囊的外框与圆角。
 * 表面的内容固定画根环境底（与目的页底图逐像素一致），不带源格颜色，避免不同日期/胶囊出现不同颜色的色块闪烁；
 * 文字共享元素仍走 [ShareSource.bounds]。
 */
@Immutable
data class ShareContainer(
    /** 源容器在根坐标系的矩形（px）。 */
    val bounds: Rect,
    /** 起始圆角（px）：日期格 15dp、今日胶囊 29dp。 */
    val cornerPx: Float
)

@Immutable
data class ShareSource(
    val text: String,
    val bounds: Rect,
    val fontSizePx: Float,
    val color: Color,
    /** 容器变换的起点（日期格 / 今日胶囊）；模板 Sheet 入口等没有可用源容器时为 null，只做文字飞行。 */
    val container: ShareContainer? = null
)

/** 本次共享元素从日历的哪个入口起飞：决定飞行期间要隐藏哪一处日历原文，避免与飞行标题叠成两个名字。 */
enum class ShareOrigin {
    TODAY_PILL,
    DATE_CELL,
    SHEET
}

@Stable
class ShareSession internal constructor(
    val date: String,
    val titleText: String,
    source: ShareSource,
    /** 从模板选择 Sheet 起飞时，返回不飞回已关闭的 Sheet 旧位置，而是落到日历里当前显示同一模板名的文字上。 */
    val returnTarget: ShareReturnTarget = ShareReturnTarget.SOURCE,
    val origin: ShareOrigin = ShareOrigin.DATE_CELL
) {
    /** 飞行源/落点；反向返回时 Sheet 入口会切换成日历今日胶囊里当前显示的模板名位置。 */
    var source by mutableStateOf(source)
        internal set
    /** 0 = 在源位置（小字），1 = 落位到训练页顶栏标题。 */
    val progress = Animatable(0f)
    /** 容器变换（面）：0 = 源容器大小，1 = 铺满全屏。与文字飞行同帧启动，走无回弹减速曲线。 */
    val containerProgress = Animatable(0f)
    /** 训练页自己那份环境底的不透明度：进场 0→1（露出底下正在淡出的日历），返场 1→0。 */
    val backdropAlpha = Animatable(0f)

    var targetRect: Rect? by mutableStateOf(null)
        private set
    var targetFontPx: Float = 0f
        private set
    var forwardStarted: Boolean by mutableStateOf(false)
    internal var forwardJob: Job? = null
    /** 顶栏真实标题是否显示（飞行期间隐藏，落位同帧交接）。 */
    var titleLanded: Boolean by mutableStateOf(false)
    var forwardCompleted: Boolean = false
        internal set

    /** 训练页数据（当天模板快照）是否已就绪，决定错峰起点是否需要等一等。 */
    var anchorReady: Boolean by mutableStateOf(false)
    /** 进场错峰窗口是否还开着：页面首批组合出来的元素记 true，之后新增的元素（新动作卡等）直接终态。 */
    internal var entryOpen: Boolean = true
    var contentStarted: Boolean by mutableStateOf(false)
    /** 返回时详情内容先淡出。 */
    var contentExiting: Boolean by mutableStateOf(false)

    var reversing: Boolean by mutableStateOf(false)
    internal var reversedDone: Boolean by mutableStateOf(false)
    /** 反向期间交给 NavHost 的 popExit 占位用，避免当前页按原右滑动画立刻滑走。 */
    var reverseHold: Boolean by mutableStateOf(false)

    internal var screenClaimed = false
    /** 训练页真正从组合中移除（NavHost 退场动画结束）后置 true，清理会话必须等它，避免旧页重新露出闪一帧。 */
    var screenDisposed: Boolean by mutableStateOf(false)
        private set

    internal fun markScreenDisposed() {
        screenDisposed = true
    }

    val overlayVisible: Boolean
        get() = forwardStarted && targetRect != null && !reversedDone && (!titleLanded || reversing)

    /** 容器表面：只要会话已起飞且还没反向收完就保留组合；进度在绘制 lambda 里读，不触发重组。 */
    val containerVisible: Boolean
        get() = forwardStarted && !reversedDone

    /**
     * 飞行标题当前是否占据「今日训练胶囊」里的模板名位置（从胶囊起飞，或从 Sheet 选模板后落回胶囊）：
     * 是的话胶囊里的原文字要隐藏成透明，等标题落位同帧再恢复，避免原地还留着一个名字。
     */
    fun hidesTodayPillTitle(): Boolean {
        if (!overlayVisible) return false
        return origin == ShareOrigin.TODAY_PILL ||
            (origin == ShareOrigin.SHEET && returnTarget == ShareReturnTarget.TODAY_PILL)
    }

    /** 飞行标题当前是否占据某天日期格里的模板名小字（从该格起飞，或从 Sheet 选模板后落回该格）。 */
    fun hidesDayLabel(dateKey: String): Boolean {
        if (!overlayVisible || date != dateKey) return false
        return origin == ShareOrigin.DATE_CELL ||
            (origin == ShareOrigin.SHEET && returnTarget == ShareReturnTarget.DATE_LABEL)
    }

    fun reportTarget(rect: Rect, fontPx: Float) {
        // 落位后不再更新，保证反向飞行起点就是落位时的位置。
        if (forwardCompleted) return
        targetRect = rect
        if (fontPx > 0f) targetFontPx = fontPx
    }
}

@Stable
class WorkoutShareState {
    var session: ShareSession? by mutableStateOf(null)
        private set

    /** 日历页整页不透明度：1 正常，0 已淡出（飞行期间让出画面）。 */
    val calendarAlpha = Animatable(1f)

    /** 反向返回动画的宿主作用域：必须由根布局提供，训练页 pop 当帧被移除后动画仍要继续播完。 */
    internal var hostScope: CoroutineScope? = null
    private var reverseJob: Job? = null

    /** 日历今日胶囊与各日期格模板名小字最近一次上报的位置（用于 Sheet 入口返回时改落日历）。 */
    var calendarPillSource: ShareSource? = null
        private set
    private val calendarLabelSources = mutableMapOf<String, ShareSource>()

    /** 今日胶囊与各日期格的外框/圆角/填充：容器变换（面）的起点，Sheet 入口按日期锚定到这里。 */
    private var calendarPillContainer: ShareContainer? = null
    private val calendarCellContainers = mutableMapOf<String, ShareContainer>()

    /** 日历侧点击源文字时调用：登记本次共享元素转场，随后调用方直接 nav.navigate("workout/$date")。 */
    fun beginLaunch(
        date: String,
        titleText: String,
        source: ShareSource,
        returnTarget: ShareReturnTarget = ShareReturnTarget.SOURCE,
        origin: ShareOrigin = ShareOrigin.DATE_CELL
    ) {
        if (titleText.isBlank()) return
        // 反向返回还没播完时用户已经点了日历进入下一次训练：取消旧反向动画，避免它稍后把
        // calendarAlpha 又拉回 1f、与新一次前进转场打架。
        reverseJob?.cancel()
        reverseJob = null
        // 模板 Sheet 入口的 source 来自已收起的 Sheet 行，没有源容器：按返回落点锚定到日历里的格子/胶囊。
        session = ShareSession(date, titleText, source.withStoredContainer(returnTarget, date), returnTarget, origin)
    }

    /** 今日训练胶囊每次布局时上报自己显示的模板名位置。 */
    fun reportCalendarPillSource(source: ShareSource?) {
        calendarPillSource = source
        if (source != null) applyReverseTarget(source) { it.returnTarget == ShareReturnTarget.TODAY_PILL }
    }

    /** 今日训练胶囊每次布局时上报自己的外框/圆角/填充（容器变换起点）。 */
    fun reportCalendarPillContainer(container: ShareContainer?) {
        calendarPillContainer = container
    }

    /** 日历格里的模板名小字每次布局时上报自己的位置。 */
    fun reportCalendarLabelSource(date: String, source: ShareSource) {
        calendarLabelSources[date] = source
        applyReverseTarget(source) { it.returnTarget == ShareReturnTarget.DATE_LABEL && it.date == date }
    }

    /** 日历格每次布局时上报自己的外框/圆角/填充（容器变换起点）。 */
    fun reportCalendarCellContainer(date: String, container: ShareContainer) {
        calendarCellContainers[date] = container
    }

    /** 给缺少源容器的 [source] 按落点补上日历侧最近上报的容器（胶囊或日期格）。 */
    private fun ShareSource.withStoredContainer(target: ShareReturnTarget, date: String): ShareSource {
        if (container != null) return this
        val stored = when (target) {
            ShareReturnTarget.TODAY_PILL -> calendarPillContainer
            ShareReturnTarget.DATE_LABEL -> calendarCellContainers[date]
            ShareReturnTarget.SOURCE -> null
        }
        return if (stored != null) copy(container = stored) else this
    }

    private inline fun applyReverseTarget(source: ShareSource, matches: (ShareSession) -> Boolean) {
        val s = session ?: return
        if (s.reversing && matches(s) && source.text == s.titleText) {
            val merged = source.withStoredContainer(s.returnTarget, s.date)
            // 新上报的 source 自身没带容器时，保留起飞时记下的源容器，保证反向收缩落回原格。
            s.source = if (merged.container == null) merged.copy(container = s.source.container) else merged
        }
    }

    /** 训练页首次组合时认领会话（只认领一次）；普通入口返回 null。 */
    fun claimForWorkout(date: String): ShareSession? {
        val s = session ?: return null
        if (s.date != date || s.screenClaimed) return null
        s.screenClaimed = true
        return s
    }

    /** 这次 push 是否是共享元素转场（是的话训练页不做整页右滑，交给飞行文字 + 内容错峰）。 */
    fun shouldSuppressPushSlide(route: String?): Boolean {
        val s = session ?: return false
        return route == "workout/{date}" && !s.screenClaimed
    }

    internal suspend fun clear(s: ShareSession) {
        if (session !== s) return
        reverseJob?.cancel()
        reverseJob = null
        session = null
        s.reverseHold = false
        calendarAlpha.snapTo(1f)
    }

    /** 写入当天模板快照失败/超时：结束会话，训练页回退到正常的「选择模板」状态。 */
    suspend fun abort(s: ShareSession) {
        if (session !== s) return
        reverseJob?.cancel()
        reverseJob = null
        session = null
        s.reverseHold = false
        s.titleLanded = true
        calendarAlpha.snapTo(1f)
    }

    /**
     * 返回：详情内容先淡出 → 弹出训练页（NavHost 用占位保留住训练页，由本状态把它隐藏）→
     * 标题从顶栏反向飞回日历源位置，同时日历淡入、训练页环境底淡出。动画播完后会话保持
     * 「全部隐藏」的终态，直到训练页被 NavHost 真正移除后由 FitNoteRoot 清理。
     */
    fun startReverse(s: ShareSession, scope: CoroutineScope, pop: () -> Unit) {
        if (s.reversing || s.reversedDone) return
        s.reversing = true
        s.reverseHold = true
        s.forwardJob?.cancel()
        when (s.returnTarget) {
            ShareReturnTarget.TODAY_PILL ->
                calendarPillSource?.takeIf { it.text == s.titleText }?.let { src ->
                    s.source = src.withStoredContainer(s.returnTarget, s.date).let { m ->
                        if (m.container == null) m.copy(container = s.source.container) else m
                    }
                }
            ShareReturnTarget.DATE_LABEL ->
                calendarLabelSources[s.date]?.takeIf { it.text == s.titleText }?.let { src ->
                    s.source = src.withStoredContainer(s.returnTarget, s.date).let { m ->
                        if (m.container == null) m.copy(container = s.source.container) else m
                    }
                }
            ShareReturnTarget.SOURCE -> Unit
        }
        reverseJob = (hostScope ?: scope).launch {
            if (s.contentStarted) {
                s.contentExiting = true
                delay((Motion.SharedContentExit + 16).toLong())
            }
            s.titleLanded = false
            pop()
            // 等日历在底下重新组合出首帧，再一起做返回飞行、容器收回与环境底交接。
            withFrameNanos { }
            // 弹出后训练页环境底已随页面移除；容器此时仍铺满全屏（画的是同一张环境底，视觉不变），
            // 直接把日历置为可见（被容器盖住看不到），随后容器收缩逐步露出日历。
            calendarAlpha.snapTo(1f)
            launch { s.backdropAlpha.animateTo(0f, tween(Motion.SharedContentExit)) }
            val containerJob = launch { s.containerProgress.animateTo(0f, Motion.tweenSharedContainerPop()) }
            s.progress.animateTo(0f, Motion.springSharedElement())
            // 必须等容器收回真正播完再标记 reversedDone：标题弹簧（约 380ms）比容器收回（450ms）先结束，
            // 只等弹簧会让容器在半途被移除、日历源文字提前露出来，和仍在落位的标题叠成两个名字；
            // 等齐后容器消失、飞行标题隐藏、日历原文恢复在同一帧交接。
            containerJob.join()
            s.reversedDone = true
            s.reverseHold = false
        }
    }
}

val LocalWorkoutShare = compositionLocalOf<WorkoutShareState?> { null }

/**
 * 训练页里参与转场错峰的元素包装：进场时透明 0→1 + 从下方 16dp 上浮，按 [staggerIndex] 每 50ms 错开；
 * 返回时随 [ShareSession.contentExiting] 快速淡出。不在共享元素会话里时直接原样渲染。
 */
@Composable
fun ShareStaggerItem(
    staggerIndex: Int,
    modifier: Modifier = Modifier,
    /** 页面框架类元素（顶栏）：起飞同帧直接显示，不再从透明弹簧淡入，避免飞行文字下面先空一帧背景。 */
    instant: Boolean = false,
    content: @Composable () -> Unit
) {
    val share = LocalWorkoutShare.current
    val session = share?.session
    val motion = LocalMotionEnabled.current
    if (share == null || session == null) {
        Box(modifier) { content() }
        return
    }
    // 本元素首次组合时决定是否参与进场错峰：会话首批内容参与；之后新增的元素（如训练中途加动作卡）不参与。
    val participate = remember { session.entryOpen && !session.reversing && !session.reversedDone && motion }
    val appear = remember { Animatable(if (participate && !instant) 0f else 1f) }
    val exiting = session.contentExiting
    LaunchedEffect(exiting, motion) {
        if (!instant) return@LaunchedEffect
        if (!motion) {
            appear.snapTo(if (exiting) 0f else 1f)
        } else if (exiting && participate) {
            appear.animateTo(0f, tween(Motion.SharedContentExit))
        }
    }
    LaunchedEffect(session.contentStarted, exiting, motion) {
        if (instant) return@LaunchedEffect
        if (!motion) {
            appear.snapTo(if (exiting) 0f else 1f)
            return@LaunchedEffect
        }
        if (exiting) {
            appear.animateTo(0f, tween(Motion.SharedContentExit))
        } else if (participate && session.contentStarted) {
            if (staggerIndex > 0) delay(staggerIndex * Motion.SharedStaggerStep.toLong())
            appear.animateTo(1f, Motion.springSnappy())
        }
    }
    val liftPx = with(LocalDensity.current) { 16.dp.toPx() }
    Box(
        modifier.graphicsLayer {
            val p = when {
                !participate -> 1f
                instant -> if (session.contentStarted) appear.value.coerceIn(0f, 1f) else 0f
                else -> appear.value.coerceIn(0f, 1f)
            }
            alpha = p
            translationY = (1f - p) * liftPx
        }
    ) { content() }
}

/**
 * 根布局最上层的飞行文字：用目标标题样式排一次版，再整体按进度缩放 + 位移到源/目标中心之间，
 * 颜色由源色交叉淡到目标色。整体略带向上拱的弧线，读起来是「往上飘过去」而不是生硬直线平移。
 */
@Composable
fun WorkoutShareOverlay(
    session: ShareSession,
    targetStyle: TextStyle,
    targetColor: Color,
    modifier: Modifier = Modifier
) {
    val src = session.source
    val target = session.targetRect ?: return
    val density = LocalDensity.current
    val arcPx = with(density) { 10.dp.toPx() }
    val ratio = (src.fontSizePx / session.targetFontPx.coerceAtLeast(1f)).coerceIn(0.2f, 1.5f)
    val sx = src.bounds.center.x
    val sy = src.bounds.center.y
    val tx = target.center.x
    val ty = target.center.y
    Box(modifier) {
        Box(
            Modifier.align(Alignment.TopStart).graphicsLayer {
                val t = session.progress.value.coerceIn(0f, 1f)
                val cx = sx + (tx - sx) * t
                val cy = sy + (ty - sy) * t - sin(PI.toFloat() * t) * arcPx
                val sc = ratio + (1f - ratio) * t
                transformOrigin = TransformOrigin.Center
                scaleX = sc
                scaleY = sc
                translationX = cx - size.width / 2f
                translationY = cy - size.height / 2f
            }
        ) {
            // 源胶囊被收起的同一帧就改用目标墨色：源文字是蓝底白字，底下蓝色胶囊一消失，
            // 白字在浅色环境底上几乎看不见，飞行起点会像「标题没出现」。
            Text(
                session.titleText,
                style = targetStyle,
                fontWeight = FontWeight.Bold,
                color = targetColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}