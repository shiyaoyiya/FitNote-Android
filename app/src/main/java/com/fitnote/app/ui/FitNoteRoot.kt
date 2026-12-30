package com.fitnote.app.ui

import com.fitnote.app.ui.components.ContainerProgressHandle
import com.fitnote.app.ui.components.ContainerTransitionState
import com.fitnote.app.ui.components.LocalContainerTransitionState
import com.fitnote.app.ui.components.GlassAlert
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.DialogNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountConnectionScreen
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.AccountViewModel
import com.fitnote.app.account.SessionState
import com.fitnote.app.community.TemplateSharingRoute
import com.fitnote.app.feedback.FeedbackRoute
import com.fitnote.app.feedback.FeedbackViewModel
import com.fitnote.app.notifications.NotificationInboxRoute
import com.fitnote.app.notifications.NotificationTarget
import com.fitnote.app.notifications.NotificationViewModel
import com.fitnote.app.reminders.ReminderViewModel
import com.fitnote.app.reminders.TrainingReminderScreen
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.VisualPreferences
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassDialogHost
import com.fitnote.app.ui.components.GlassDialogHostState
import com.fitnote.app.ui.components.GlassBubbleDialog
import com.fitnote.app.ui.components.GlassBubbleDialogHost
import com.fitnote.app.ui.components.GlassMorphDialogHost
import com.fitnote.app.ui.components.GlassMorphDialogHostState
import com.fitnote.app.ui.components.GlassMenuOverlayHost
import com.fitnote.app.ui.components.GlassSheetHost
import com.fitnote.app.ui.components.LocalWorkoutShare
import com.fitnote.app.ui.components.ShareSession
import com.fitnote.app.ui.components.WorkoutShareOverlay
import com.fitnote.app.ui.components.WorkoutShareState
import com.fitnote.app.ui.components.GlassTabBarInset
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassDialogHost
import com.fitnote.app.ui.components.LocalGlassBubbleDialog
import com.fitnote.app.ui.components.LocalGlassMorphDialog
import com.fitnote.app.ui.components.LocalGlassMenuOverlay
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LiquidBottomBar
import ui.feice.mochi.navigation.mochiGuideAnchor
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.rememberGlassDialogHostState
import com.fitnote.app.ui.components.rememberGlassBubbleDialogHostState
import com.fitnote.app.ui.components.rememberGlassMorphDialogHostState
import com.fitnote.app.ui.components.rememberGlassMenuOverlayState
import com.fitnote.app.ui.components.rememberGlassSheetHostState
import com.fitnote.app.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private val tabs = listOf(
    "calendar" to "日历",
    "templates" to "模板",
    "actions" to "动作",
    "stats" to "统计",
    "profile" to "备份"
)

private val tabIcons = mapOf(
    "calendar" to R.drawable.ic_tab_calendar,
    "templates" to R.drawable.ic_tab_template,
    "actions" to R.drawable.ic_tab_action,
    "stats" to R.drawable.ic_tab_stats,
    "profile" to R.drawable.ic_tab_backup
)
/** Stable instance so FitNoteRoot's per-navigation recomposition doesn't hand LiquidBottomBar a new list. */
private val liquidTabs = tabs.map { (target, label) -> LiquidTab(target, label, tabIcons[target]) }
private val topLevelRoutes = tabs.mapTo(mutableSetOf()) { it.first }

/** 预测性返回松手后缩卡要飞回的来源位置（根坐标矩形 + 视觉圆角像素）。 */
private data class PredictiveReturnOrigin(val bounds: Rect, val cornerPx: Float)

/**
 * 抓一帧整个窗口画面（含当前预测性返回的缩小预览卡），裁剪后当作静态卡片图飞回来源位置。
 * 用静态图做缩卡动画，避免每帧重新绘制/重度缩放整张训练页或模板详情页导致掉帧。
 */
private suspend fun captureWindowBitmapForPredictive(context: android.content.Context): android.graphics.Bitmap? {
    val activity = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }
        .filterIsInstance<android.app.Activity>().firstOrNull() ?: return null
    val window = activity.window ?: return null
    val decor = window.decorView
    val w = decor.width
    val h = decor.height
    if (w <= 0 || h <= 0) return null
    val bitmap = try {
        android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        return null
    }
    return suspendCancellableCoroutine { cont ->
        try {
            android.view.PixelCopy.request(
                window,
                bitmap,
                { result ->
                    if (result == android.view.PixelCopy.SUCCESS) {
                        if (cont.isActive) cont.resume(bitmap) else bitmap.recycle()
                    } else {
                        bitmap.recycle()
                        if (cont.isActive) cont.resume(null)
                    }
                },
                android.os.Handler(android.os.Looper.getMainLooper())
            )
        } catch (_: Throwable) {
            bitmap.recycle()
            if (cont.isActive) cont.resume(null)
        }
    }
}

/**
 * 非等比缩放图层专用的圆角形状：图层局部坐标用 (rx, ry) 椭圆角，
 * 经 scaleX/scaleY 变换后视觉上是均匀的圆角，不会因为卡片被压扁而把角拉尖或拉扁。
 */
private class PredictiveCloseShape(private val rx: Float, private val ry: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        density: androidx.compose.ui.unit.Density
    ): androidx.compose.ui.graphics.Outline {
        val x = rx.coerceIn(0f, size.width / 2f)
        val y = ry.coerceIn(0f, size.height / 2f)
        val corner = CornerRadius(x, y)
        return androidx.compose.ui.graphics.Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = corner,
                topRight = corner,
                bottomRight = corner,
                bottomLeft = corner
            )
        )
    }
}

private fun NavDestination.isTopLevelRoute(): Boolean = route in topLevelRoutes

/**
 * 顶部五页之间的切换请求。底栏点击、顶栏标题回日历、页面里跳去另一个顶部标签都必须走这里，
 * 由 FitNoteRoot 统一播放蒙层淡变后再换页；直接 nav.navigate 到另一个顶部页会变成硬切。
 */
internal val LocalTopLevelSwitch = androidx.compose.runtime.compositionLocalOf<(String) -> Unit> { {} }

/** 一次「进入沉浸页」的整宽滑入：offset 1f = 整页在屏幕右侧外，0f = 落位。 */
internal class PagePushSlide {
    val offset = Animatable(1f)
    internal var offeredAt = 0L
}

/**
 * 把「即将有新沉浸页被 push 进来」这件事从导航回调（navigate 当帧、重组之前）交给新页的 ImmersivePage。
 * 新页首次组合时 claim 一次；旧页已经组合过不会重复 claim，所以只有新页会滑入。
 */
internal class PagePushSlideHost {
    /** 这些是纯字段（不是快照状态），只在 FitNoteRoot 重组体里同步，不会触发额外重组。 */
    var lastIds: List<String> = emptyList()
    private var pending: PagePushSlide? = null
    /** 最近一次被新页领取的滑入：占位窗口内“立即返回”时要让这页沿原路向右滑回。 */
    var active: PagePushSlide? = null
    /** 每次成功领取自增的序号（纯字段）：供保活的顶部页判断“新沉浸页是否已开始滑入”。 */
    var claimSeq: Long = 0L
    /** 当前仍处于 NavHost 组合里的沉浸页数量：预测性返回要等旧子页真正被移除后再恢复实时层。 */
    var immersiveComposed by mutableIntStateOf(0)
    /** 预测性返回落定出栈瞬间：立刻卸载所有沉浸页内容，旧页哪怕还留在 NavHost 过渡里也画不出、点不到。 */
    var suppressContent by mutableStateOf(false)

    fun syncStack(ids: List<String>, topRoute: String?, motion: Boolean, suppressSlide: Boolean = false): Boolean {
        if (ids == lastIds) return false
        val previous = lastIds
        lastIds = ids
        // 之前已有页面、且新的栈顶是之前没出现过的沉浸页 → 一次前向进入（push）
        val newPush = previous.isNotEmpty() && topRoute != null && topRoute !in topLevelRoutes &&
            ids.lastOrNull()?.let { it !in previous } == true
        // suppressSlide：日历→训练页的共享元素转场，不做整页右滑（由标题飞行 + 内容错峰接管）。
        val slideable = newPush && motion && !suppressSlide
        if (slideable) offer()
        return slideable
    }

    fun offer() {
        pending = PagePushSlide().also { it.offeredAt = android.os.SystemClock.uptimeMillis() }
    }

    /** 只在该导航后紧接着的重组里有效（300ms 内）；过期视为没对上，退回普通出现。 */
    fun claim(): PagePushSlide? {
        val slide = pending ?: return null
        pending = null
        val valid = slide.takeIf { android.os.SystemClock.uptimeMillis() - it.offeredAt <= 300L }
        if (valid != null) {
            active = valid
            claimSeq += 1L
        }
        return valid
    }
}

internal val LocalPagePushSlide = androidx.compose.runtime.compositionLocalOf<PagePushSlideHost?> { null }

/**
 * 顶部五页互切：整排按点击方向轻推（旧页向点击方向移出，新页从反侧滑入并轻微淡入）。
 * progress 0→1；from 页偏移 -dir*p，to 页偏移 dir*(1-p)，两页等宽首尾相接像一列横排，
 * 接缝随 p 扫过屏幕。所有字段都只在 graphicsLayer 延迟读取里消费，逐帧只重绘不重组。
 */
internal class TopTabSlide {
    /** 0→1；由 FitNoteRoot 逐帧写入（可随时反向折返）。 */
    var progress by mutableFloatStateOf(1f)
    var from by mutableStateOf<String?>(null)
    var to by mutableStateOf<String?>(null)
    /** +1：目标页在当前页右侧（整排向左推）；-1：目标在左侧（整排向右推）。 */
    var dir by mutableIntStateOf(1)
    var active by mutableStateOf(false)
    /**
     * 当前导航实际的顶部页。用于“非动画期间”兜底：NavHost 的占位过渡会继续保留旧页一段时间，
     * 若旧页此时 alpha 仍为 1 且 offset 归零，就会整屏盖在新页上面（表现为页面没切/闪屏）。
     * 因此静止时只让 currentRoute 这一页可见，其余残留页一律透明。
     */
    var currentRoute by mutableStateOf<String?>(null)
    /** 当前实际处于组合中的顶部页计数：导航路由 state 会先于页面真正完成组合，逐帧动画必须等页面画出来。 */
    val composedRoutes = mutableStateMapOf<String, Int>()

    fun isComposed(route: String): Boolean = (composedRoutes[route] ?: 0) > 0

    /** 整个页面外壳（含不透明环境光底）是否应该参与绘制：非参与页连底色一起隐藏，避免残留页盖住新页。 */
    fun layerVisibleFor(route: String): Float {
        if (!active) {
            val cur = currentRoute
            return if (cur == null || cur == route) 1f else 0f
        }
        return if (route == from || route == to) 1f else 0f
    }

    fun offsetFraction(route: String): Float {
        if (!active) return 0f
        val p = progress
        return when (route) {
            from -> -dir * p
            to -> dir * (1f - p)
            else -> 0f
        }
    }

    fun alphaFor(route: String): Float {
        if (!active) {
            val cur = currentRoute
            return if (cur == null || cur == route) 1f else 0f
        }
        val p = progress.coerceIn(0f, 1f)
        // 新页内容从全透明淡入（平滑曲线，整个轻推过程都看得见“浮现”），旧页内容同步明显淡出。
        // 不在本次 from/to 里的页面（快速连点时 NavHost 过渡可能还残留的旧页）必须隐藏，
        // 否则会以 alpha=1、offset=0 整屏盖在最上层 —— 这正是快速连点“闪屏”的根源。
        return when (route) {
            to -> {
                p * p * (3f - 2f * p)
            }
            from -> {
                1f - 0.55f * (p * p * (3f - 2f * p))
            }
            else -> 0f
        }
    }
}

/**
 * 顶部五页的公共外壳：环境光底由根容器统一绘制一份（滑页期间不再让两页各画一遍整屏渐变点阵），
 * 这里只挂整排轻推的位移与淡入，并裁剪掉屏幕外的长列表内容，避免滑入时把不可见区域也光栅化。
 */
@Composable
private fun TopTabPage(
    dark: Boolean,
    route: String,
    slide: TopTabSlide,
    prewarmSignal: TopTabPrewarmSignal? = null,
    extraAlpha: (() -> Float)? = null,
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.DisposableEffect(route) {
        slide.composedRoutes[route] = (slide.composedRoutes[route] ?: 0) + 1
        onDispose {
            val left = (slide.composedRoutes[route] ?: 1) - 1
            if (left <= 0) slide.composedRoutes.remove(route) else slide.composedRoutes[route] = left
        }
    }
    // 位移/可见性用绘制阶段变换实现，而不是给整页常驻 graphicsLayer：
    // - 静止时偏移为 0，直接绘制内容，页面不再常驻一个整屏 RenderNode 离屏层（滚动列表时少一层合成）；
    // - 轻推期间内容层临时挂 graphicsLayer 做 alpha 合成（由 RenderThread 处理，不再每帧对整页 saveLayer）；
    //   动画结束立刻撤掉，静止与滚动仍保持原来的无层直绘。
    Box(
        Modifier
            .fillMaxSize()
            // 切页平移只改绘制坐标；长列表（模板/备份）若不加视口裁剪，会把屏幕外的条目也一起画出来。
            .clipToBounds()
            // 保活后隐藏页仍在组合树里：把非参与页挪到屏幕外，命中测试就找不到它的按钮/列表，
            // 否则排在后组合的隐藏页会挡住当前可见页的点击。读取放在布局阶段，只触发放置更新不触发重组。
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                layout(placeable.width, placeable.height) {
                    if (slide.layerVisibleFor(route) > 0f) placeable.place(0, 0)
                    else placeable.place(-placeable.width * 4 - 64, 0)
                }
            }
            .drawWithContent {
                if (slide.layerVisibleFor(route) <= 0f) return@drawWithContent
                val tx = slide.offsetFraction(route) * size.width
                val scope = this
                if (tx == 0f) drawContent() else translate(left = tx, top = 0f) { scope.drawContent() }
            }
    ) {
        // 环境光底已由根容器铺好（整屏静态一份）；淡入淡出只作用于页面内容层，滑页背景不再重复绘制。
        TopTabContentAlphaLayer(route, slide, extraAlpha) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalTopTabSlide provides slide,
                LocalTopTabRoute provides route,
                LocalTopTabPrewarmSignal provides (prewarmSignal ?: InactiveTopTabPrewarmSignal)
            ) {
                content()
            }
        }
    }
}

/**
 * 顶页内容层的淡入淡出：
 * - 切页轻推期间（本页是 from/to）：只用临时 graphicsLayer.alpha 交给 RenderThread 合成，
 *   避免每帧整屏 canvas.saveLayer 的离屏录制开销；内容组合结构不变，不会因为切换分支而重建页面。
 * - 非轻推期间（含共享元素转场 extraAlpha）：去掉 graphicsLayer，alpha<1 时退回 drawWithContent + saveLayer，
 *   alpha=1 直接绘制，不常驻离屏层。
 */
@Composable
private fun TopTabContentAlphaLayer(
    route: String,
    slide: TopTabSlide,
    extraAlpha: (() -> Float)?,
    content: @Composable () -> Unit
) {
    val sliding = slide.active && (slide.from == route || slide.to == route)
    val contentAlphaPaint = androidx.compose.runtime.remember { androidx.compose.ui.graphics.Paint() }
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (sliding) {
                    Modifier.graphicsLayer {
                        alpha = (slide.alphaFor(route) * (extraAlpha?.invoke() ?: 1f)).coerceIn(0f, 1f)
                    }
                } else {
                    Modifier.drawWithContent {
                        // extraAlpha：日历→训练页共享元素飞行时让日历整页淡出/淡入（读取在延迟 lambda 里，不触发重组）。
                        val a = (slide.alphaFor(route) * (extraAlpha?.invoke() ?: 1f)).coerceIn(0f, 1f)
                        if (a >= 0.999f) {
                            drawContent()
                        } else if (a > 0f) {
                            contentAlphaPaint.alpha = a
                            drawContext.canvas.saveLayer(
                                androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                                contentAlphaPaint
                            )
                            drawContent()
                            drawContext.canvas.restore()
                        }
                    }
                }
            )
    ) {
        content()
    }
}

/**
 * 顶部五页常驻宿主：从 NavHost 搬出来后不再随切页销毁/重组，切回来直接复用已有组合、滚动位置和页面状态。
 * - 访问过的页面常驻保活；首屏稳定后会在后台预组合模板与动作，首次进入这两页不再承担整页首次组合长帧；
 * - 隐藏页由 TopTabPage 在布局阶段挪到屏幕外并停止绘制；进入沉浸页后、新页完全盖住前继续垫在底下，
 *   盖住后整块停止绘制、也不再接收触摸（可由下方 NavHost 的空白区域穿透保护）。
 */
@Composable
private fun TopTabPagesHost(
    dark: Boolean,
    route: String,
    visited: List<String>,
    tabSlide: TopTabSlide,
    pageHeader: (String) -> @Composable () -> Unit,
    vm: FitNoteViewModel,
    nav: NavController,
    accountVm: AccountViewModel,
    accountState: AccountUiState,
    backupTabRequest: Int,
    onRequestedTabConsumed: () -> Unit,
    workoutShare: WorkoutShareState,
    covered: Boolean,
    predictiveReveal: () -> Float = { 0f },
    /** 容器子页返回出栈后、返回封面接管前的两帧：冻结来源快照已铺在底层，顶部页不能再盖在它上面画。 */
    underlaySnapshotShown: Boolean = false
) {
    // 首屏稳定后把两个轻量本地顶部页依次在后台预组合（隐藏页只测量/组合、不绘制，不预热 Shader）：
    // 首次点进模板/动作时不再承担整页首次组合与布局的长帧。
    // - 统计页预组合会提前拉起热力图/基线重计算，实测首次切统计的卡顿点其实是滑到位后 420ms 的隐藏子页组合，
    //   收益不明显且会在待机时制造 47ms 长帧，故不预组合；
    // - 备份页不预组合：它组合时会启动本地扫描、云端账号同步与自动备份提示，提前挂载会改变这些副作用的触发时机。
    // - 预组合页的入场闸门初始关闭；首次真正切进去时 ReplayStaggerOnTabEnter 会把初始 false 当作起点，
    //   随后 entering=true 正常触发重播，因此不会丢掉首次进入的错峰入场。
    val prewarmedTabs = remember { mutableStateListOf<String>() }
    val prewarmSignals = remember { mutableStateMapOf<String, TopTabPrewarmSignal>() }
    val liveRoute by rememberUpdatedState(route)
    val liveCovered by rememberUpdatedState(covered)
    LaunchedEffect(Unit, tabSlide) {
        delay(550)
        for (target in listOf("templates", "actions")) {
            if (target in visited || target in prewarmedTabs) continue
            // 滑页、沉浸页或刚切页时先让路；等当前页静止一小段时间再预组合，避免把首次组合塞进用户操作帧。
            snapshotFlow { !tabSlide.active && liveRoute in topLevelRoutes && !liveCovered }.first { it }
            delay(260)
            if (tabSlide.active || liveRoute !in topLevelRoutes || liveCovered) continue
            if (target !in visited && target !in prewarmedTabs) {
                // 普通属性信号：不进入快照状态，页面首次预组合时读到 true 后自行把重活分帧完成，
                // 完成后原地置 false，不会在用户点进页时触发整页重组。
                prewarmSignals[target] = TopTabPrewarmSignal().apply { active = true }
                prewarmedTabs.add(target)
                withFrameNanos { }
                delay(240)
            }
        }
    }
    val pages = buildList {
        addAll(visited)
        for (r in prewarmedTabs) if (r !in this) add(r)
        if (route in topLevelRoutes && route !in this) add(route)
    }
    // 沉浸页在上面时，下方常驻页不参与命中测试（否则点在沉浸页空白处会穿透点到隐藏的顶部页按钮）。
    val blockInput = route !in topLevelRoutes
    CompositionLocalProvider(LocalBottomContentInset provides GlassTabBarInset) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (blockInput) Modifier.pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    } else Modifier
                )
                .drawWithContent {
                    // 预测性返回预览期间只有训练页要把顶部日历露出来垫在缩小的卡片后面；
                    // 容器变换子页已有来源页位图快照垫底，日历再画就会和来源页叠在一起。
                    if (covered && (route != "workout/{date}" || predictiveReveal() <= 0.001f || underlaySnapshotShown) &&
                        (route !in topLevelRoutes || underlaySnapshotShown)) return@drawWithContent
                    drawContent()
                }
        ) {
            for (r in pages) {
                androidx.compose.runtime.key(r) {
                    TopTabPage(
                        dark,
                        r,
                        tabSlide,
                        prewarmSignal = prewarmSignals[r],
                        extraAlpha = if (r == "calendar") {
                            { maxOf(workoutShare.calendarAlpha.value, predictiveReveal()) }
                        } else null
                    ) {
                        when (r) {
                            "calendar" -> CalendarScreen(vm, nav, header = pageHeader("calendar"))
                            "templates" -> TemplateCenterScreen(vm, nav, accountState, header = pageHeader("templates"))
                            "actions" -> ActionsScreen(vm, nav, header = pageHeader("actions"))
                            "stats" -> StatsScreen(vm, nav, header = pageHeader("stats"))
                            "profile" -> BackupScreen(
                                vm, nav, accountVm, accountState, header = pageHeader("profile"),
                                requestedTab = backupTabRequest.takeIf { it >= 0 },
                                onRequestedTabConsumed = onRequestedTabConsumed
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 顶部页在 NavHost 里的透明占位：只负责路由与 NavHost 的过渡占位时序，页面本体由 TopTabPagesHost 常驻绘制。 */
@Composable
private fun TopTabPlaceholder() {
    Box(Modifier.fillMaxSize())
}

/** 顶部页外壳把自己所在的轻推状态/路由提供给页面内容，页面可据此判断“自己真正可见”的时机（如统计柱状图入场）。 */
internal val LocalTopTabSlide = androidx.compose.runtime.compositionLocalOf<TopTabSlide?> { null }
internal val LocalTopTabRoute = androidx.compose.runtime.compositionLocalOf<String?> { null }

/**
 * 首屏后台预组合提示：非快照普通属性，页面首次组合时读取；页面把自身重活拆到多帧完成，
 * 完成后自行把 active 置 false。不放进快照状态，避免预组合结束或用户点进页面时额外触发重组。
 */
internal class TopTabPrewarmSignal {
    @Volatile
    var active: Boolean = false
}

private val InactiveTopTabPrewarmSignal = TopTabPrewarmSignal()
internal val LocalTopTabPrewarmSignal =
    androidx.compose.runtime.compositionLocalOf { InactiveTopTabPrewarmSignal }

/**
 * 视为“切页已落位”的进度阈值：EmphasizedDecelerate 尾部收敛很慢，
 * 进度到 0.97 时页面只剩约 12dp 位移，正在收尾减速，但离 active=false 还有约 120ms。
 * 若等到 active=false 才开始，页面缓动尾段内容区会空一截，看起来像切换完空白一下。
 * 错峰入场与统计柱状图在到达该阈值（滑入后段、即将到位）启动，入场首段正好与缓动收尾衔接。
 */
internal const val TopTabLandedProgress = 0.97f

/** FitNoteRoot 读到的系统动画缩放（animator duration scale），供 ImmersivePage 换算自绘滑入时长。 */
private val LocalPageAnimatorScale = androidx.compose.runtime.compositionLocalOf { 1f }

/**
 * 返回请求闸门：进入沉浸页时 NavHost 的“保留旧页占位”过渡（PagePushHold，墙钟 1200ms）进行期间，
 * 如果用户按返回，NavHost 会把进行中的进入过渡反向回卷并直接跳到目标页（不走 popExit 滑出，
 * 看上去就是“详情页突然没了”）。这里在占位窗口内接管返回：
 * - 正常情况：立刻让当前页沿原路向右滑出（旧页此时仍被占位保留在底下，能真实露出），滑完再真正出栈 —— 返回即时、无等待；
 * - 只有离占位结束太近（滑不完旧页就会被 NavHost 释放）时才退化为暂存，等占位结束再走常规弹栈滑出。
 */
internal class FitNoteNavHostController(context: android.content.Context) : NavHostController(context) {
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var popLockedUntil = 0L
    private var pendingPop = false
    /** 占位窗口内的返回交给 FitNoteRoot 立即自绘滑出；返回 true 表示已接管（同步完成登记）。 */
    var onEarlyPop: (() -> Boolean)? = null
    /** 供根布局挂接“占位期间接管系统返回”的 BackHandler；状态变化触发重组。 */
    var popLocked: Boolean by mutableStateOf(false)
        private set
    private val unlockRunnable = Runnable {
        popLocked = false
        if (pendingPop) {
            pendingPop = false
            super.popBackStack()
        }
    }

    /** 从现在起 [ms] 毫秒内接管返回请求（墙钟毫秒，不受系统动画缩放影响）。 */
    fun lockPopFor(ms: Long) {
        popLockedUntil = android.os.SystemClock.uptimeMillis() + ms
        if (!popLocked) popLocked = true
        mainHandler.removeCallbacks(unlockRunnable)
        mainHandler.postDelayed(unlockRunnable, ms)
    }

    /** 距占位结束还剩多少毫秒（墙钟）。 */
    fun remainingLockMs(): Long =
        (popLockedUntil - android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L)

    /** 自绘滑出播完后，真正执行出栈（绕开闸门）。 */
    fun completeEarlyPop(): Boolean {
        mainHandler.removeCallbacks(unlockRunnable)
        pendingPop = false
        popLocked = false
        return super.popBackStack()
    }

    private fun gatedPop(action: () -> Boolean): Boolean {
        if (popLocked && android.os.SystemClock.uptimeMillis() < popLockedUntil) {
            if (onEarlyPop?.invoke() == true) return true
            pendingPop = true
            return true
        }
        return action()
    }

    override fun popBackStack(): Boolean = gatedPop { super.popBackStack() }

    override fun popBackStack(destinationId: Int, inclusive: Boolean): Boolean =
        gatedPop { super.popBackStack(destinationId, inclusive) }
}

@Suppress("UNCHECKED_CAST")
private fun createFitNoteNavHostController(context: android.content.Context): FitNoteNavHostController =
    FitNoteNavHostController(context).apply {
        // 与 rememberNavController 内部创建的导航器一致（Compose 页面图 + Compose 页面 + Dialog）。
        // ComposeNavGraphNavigator 是 navigation-compose 的 internal 类，只能反射创建。
        val graphNavigator = Class.forName("androidx.navigation.compose.ComposeNavGraphNavigator")
            .getConstructor(androidx.navigation.NavigatorProvider::class.java)
            .newInstance(navigatorProvider) as androidx.navigation.Navigator<out androidx.navigation.NavDestination>
        navigatorProvider.addNavigator(graphNavigator)
        navigatorProvider.addNavigator(ComposeNavigator())
        navigatorProvider.addNavigator(DialogNavigator())
    }

/** rememberNavController 的同款（可跨配置变更/进程重建恢复返回栈），但换成带返回闸门的控制器。 */
@Composable
private fun rememberFitNoteNavHostController(): FitNoteNavHostController {
    val context = LocalContext.current
    val saver = remember(context) {
        Saver<FitNoteNavHostController, android.os.Bundle>(
            save = { it.saveState() },
            restore = { bundle -> createFitNoteNavHostController(context).apply { restoreState(bundle) } }
        )
    }
    return rememberSaveable(saver = saver) { createFitNoteNavHostController(context) }
}

/**
 * 全屏二级页的公共容器：自己画一份与环境光一致的背景，并按页面类型补系统栏内边距。
 *
 * 背景必须由每个全屏页自己铺满：从日历“更多”弹窗进入这些页面再返回时，NavHost 的返回
 * 过渡会有一帧同时组合旧页和新页，而旧页叠在上层。如果旧页像以前那样透明（依赖根布局
 * 的 AmbientBackground），底下的日历顶栏、月历和底栏就会整页透出来闪一下。铺一层不透明
 * 背景后过渡帧里只会看到完整的旧页，下一帧直接切回日历，不再出现叠影。
 */
/** 走通用容器变换引擎的 NavHost 子页路由（统一由 ContainerRoutes 路由表维护）。 */
private fun isContainerChildRoute(route: String): Boolean =
    com.fitnote.app.ui.components.ContainerRoutes.isContainerRoute(route)

private enum class ContainerDialogScene { None, LabDialog, MePanel }

/** 每个容器子页路由对应的一帧“来源页”冻结快照 + 来源页上是否有需要静态复刻的弹窗场景 + 来源页所在的顶部 tab。 */
private data class ContainerUnderlayFrame(
    val image: ImageBitmap,
    val dialogScene: ContainerDialogScene,
    val sourceRoute: String? = null
)

@Composable
private fun ImmersivePage(
    dark: Boolean,
    selfManagedTopChrome: Boolean = false,
    backdropAlpha: (() -> Float)? = null,
    // 容器变换页（模板详情/动作历史）：不铺整屏环境底、不加状态栏/导航栏内边距，
    // 让页面本身从来源卡片矩形内展开，底层列表在展开过程中一直露在卡片外；内边距由页面内容自己处理。
    containerTransform: Boolean = false,
    content: @Composable () -> Unit
) {
    // 由 FitNoteRoot 在重组体里按返回栈登记（push 时）；只有新组合出来的这个页面会领取到滑入。
    val pushHost = LocalPagePushSlide.current
    androidx.compose.runtime.DisposableEffect(pushHost) {
        if (pushHost != null) pushHost.immersiveComposed += 1
        onDispose {
            if (pushHost != null) {
                pushHost.immersiveComposed = (pushHost.immersiveComposed - 1).coerceAtLeast(0)
            }
        }
    }
    val pushSlide = remember { pushHost?.claim() }
    if (pushSlide != null) {
        LaunchedEffect(pushSlide) {
            // 第 0 帧先把新页整宽摆到右侧外（这一帧承担页面首次组合/绘制），下一帧再开始计时；
            // 用与 mochi IosPush 同类的弹簧整宽推入，只动 translationX，不做整页缩放/裁剪，避免掉帧。
            withFrameNanos { }
            pushSlide.offset.animateTo(0f, Motion.spec(Motion.Present))
        }
    }
    val bodySuppressed = pushHost?.suppressContent == true
    if (!bodySuppressed) Box(
        Modifier
            .fillMaxSize()
            .then(
                if (pushSlide == null) Modifier
                else Modifier.graphicsLayer {
                    val t = pushSlide.offset.value.coerceIn(0f, 1f)
                    if (t > 0.001f) {
                        // 进入子页 = 预测性返回卡片的反向：新页从 86% 居中圆角卡片展开铺满。
                        val s = 1f - 0.14f * t
                        scaleX = s
                        scaleY = s
                        translationX = size.width * 0.03f * t
                        shape = androidx.compose.foundation.shape.RoundedCornerShape((36f * t).dp)
                        clip = true
                    }
                }
            )
    ) {
        if (!containerTransform) {
            AmbientBackground(
                dark,
                Modifier.fillMaxSize().then(
                    if (backdropAlpha != null) Modifier.graphicsLayer { alpha = backdropAlpha().coerceIn(0f, 1f) }
                    else Modifier
                )
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (containerTransform) Modifier
                    else if (selfManagedTopChrome) Modifier.navigationBarsPadding()
                    else Modifier.statusBarsPadding().navigationBarsPadding()
                )
        ) {
            content()
        }
    } else Box(Modifier.fillMaxSize())
}

/** Top bar title per bottom tab; calendar keeps the FitNote brand name. */
private val tabHeaderTitles = mapOf(
    "calendar" to "FitNote",
    "templates" to "模板中心",
    "actions" to "动作库",
    "stats" to "训练统计",
    "profile" to "数据备份"
)

@Composable
fun FitNoteRoot(
    vm: FitNoteViewModel,
    dark: Boolean,
    systemReduceMotion: Boolean,
    systemReduceTransparency: Boolean = false,
    systemHighContrast: Boolean = false,
    pendingWorkoutDate: String? = null,
    onWorkoutNavigated: () -> Unit = {},
    /** 调试/验证用：通过 intent 强制展示第一次训练指引弹窗，普通启动不受影响。 */
    forceFirstWorkoutGuide: Boolean = false
) {
    val nav = rememberFitNoteNavHostController()
    // 常驻进程的后台计算结果缓存：底部标签切走时页面组合会被 NavHost 销毁，切回来第一帧
    // 用缓存里的上一次结果直接出内容，不再经历“先空白、后台算完再补上”的闪动。
    val backgroundCache = remember { BackgroundResultCache() }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val dataReady by vm.dataReady.collectAsStateWithLifecycle()
    val visualPlan = VisualPreferences.resolve(
        settings,
        SystemVisualState(
            reduceMotion = systemReduceMotion,
            reduceTransparency = systemReduceTransparency,
            highContrast = systemHighContrast
        )
    )
    // 首屏门控：核心 Room 表还没发出首轮真实数据时，只画环境光背景（与系统启动窗口同色系），
    // 不提前组合日历/底栏等页面，避免先出现“空数据骨架”再一帧帧补成真实内容的跳变。
    if (!dataReady) {
        Box(Modifier.fillMaxSize()) {
            AmbientBackground(dark, Modifier.fillMaxSize())
        }
        return
    }
    // 后台预热「部位状态」的人体矢量路径解析，避免第一次打开统计页时才在主线程解析造成掉帧。
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            warmUpBodyAnatomy()
        }
    }
    LaunchedEffect(pendingWorkoutDate, nav) {
        val date = pendingWorkoutDate?.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) }
        if (date != null) {
            // 已经停留在同一个训练页时（例如从悬浮窗点按返回）不再重复导航，
            // 避免页面被重建导致“自动展开休息倒计时弹窗”的提示丢失。
            val currentRoute = nav.currentBackStackEntry?.destination?.route
            val currentDate = nav.currentBackStackEntry?.arguments?.getString("date")
            if (currentRoute != "workout/{date}" || currentDate != date) {
                nav.navigate("workout/$date") { launchSingleTop = true }
            }
            onWorkoutNavigated()
        }
    }
    val accountVm: AccountViewModel = viewModel()
    val accountState by accountVm.state.collectAsStateWithLifecycle()
    val feedbackVm: FeedbackViewModel = viewModel()
    val notificationVm: NotificationViewModel = viewModel()
    val reminderVm: ReminderViewModel = viewModel()
    val notificationState by notificationVm.state.collectAsStateWithLifecycle()
    val autoBackup by vm.autoBackupState.collectAsStateWithLifecycle()
    // 五页共用的「我的」面板与自动备份弹窗、备份页初始分段请求。
    var showMePanel by remember { mutableStateOf(false) }
    // 弹窗进入子页期间真实宿主会临时隐藏，把滚动位置提升到根布局，返回时菜单停在原来那一屏。
    val mePanelScrollState = androidx.compose.foundation.rememberScrollState()
    // 从更多弹窗点菜单行进入子页后，弹窗保持打开并冻结成来源场景垫在容器页下面；
    // 返回后弹窗仍在原处，并短暂高亮刚才点的行。
    var mePanelFrozen by remember { mutableStateOf(false) }
    var mePanelHighlightKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(mePanelHighlightKey) {
        if (mePanelHighlightKey != null) {
            kotlinx.coroutines.delay(900)
            mePanelHighlightKey = null
        }
    }
    LaunchedEffect(showMePanel) {
        if (!showMePanel) {
            mePanelFrozen = false
            mePanelHighlightKey = null
            // 每次重新打开「我的」菜单都从顶部开始；进入子页时 showMePanel 仍为 true，不会重置。
            mePanelScrollState.scrollTo(0)
        }
    }
    var showAutoBackupDialog by remember { mutableStateOf(false) }
    var headerMeBounds by remember { mutableStateOf(Rect.Zero) }
    var autoBackupAnchor by remember { mutableStateOf(Rect.Zero) }
    // 第一次训练新手指引弹窗：没有完整训练记录且未勾选「不再提示」时，每次进入前台都提醒。
    var showFirstWorkoutGuide by rememberSaveable { mutableStateOf(false) }
    var guideDontShowAgain by rememberSaveable { mutableStateOf(false) }
    // 首页三步分步引导（MochiGuideHost）：-1 隐藏，0 今日训练按钮，1 日历，2 底栏。
    var homeTourStep by rememberSaveable { mutableIntStateOf(-1) }
    val homeTourSteps = remember {
        listOf(
            ui.feice.mochi.navigation.MochiGuideStep(
                anchorKey = "guide-today",
                title = "开始今天的训练",
                message = "点这里选模板或添加动作，练完这里会显示今天的训练量。"
            ),
            ui.feice.mochi.navigation.MochiGuideStep(
                anchorKey = "guide-calendar",
                title = "翻看每一天",
                message = "左右滑切换月份，点日期格查看或补记当天的训练。"
            ),
            ui.feice.mochi.navigation.MochiGuideStep(
                anchorKey = "guide-tabs",
                title = "底栏切换功能",
                message = "模板、动作、统计和「我的」都在底栏。轻点空白处看下一步。"
            )
        )
    }
    var guideForegroundEntry by remember { mutableIntStateOf(0) }
    var guideHandledEntry by remember { mutableIntStateOf(-1) }
    val updateDialogVisible by com.fitnote.app.update.UpdateCenter.dialogVisible.collectAsStateWithLifecycle()
    val closeFirstWorkoutGuide: () -> Unit = {
        if (guideDontShowAgain) vm.dismissFirstWorkoutGuideForever()
        showFirstWorkoutGuide = false
        // 看完图文说明后，若没勾「不再提示」且从没看过首页分步引导，就在真实首页上走一遍三步引导。
        if (!guideDontShowAgain && !vm.hasHomeTourSeen()) {
            vm.markHomeTourSeen()
            homeTourStep = 0
        }
    }
    var backupTabRequest by rememberSaveable { mutableIntStateOf(-1) }
    val feedbackIdentity = (accountState.session as? SessionState.Authenticated)
        ?.session
        ?.let { "${it.serverUrl}|${it.user.id ?: it.user.username}" }
    LaunchedEffect(feedbackIdentity) {
        feedbackVm.onIdentityChanged(feedbackIdentity)
    }
    LaunchedEffect(accountState.serverUrl, accountState.session, notificationVm) {
        notificationVm.bindAccount(accountState.serverUrl, accountState.session) { expected, reason ->
            accountVm.revalidateCloudSession(expected, reason)
        }
    }
    LaunchedEffect(accountState.serverUrl, accountState.session, vm) {
        vm.bindAutoBackupAccount(accountState.serverUrl, accountState.session) { expected, reason ->
            accountVm.revalidateCloudSession(expected, reason)
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    // 外层框架（系统栏内边距、底栏显隐、底部内容留白）跟着 NavHost 实际显示的内容走，
    // 比 route 晚一帧：返回顶级页时 NavHost 会先保留一帧退出的全屏页再切到目标页，
    // 若底栏同一帧就显示出来，会在旧页面上闪一下底栏。route 仍用于顶栏标题和底栏选中项。
    var chromeRoute by remember { mutableStateOf(route) }
    LaunchedEffect(route) {
        if (route != chromeRoute) {
            withFrameNanos { }
            chromeRoute = route
        }
        if (route.isNotEmpty() && route != "calendar") homeTourStep = -1
    }
    val backdrop = rememberLayerBackdrop()
    val ambientBackdrop = rememberLayerBackdrop()
    // 整屏根图层：把「页面 + 底栏 + 弹窗/暗幕」整层录下来。容器子页进入/返回期间垫在下面的来源页快照
    // 必须包含底栏和菜单弹窗（与返回后的真实画面逐像素一致），这样收回落定和撤封面时才不会出现
    // 弹窗先消失、底栏晚一拍补出来、或子页页头残影等任何闪动。
    val rootSnapshotLayer = rememberGraphicsLayer()
    // 容器变换子页的底层快照：进入子页前把“来源页”整页（组件调试页/模板中心/训练页等）拷成位图，
    // 子页展开/预测性返回拖动/收回/返回按钮过渡期间都垫在子页下面，不再露出顶层日历造成闪断。
    // 必须拷位图而不是引用 graphicsLayer：GraphicsLayer 里记录的仍是活的页面内容，子页一开就被重录成空页。
    // 按 NavBackStackEntry id 保存每一层子页自己的来源快照：嵌套进入（如 更多弹窗→分化计划→我的分享）
    // 返回外层时仍能取回外层自己的来源页快照，不会把内层快照当成外层背景。
    val containerUnderlayFrames = remember { mutableStateMapOf<String, ContainerUnderlayFrame>() }
    var holdUnderlayFrame by remember { mutableStateOf<ContainerUnderlayFrame?>(null) }
    val underlayScope = rememberCoroutineScope()
    // 更多弹窗点菜单行导航前同步打标：onDestinationChanged 回调发生在重组之前，不能依赖刚写入的 state。
    val mePanelNavPending = remember { booleanArrayOf(false) }
    DisposableEffect(nav, backdrop) {
        val listener = object : NavController.OnDestinationChangedListener {
            override fun onDestinationChanged(
                controller: NavController,
                destination: NavDestination,
                arguments: android.os.Bundle?,
            ) {
                val destEntry = controller.currentBackStackEntry
                // 清掉已不在返回栈里的旧快照，避免整屏位图长期占用内存。
                val aliveIds = controller.currentBackStack.value.mapTo(HashSet()) { it.id }
                containerUnderlayFrames.keys.toList().forEach { id ->
                    if (id !in aliveIds) containerUnderlayFrames.remove(id)
                }
                val destRoute = destination.route.orEmpty()
                if (!isContainerChildRoute(destRoute)) return
                val destId = destEntry?.id ?: return
                // 出栈回到已存在的容器子页时保留它进入时抓好的快照，不能被弹出页的画面覆盖。
                if (containerUnderlayFrames.containsKey(destId)) return
                val sourceRoute = controller.previousBackStackEntry?.destination?.route.orEmpty()
                val dialogScene = when {
                    destRoute == "lab/container/{key}" &&
                        sourceRoute == "component-lab" &&
                        ContainerLabDialogState.open -> ContainerDialogScene.LabDialog
                    mePanelNavPending[0] -> ContainerDialogScene.MePanel
                    else -> ContainerDialogScene.None
                }
                mePanelNavPending[0] = false
                val layer = rootSnapshotLayer
                // API 28+ 的 toImageBitmap 是同步的（Picture→Bitmap），UNDISPATCHED 在 navigate 当帧立刻抓，
                // 此时根图层里还是上一帧完整的整屏来源画面（含底栏、暗幕和打开的菜单弹窗）。
                underlayScope.launch(start = CoroutineStart.UNDISPATCHED) {
                    runCatching { layer.toImageBitmap() }.getOrNull()?.let { bitmap ->
                        val frame = ContainerUnderlayFrame(bitmap, dialogScene, sourceRoute.takeIf { it.isNotEmpty() })
                        containerUnderlayFrames[destId] = frame
                        holdUnderlayFrame = frame
                    }
                }
            }
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }
    val sheetHost = rememberGlassSheetHostState()
    val dialogHost = rememberGlassDialogHostState()
    val morphDialogHost = rememberGlassMorphDialogHostState()
    // 更多弹窗专用宿主：与页面内其他 GlassMorphDialog 隔离，容器变换期间才能单独冻结到来源场景层。
    val mePanelMorphHost = rememberGlassMorphDialogHostState()
    val bubbleDialogHost = rememberGlassBubbleDialogHostState()
    val menuOverlayHost = rememberGlassMenuOverlayState()
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    // —— 页面切换过渡 ——
    // 顶部五页互切走“沿点击方向整排轻推”：旧页向点击方向移出、新页从反侧滑入并轻微淡入（TopTabPage 自绘），
    // NavHost 只提供占位（PageTabHold）让旧页在轻推期间继续保留；底栏固定不动，只让选中态随点击当帧切过去。
    // 沉浸页的进入/返回走 NavHost 的左右滑动（见 NavHost 的 enter/popExit）；返回时底栏等滑出结束再登场。
    val transitionMotion = !systemReduceMotion
    // Compose 的 tween 时长会乘系统动画缩放（本机常见 0.5×）。PagePushHold 要按“真实毫秒”留够
    // 首帧耗时 + 滑入时长，所以这里按缩放反算，让占位在墙钟上恒为 PagePushHold。
    val animatorScaleContext = LocalContext.current
    val systemAnimatorScale = remember(animatorScaleContext) {
        runCatching {
            android.provider.Settings.Global.getFloat(
                animatorScaleContext.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f).let { if (it > 0f) it else 1f }
    }
    val pushHoldMs = remember(systemAnimatorScale) {
        (Motion.PagePushHold / systemAnimatorScale).toInt()
            .coerceIn(Motion.PagePushHold, Motion.PagePushHold * 3)
    }
    val tabHoldMs = remember(systemAnimatorScale) {
        // 轻推全程（含中途折返最长约 2×PageTabSlide）都要保留旧页，占位必须比 720ms 更宽裕
        (maxOf(Motion.PageTabHold, Motion.PageTabSlide * 3 + 320) / systemAnimatorScale).toInt()
            .coerceIn(Motion.PageTabHold * 2, Motion.PageTabHold * 4)
    }
    // 轻推结束把导航收回 from 的“收尾导航”：视觉上 from 已满屏，只需短暂占位撑过目标页显示，
    // 随后等生命周期 RESUMED 再继续下一段，避免 NavHost 还没处理完回退就再次改目标导致丢页闪空。
    val tabBackHoldMs = remember(systemAnimatorScale) {
        (48 / systemAnimatorScale).toInt().coerceIn(48, 180)
    }
    // 日历→训练页共享元素转场（模板名飞行 + 内容错峰）：会话从日历点击那一刻建立，直到训练页返回并移除后才清理。
    val workoutShare = remember { WorkoutShareState() }
    val shareSession = workoutShare.session
    // 进入沉浸页的整宽滑入：重组体里同步一次返回栈（此时新页还没组合），栈顶是新增的沉浸页就登记一笔，
    // 紧接着同一遍重组里新页的 ImmersivePage 首次组合时领取并自绘滑入（旧页已经组合过不会重复领取）。
    val pushSlideHost = remember { PagePushSlideHost() }
    val backStackNow = nav.currentBackStack.value
    val pushedImmersiveNow = pushSlideHost.syncStack(
        ids = backStackNow.map { it.id },
        topRoute = backStackNow.lastOrNull()?.destination?.route,
        motion = transitionMotion,
        suppressSlide = workoutShare.shouldSuppressPushSlide(backStackNow.lastOrNull()?.destination?.route) ||
            isContainerChildRoute(backStackNow.lastOrNull()?.destination?.route.orEmpty())
    )
    if (pushedImmersiveNow) {
        // 占位过渡期间接管返回请求（见 FitNoteNavHostController 注释）：默认立刻自绘向右滑出，不等占位结束。
        nav.lockPopFor(Motion.PagePushHold + 80L)
    }
    // 占位窗口内的返回：不等占位结束，立刻让当前沉浸页沿原路向右滑出（旧页此刻仍被 NavHost 占位
    // 保留在底下，能真实露出），滑完再真正出栈。只有离占位结束太近（滑完前旧页就会被释放）
    // 才交回控制器暂存到占位结束。
    val pageScope = rememberCoroutineScope()
    // 反向共享元素转场在 pop 当帧就移除了训练页；它的动画协程必须挂在根布局作用域上继续播完。
    SideEffect { workoutShare.hostScope = pageScope }
    // —— 日历→训练页共享元素转场驱动 ——
    LaunchedEffect(shareSession?.let { System.identityHashCode(it) }) {
        val s = shareSession ?: return@LaunchedEffect
        if (s.forwardStarted) return@LaunchedEffect
        // 等训练页顶栏标题布局完成并上报最终位置
        snapshotFlow { s.targetRect }.filterNotNull().first()
        if (s.reversing) return@LaunchedEffect
        // 模板选择 Sheet 入口：当天模板快照还在异步写入，训练页除顶栏外还没有内容可显示。
        // 先等首批内容真正就绪再起飞；等待期间日历完整垫在底下，不会出现空白页。
        if (!s.anchorReady) {
            withTimeoutOrNull(1600) { snapshotFlow { s.anchorReady }.first { it } }
        }
        if (s.reversing || !s.anchorReady || workoutShare.session !== s) return@LaunchedEffect
        s.forwardStarted = true
        s.forwardJob = launch {
            // —— 三段并行：面（容器展开）/ 点（标题飞行）/ 体（内容错峰） ——
            // 面：容器表面画的是与根环境底逐像素一致的底图（不带源格颜色，所以不会出现不同颜色的色块闪烁），
            // 从源日期格/今日胶囊展开到全屏（无回弹减速）。日历不做整页淡出：留在底下被容器逐步盖住，
            // 避免整屏一起淡造成的“闪一下”。
            launch { s.containerProgress.animateTo(1f, Motion.tweenSharedContainer()) }
            // 体：容器接近铺满时同帧交接（隐藏日历、训练页环境底接管 —— 底图同源，视觉无变化），
            // 再触发首批内容错峰入场，避免卡片跑到尚未盖住的日历上。
            launch {
                snapshotFlow { s.containerProgress.value }.first { it >= Motion.SharedContentStartAt }
                if (s.reversing || s.reversedDone || workoutShare.session !== s) return@launch
                // 日历不整页淡出：容器/训练页环境底与日历底图同源，逐步盖住后自然不可见；
                // 保留日历可见还能让预测性返回缩卡时底层直接露出完整日历，不用等返回再补画。
                s.backdropAlpha.snapTo(1f)
                s.contentStarted = true
                // 首批元素组合完成后关闭错峰窗口：之后训练中途新增的动作卡等元素直接终态，不再参与入场。
                withTimeoutOrNull(900) { snapshotFlow { s.anchorReady }.first { it } }
                delay(240)
                if (!s.reversing && !s.reversedDone) s.entryOpen = false
            }
            // 点：标题同帧起飞，飞行文字画在根布局最上层。
            s.progress.animateTo(1f, Motion.springSharedElement())
            if (!s.reversing && !s.reversedDone) {
                // 标题先停在顶栏落点等待内容入场（容器 600ms 可能比标题弹簧晚铺满）：
                // 顶栏真实标题要等 contentStarted 才显示，等它可见同帧再交接，避免中间几帧标题消失。
                withTimeoutOrNull(2000) { snapshotFlow { s.contentStarted }.first { it } }
                if (!s.reversing && !s.reversedDone) {
                    s.titleLanded = true
                    s.forwardCompleted = true
                    s.entryOpen = false
                }
            }
        }
    }
    // 会话清理：训练页真正离开（含返回占位结束）后再复位，避免旧页还在屏上时提前恢复内容造成闪现。
    LaunchedEffect(shareSession?.let { System.identityHashCode(it) }, route) {
        val s = shareSession ?: return@LaunchedEffect
        if (route == "workout/{date}") return@LaunchedEffect
        if (!s.screenClaimed) {
            delay(350)
            if (workoutShare.session === s && nav.currentBackStackEntry?.destination?.route != "workout/{date}") {
                workoutShare.clear(s)
            }
        } else if (s.reversing || s.reversedDone) {
            // 反向返回：等飞到落点（reversedDone）且训练页真正被 NavHost 移除（screenDisposed）后再清理，
        // 避免清理早于退场占位结束、旧页重新露出闪一帧。
            withTimeoutOrNull(1600) { snapshotFlow { s.reversedDone }.first { it } }
            withTimeoutOrNull(2600) { snapshotFlow { s.screenDisposed }.first { it } }
            // 视觉收回结束时训练页已随 pop 被移除（共享元素反向走 ExitTransition.None），
            // 这里不再额外延迟，尽快清掉会话，方便用户立刻点日历重新进场看动画。
            if (workoutShare.session === s) workoutShare.clear(s)
        } else {
            // 非反向离开训练页（例如又从训练页跳去别的页面）：留一点时间让旧页动画结束后清理
            delay(420)
            if (workoutShare.session === s && nav.currentBackStackEntry?.destination?.route != "workout/{date}") {
                workoutShare.clear(s)
            }
        }
    }
    var earlyPopRunning by remember { mutableStateOf(false) }
    var skipNextReturnDelay by remember { mutableStateOf(false) }
    nav.onEarlyPop = earlyPop@{
        if (!transitionMotion) return@earlyPop false
        if (earlyPopRunning) return@earlyPop true // 已在滑出，忽略连按/重复返回
        val slide = pushSlideHost.active ?: return@earlyPop false
        if (nav.remainingLockMs() < Motion.PagePopOut + 100L) return@earlyPop false
        earlyPopRunning = true
        pageScope.launch {
            try {
                // 从当前位置接着滑出（滑入到一半被打断时直接折返，像手势取消一样跟手）
                val from = slide.offset.value
                val remainMs = (Motion.PagePopOut * ((1f - from).coerceIn(0.25f, 1f))).toInt()
                slide.offset.animateTo(1f, Motion.tweenPagePopOut(systemAnimatorScale, remainMs))
            } finally {
                earlyPopRunning = false
            }
            // 滑出已经播完，紧接着的底栏不再额外等 PagePopOut，立刻淡入
            skipNextReturnDelay = true
            nav.completeEarlyPop()
        }
        true
    }
    val tabSlide = remember { TopTabSlide() }
    // 只有顶部五页才更新 currentRoute：进入训练页等沉浸页时若把 currentRoute 改成沉浸页路由，
    // 底下被 NavHost 占位保留的日历会被 layerVisibleFor 整页隐藏（连环境光底一起），
    // 新页首帧组合完成前就会露出一片空白。保持 currentRoute 为原顶部页，日历在转场期间一直垫在底下。
    if (route in topLevelRoutes && tabSlide.currentRoute != route) tabSlide.currentRoute = route
    // 顶部五页保活：记录访问过的顶部页，首次进入才组合；切走后组合与状态保留，由 TopTabPagesHost 常驻挂载。
    val visitedTopTabs = remember { mutableStateListOf("calendar") }
    SideEffect {
        if (route in topLevelRoutes && route !in visitedTopTabs) visitedTopTabs.add(route)
    }
    // 保活后页面不会随切页销毁：切走时主动清掉焦点，避免搜索框等仍持有焦点、键盘不收起。
    val focusManager = LocalFocusManager.current
    LaunchedEffect(route) {
        if (route in topLevelRoutes) focusManager.clearFocus()
    }
    // 沉浸页完全盖住顶部页之前，保活的顶部页仍需垫在底下（共享元素等待起飞、整宽滑入进行中）；
    // 盖住后停止整块绘制，节沉浸页的绘制开销。
    var topPagesCovered by remember { mutableStateOf(false) }
    val containerTransition = remember { ContainerTransitionState() }
    LaunchedEffect(route, pushSlideHost) {
        if (route in topLevelRoutes) {
            topPagesCovered = false
            return@LaunchedEffect
        }
        if (topPagesCovered) return@LaunchedEffect
        if (isContainerChildRoute(route)) {
            // 卡片→详情容器变换：展开期间底层列表必须继续绘制，等窗口铺满/动画结束再停画。
            withFrameNanos { }
            withFrameNanos { }
            if (containerTransition.keepUnderlying) {
                withTimeoutOrNull(1500) {
                    snapshotFlow { containerTransition.keepUnderlying }.first { !it }
                }
            } else {
                delay(520)
            }
            topPagesCovered = true
            return@LaunchedEffect
        }
        if (route == "workout/{date}") {
            val s = workoutShare.session
            if (s != null) {
                if (!s.forwardStarted) {
                    withTimeoutOrNull(1800) { snapshotFlow { s.forwardStarted }.first { it } }
                }
                // 容器变换期间日历要留在底下被容器逐步盖住（淡出），等容器铺满再停止绘制顶部页；
                // 反向期间路由已回到顶部页，不走这里。普通入口（无会话）仍走下面的通用滑入逻辑。
                if (!s.reversedDone) {
                    withTimeoutOrNull(1600) {
                        snapshotFlow { s.containerProgress.value }.first { it >= Motion.SharedContentStartAt }
                    }
                }
                topPagesCovered = true
                return@LaunchedEffect
            }
        }
        val seq0 = pushSlideHost.claimSeq
        var slide: PagePushSlide? = null
        var frames = 0
        while (frames < 8) {
            val cur = pushSlideHost.active
            if (pushSlideHost.claimSeq != seq0 && cur != null) {
                slide = cur
                break
            }
            withFrameNanos { }
            frames++
        }
        if (slide != null) {
            snapshotFlow { slide.offset.value }.first { it <= 0.001f }
        }
        topPagesCovered = true
    }
    // 底栏药丸位置与页面轻推共用同一进度：药丸不再自己先跑，而是和画面同速一起从旧标签滑到新标签。
    val tabPillOverride = remember {
        derivedStateOf {
            if (!tabSlide.active) return@derivedStateOf null
            val fromIdx = tabs.indexOfFirst { it.first == tabSlide.from }
            val toIdx = tabs.indexOfFirst { it.first == tabSlide.to }
            if (fromIdx < 0 || toIdx < 0) null
            else fromIdx + (toIdx - fromIdx) * tabSlide.progress
        }
    }
    val topTabRequests = remember { Channel<String>(Channel.CONFLATED) }
    // 点标签的当帧就把底栏选中态切过去（整排轻推开始时选中气泡已就位），换页本身在导航时立即发生。
    var pendingTopTab by remember { mutableStateOf<String?>(null) }
    val requestTopTab: (String) -> Unit = remember(topTabRequests) { { target ->
        pendingTopTab = target
        topTabRequests.trySend(target)
    } }
    val navigateTopTab: (String) -> Unit = remember(nav) {
        { target ->
            nav.navigate(target) {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
    // 深链 fitnote://share/{template|plan}/{code}：先切到「模板」页，由 TemplateCenterScreen 切到对应广场子页并打开详情。
    val pendingShareLink by com.fitnote.app.community.ShareDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingShareLink) {
        if (pendingShareLink != null) {
            // 冷启动首帧返回栈尚未建立（route 为 null），等导航就绪后再判断，避免请求被丢弃。
            val currentRoute = snapshotFlow { nav.currentBackStackEntry?.destination?.route }
                .filterNotNull()
                .first()
            if (currentRoute != "templates") {
                // 深链可能来自沉浸页（如发布与管理分享）：不恢复旧栈，直接清到根再进入模板页，确保弹层落在模板广场上。
                nav.navigate("templates") {
                    popUpTo(nav.graph.findStartDestination().id) {
                        inclusive = false
                        saveState = false
                    }
                    launchSingleTop = true
                    restoreState = false
                }
            }
        }
    }
    // 顶部五页切换驱动：单协程、逐帧手写进度。三点关键：
    // 1) 每次只存在一个“段落”（from→to 两页整排轻推），新请求在段落进行中被实时读取：
    //    - 请求回 from：不重新导航，直接把进度从当前位置折返到 0（像手势取消），到位后再把导航同步回 from；
    //    - 请求是别的页：先滑完当前段落，紧接着开始下一段（永不并发导航/重叠过渡）。
    // 2) 逐帧 withFrameNanos 驱动（墙钟恒为 PageTabSlide，不受系统动画缩放影响），首帧卡顿不被计时吃掉。
    // 3) 任何异常都只结束本段并复位状态，驱动协程不会退出 —— 之后点标签永远有效，不会出现药丸卡死。
    LaunchedEffect(Unit) {
        var desired: String? = null
        fun pollLatest() {
            while (true) {
                val next = topTabRequests.tryReceive().getOrNull() ?: break
                desired = next
                pendingTopTab = next
            }
        }
        while (true) {
            if (desired == null) {
                desired = topTabRequests.receive()
            }
            pollLatest()
            val want = desired ?: continue
            val navRoute = nav.currentBackStackEntry?.destination?.route
            if (!transitionMotion) {
                if (want != navRoute) navigateTopTab(want)
                pendingTopTab = null
                desired = null
                continue
            }
            if (want == navRoute) {
                if (pendingTopTab == want) pendingTopTab = null
                desired = null
                continue
            }
            if (navRoute == null) {
                desired = null
                continue
            }
            val from = navRoute
            val to = want
            val fromIdx = tabs.indexOfFirst { it.first == from }
            val toIdx = tabs.indexOfFirst { it.first == to }
            if (fromIdx < 0 || toIdx < 0) {
                navigateTopTab(to)
                pendingTopTab = null
                desired = null
                continue
            }
            try {
                pendingTopTab = desired ?: to
                tabSlide.from = from
                tabSlide.to = to
                tabSlide.dir = if (toIdx > fromIdx) 1 else -1
                tabSlide.progress = 0f
                tabSlide.active = true
                // —— 起步防抖：先等 2 帧再发起导航。快速连点时若意图已回到 from 或换到第三页，
                // 此时导航根本还没发生，直接取消/改目标即可，避免 NavHost 连续改目标把旧页抽掉造成闪空。 ——
                var preCancel = false
                var preRetarget = false
                for (i in 0 until 2) {
                    withFrameNanos { }
                    pollLatest()
                    if (desired == null || desired == from) {
                        preCancel = true
                        break
                    }
                    if (desired != to) {
                        preRetarget = true
                        break
                    }
                }
                if (preCancel) {
                    tabSlide.currentRoute = from
                    tabSlide.active = false
                    pendingTopTab = null
                    desired = null
                    pollLatest()
                    continue
                }
                if (preRetarget) {
                    tabSlide.currentRoute = from
                    tabSlide.active = false
                    pollLatest()
                    continue
                }
                navigateTopTab(to)
                // —— 阶段 A：等目标页真正组合出来（期间仍实时收请求）；若又反悔回 from，连续 2 帧确认才折返 ——
                var aborted = false
                var backFlipStartNanos = 0L
                while (true) {
                    val f = withFrameNanos { it }
                    pollLatest()
                    if (desired == null || desired == from) {
                        // 反悔后先观察 90ms：期间又点回 to 就继续往前滑，完全不来回导航；
                        // 确认要退回 from 再只导航一次（走占位过渡，旧页继续垫着，不出现空帧）
                        if (backFlipStartNanos == 0L) backFlipStartNanos = f
                        if ((f - backFlipStartNanos) / 1_000_000f >= 90f) {
                            aborted = true
                            break
                        }
                    } else {
                        backFlipStartNanos = 0L
                        if (nav.currentBackStackEntry?.destination?.route == to && tabSlide.isComposed(to)) break
                    }
                }
                if (aborted) {
                    // 还没起步就反悔：退回 from（此时 to 页面还没移动过，from 仍在组合里）
                    tabSlide.progress = 0f
                    navigateTopTab(from)
                    while (true) {
                        val e = nav.currentBackStackEntry
                        if (e?.destination?.route == from &&
                            e.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED
                        ) break
                        withFrameNanos { }
                    }
                    tabSlide.currentRoute = from
                    tabSlide.active = false
                    if (desired == null || desired == from) {
                        pendingTopTab = null
                        desired = null
                    }
                    pollLatest()
                    continue
                }
                // —— 阶段 B：逐帧轻推，可随时折返 ——
                var headingTo = to
                var segStartP = 0f
                var segStartNanos = 0L
                var segDurMs = Motion.PageTabSlide.toFloat()
                var started = false
                var p = 0f
                while (true) {
                    val frameNanos = withFrameNanos { it }
                    pollLatest()
                    val wantNow = desired
                    val newHeading = when (wantNow) {
                        to -> to
                        from -> from
                        else -> headingTo // null 或第三页：先滑完本段，外层接着处理 desired
                    }
                    if (newHeading != headingTo) {
                        // 折返：从当前进度出发，时长按剩余距离成比例（无回弹减速）
                        headingTo = newHeading
                                                val targetP = if (headingTo == to) 1f else 0f
                        segStartP = p
                        segStartNanos = frameNanos
                        segDurMs = (Motion.PageTabSlide * kotlin.math.abs(targetP - p)).coerceAtLeast(1f)
                        started = true
                    } else if (!started) {
                        started = true
                        segStartP = p
                        segStartNanos = frameNanos
                        segDurMs = Motion.PageTabSlide.toFloat()
                    }
                    val targetP = if (headingTo == to) 1f else 0f
                    val elapsedMs = (frameNanos - segStartNanos) / 1_000_000f
                    val u = (elapsedMs / segDurMs).coerceIn(0f, 1f)
                    p = segStartP + (targetP - segStartP) * Motion.pageTabSlideEase(u)
                    tabSlide.progress = p
                    if (u >= 1f) {
                        // 到达一端后先看最新意图：若立刻又要往反方向走（端点折返），
                        // 就在同一段里直接掉头继续滑，不再回退/重导航 —— 避免 NavHost 连续改目标时丢页闪空。
                        pollLatest()
                        if (headingTo == to && desired == from) {
                            headingTo = from
                            segStartP = 1f
                            segStartNanos = frameNanos
                            segDurMs = Motion.PageTabSlide.toFloat()
                            started = true
                            p = 1f
                            continue
                        }
                        if (headingTo == from) {
                            if (desired == to) {
                                headingTo = to
                                segStartP = 0f
                                segStartNanos = frameNanos
                                segDurMs = Motion.PageTabSlide.toFloat()
                                started = true
                                p = 0f
                                continue
                            }
                            // 折返回起点后先停 90ms 观察：这期间又点回 to 就原地掉头继续滑，
                            // 完全不触发“先导航回 from 再立刻导航去 to”的来回切目标。
                            val settleStart = frameNanos
                            var turned = false
                            while (true) {
                                val f2 = withFrameNanos { it }
                                pollLatest()
                                if (desired == to) {
                                    headingTo = to
                                    segStartP = 0f
                                    segStartNanos = f2
                                    segDurMs = Motion.PageTabSlide.toFloat()
                                    started = true
                                    p = 0f
                                    turned = true
                                    break
                                }
                                if ((f2 - settleStart) / 1_000_000f >= 90f) break
                            }
                            if (turned) continue
                        }
                        break
                    }
                }
                if (headingTo == from) {
                    // 折返回起点：把导航同步回 from（from 此时满屏、to 在屏外，active 保持住避免旧页露出）
                    tabSlide.progress = 0f
                    navigateTopTab(from)
                    while (true) {
                        val e = nav.currentBackStackEntry
                        if (e?.destination?.route == from &&
                            e.lifecycle.currentState == androidx.lifecycle.Lifecycle.State.RESUMED
                        ) break
                        withFrameNanos { }
                    }
                    tabSlide.currentRoute = from
                    tabSlide.active = false
                    // 折返回起点期间如果又点了第三页（pending 已指向它），必须保留请求让外层接着滑过去，
                    // 不能在这里一律清空——否则最后一次点击会被吞掉（页面/药丸停在上一个页）。
                    if (desired == null || desired == from) {
                        pendingTopTab = null
                        desired = null
                    }
                    pollLatest()
                } else {
                    tabSlide.progress = 1f
                    tabSlide.currentRoute = to
                    tabSlide.active = false
                                        if (desired == null || desired == to) {
                        pendingTopTab = null
                        desired = null
                    }
                    pollLatest()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val nowRoute = nav.currentBackStackEntry?.destination?.route
                tabSlide.currentRoute = nowRoute
                tabSlide.active = false
                // 若还有未完成的目标，保留给外层立即重试，避免停在旧页却高亮新标签
                val stillWant = pendingTopTab?.takeIf { it != nowRoute }
                desired = stillWant
                if (stillWant == null) pendingTopTab = null
            }
        }
    }
    // 返回顶部页时底栏等沉浸页向右滑出（PagePopOut）后再登场，避免底栏叠在正在滑出的页面上淡入。
    // 占位窗口内“立即返回”是自绘滑出、滑完才出栈（skipNextReturnDelay），此时滑出已播完，底栏直接登场。
    var returningFromImmersive by remember { mutableStateOf(false) }
    var previousRoute by remember { mutableStateOf("") }
    LaunchedEffect(route) {
        val from = previousRoute
        previousRoute = route
        val skipDelay = skipNextReturnDelay
        skipNextReturnDelay = false
        // 冷启动首帧 NavHost 还没建立返回栈，route 为 ""，随后才变成 "calendar"：
        // 空路由不是沉浸页，不能当成“从沉浸页返回”，否则底栏会先显示、再被隐藏约 PagePopOut 毫秒、最后重新淡入。
        if (from.isNotEmpty() && route in topLevelRoutes && from !in topLevelRoutes && transitionMotion && !skipDelay &&
            workoutShare.session?.let { it.reverseHold || it.reversedDone } != true) {
            returningFromImmersive = true
            try {
                // 滑出按墙钟 PagePopOut 播放（tween 已做缩放补偿），底栏等滑出结束再多留一点再登场
                delay(Motion.PagePopOut + 24L)
            } finally {
                returningFromImmersive = false
            }
        }
    }
    // Top-level tabs keep the floating glass bar and the FitNote header; every secondary page
    // (workout, template detail, account, feedback, reminders, ...) is full-screen.
    val immersive = chromeRoute.isNotEmpty() && chromeRoute !in topLevelRoutes
    // route 比 chromeRoute 早一帧切到子页：进入沉浸页当帧就要按子页处理底栏显隐和底部留白，
    // 否则真实底栏会在新页第一帧露出来，还会按旧的 fade+slide 退出动画往下动一下。
    val enteringImmersive = route.isNotEmpty() && route !in topLevelRoutes
    val appContext = LocalContext.current.applicationContext
    val signedInNow by rememberUpdatedState(accountState.session is SessionState.Authenticated)
    // 顶栏重构：左侧标题不变，右侧五个主页面共用一个「我的」头像圆钮，
    // 点开统一玻璃弹层（原日历更多弹层 + 原顶栏四个入口）。通知未读时头像右上角挂小红点。
    val notificationUnreadCount =
        if (signedInNow) notificationState.unreadCount else 0L
    // 顶栏标题绑定到「页面自己」而不是当前导航 route：轻推期间旧页还在屏幕上滑出时，
    // 它的标题必须保持旧标题，新标题随新页一起滑入，不能提前跳变。
    val makeHeader: (String) -> @Composable () -> Unit = { title ->
        val header: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    title,
                    color = colors.onBackground,
                    style = if (title == "FitNote") {
                        MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp)
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        requestTopTab("calendar")
                    }
                )
                Spacer(Modifier.weight(1f))
                MeHeaderButton(
                    accountState = accountState,
                    hasRedDot = notificationUnreadCount > 0L,
                    onClick = { bounds ->
                        headerMeBounds = bounds
                        showMePanel = !showMePanel
                    }
                )
            }
        }
        header
    }
    val topHeader: @Composable () -> Unit = makeHeader(tabHeaderTitles[route] ?: "FitNote")
    val pageHeader: (String) -> @Composable () -> Unit = { r -> makeHeader(tabHeaderTitles[r] ?: "FitNote") }
    LaunchedEffect(Unit) { vm.message.collect { snackbar.showSnackbar(it) } }
    // 每次进入前台（冷启动或从后台返回）都静默检查更新：有新版本且未勾选「不再提醒」就自动弹窗。
    // 同时刷新通知未读状态，保证五页头像上的未读小红点及时出现/消失。
    LaunchedEffect(Unit) {
        com.fitnote.app.update.UpdateCenter.onAppForeground(appContext)
        com.fitnote.app.platform.AppForegroundTracker.isForeground.collect { foreground ->
            if (foreground) {
                guideForegroundEntry++
                com.fitnote.app.update.UpdateCenter.onAppForeground(appContext)
                // 进程存活期间令牌可能已超过 2 小时有效期：回前台先续期/恢复待验证会话，
                // 再刷新通知与自动备份，避免拿过期令牌请求收到 401 后把用户登出。
                accountVm.ensureSessionFresh()
                if (accountVm.state.value.session is SessionState.Authenticated) notificationVm.refresh()
            }
        }
    }
    // 长时间停留在前台时定期检查令牌到期时间，临期自动续期；后台不联网（协程随帧时钟暂停）。
    LaunchedEffect(accountVm) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            accountVm.ensureSessionFresh()
        }
    }
    // 没有完整训练记录时，每次进入前台都弹出 5 步快速开始；更新弹窗占用同一玻璃弹窗宿主时先让路。
    LaunchedEffect(dataReady, guideForegroundEntry, updateDialogVisible) {
        if (!dataReady || guideForegroundEntry == 0 || updateDialogVisible) return@LaunchedEffect
        if (guideHandledEntry == guideForegroundEntry) return@LaunchedEffect
        guideHandledEntry = guideForegroundEntry
        if (!vm.guidePromptDismissedForever.value &&
            (forceFirstWorkoutGuide || !vm.hasCompletedWorkout())
        ) {
            guideDontShowAgain = false
            showFirstWorkoutGuide = true
        }
    }
    LaunchedEffect(vm) {
        while (true) { kotlinx.coroutines.delay(30_000); vm.tick() }
    }
    CompositionLocalProvider(
        LocalVisualEffects provides visualPlan,
        LocalMotionEnabled provides !systemReduceMotion,
        LocalTopLevelSwitch provides requestTopTab,
        LocalPagePushSlide provides pushSlideHost,
        LocalPageAnimatorScale provides systemAnimatorScale,
        com.fitnote.app.ui.components.LocalContainerAnimatorScale provides systemAnimatorScale,
        LocalBackgroundResultCache provides backgroundCache,
        LocalGlassBackdrop provides backdrop,
        LocalSurfaceBackdrop provides ambientBackdrop,
        LocalGlassSheetHost provides sheetHost,
        LocalGlassDialogHost provides dialogHost,
        LocalGlassMorphDialog provides morphDialogHost,
        LocalGlassBubbleDialog provides bubbleDialogHost,
        LocalGlassMenuOverlay provides menuOverlayHost,
        LocalBottomContentInset provides if (immersive || enteringImmersive) 0.dp else GlassTabBarInset,
        LocalWorkoutShare provides workoutShare,
        LocalContainerTransitionState provides containerTransition
    ) {
    com.fitnote.app.ui.components.FitNoteMochiTheme {
    ui.feice.mochi.navigation.MochiGuideHost(
        step = homeTourSteps.getOrNull(homeTourStep),
        onDismiss = {
            homeTourStep = if (homeTourStep >= homeTourSteps.lastIndex) -1 else homeTourStep + 1
        },
        modifier = Modifier.fillMaxSize()
    ) {
    Box(
        Modifier.fillMaxSize().drawWithContent {
            rootSnapshotLayer.record { this@drawWithContent.drawContent() }
            drawLayer(rootSnapshotLayer)
        }
    ) {
        // The whole page layer (ambient background + header + current screen) is recorded as the
        // backdrop, so the floating glass tab bar above it refracts live page content.
        // 预测性返回（#86/#88）：只走系统手势回调，不再自绘全屏右滑——避免拖动滑杆/按钮时误触发返回。
        // 返回过程中当前子页缩成圆角卡片（mochi 同款 86%），底层顶部页铺满露出。
        // 预测性返回是每个页面返回的必经之路：统一走根布局（与训练页同款浮层，左右边缘触发偏移方向不同）；
        // 容器变换页松手后由根布局沿同一条路径收回到来源元素。
        val swipeBackEnabled = transitionMotion && route.isNotEmpty() && route !in topLevelRoutes
        val swipeBack = remember { Animatable(0f) }
        // 松手后沿预测性返回卡片继续收回到“进入来源”的位置（日历日期格 / 模板卡片）。
        val predictiveReturn = remember { Animatable(0f) }
        var predictiveClosing by remember { mutableStateOf(false) }
        // 松手收回落定、已经调用出栈后：在旧子页真正从组合树移除前把 NavHost 实时层藏起来，
        // 避免它在变换复位的那一帧以整屏重新露出来（随后再侧滑/原地闪掉）。
        var predictivePopped by remember { mutableStateOf(false) }
        // 返回落定后的短暂冻结封面：目标页在下面先把首帧（尤其液态玻璃 backdrop）画稳，
        // 上面用来源页冻结快照盖住 3~4 帧再撤，避免旧页刚移除时目标页首帧花屏闪一下。
        var containerReturnHold by remember { mutableStateOf(false) }
        var predictiveTarget by remember { mutableStateOf<PredictiveReturnOrigin?>(null) }
        // 松手瞬间抓下的静态卡片图：之后只移动这张图回来源位置，不再逐帧重绘整张子页。
        var predictiveSnapshot by remember { mutableStateOf<ImageBitmap?>(null) }
        var predictiveSnapFrom by remember { mutableStateOf(Rect.Zero) }
        var predictiveSnapCorner by remember { mutableFloatStateOf(0f) }
        val rootDensity = androidx.compose.ui.platform.LocalDensity.current
        val predictiveContext = LocalContext.current
        // 系统预测性返回来自哪一侧边缘：左边触发 → 卡片往右挪（左侧露更多）；右边触发 → 卡片往左挪（右侧露更多）。
        var swipeFromRight by remember { mutableStateOf(false) }
        var suppressPredictiveExitRoute by remember { mutableStateOf<String?>(null) }
        var suppressPredictiveExitEntryId by remember { mutableStateOf<String?>(null) }
        val immediateContainerPop: () -> Unit = {
            val cur = nav.currentBackStackEntry
            val curId = cur?.id
            val curRoute = cur?.destination?.route
            val frozenUnderlay = curId?.let { containerUnderlayFrames[it] }
            suppressPredictiveExitRoute = curRoute
            suppressPredictiveExitEntryId = curId
            skipNextReturnDelay = true
            // 收回已落到 p=0（来源页快照 + 弹窗场景正在屏幕上），出栈当帧立刻把同一份冻结快照
            // 提到最上层做“返回封面”，全程连续覆盖，绝不在出栈后先露出未画稳的目标页、再盖回快照。
            // 封面下方放真实目标页照常组合/绘制（AmbientBackground、顶部页、真实弹窗宿主与 backdrop），
            // 等它画稳几帧后再一次性撤掉封面，只发生一次“冻结画面 → 真实页面”的无缝交接。
            if (frozenUnderlay != null) {
                holdUnderlayFrame = frozenUnderlay
                containerReturnHold = true
            } else {
                holdUnderlayFrame = null
            }
            nav.popBackStack()
            if (curId != null) {
                pageScope.launch {
                    // 保持 suppress 标记直到返回栈切到来源页、且 NavHost 有两帧时间把旧子页移出组合；
                    // 不再等 immersiveComposed 计数变小：来源页自己的 ImmersivePage 会同时重新组合，
                    // 计数一减一增始终不小于出栈前的值，会白等满超时。
                    withTimeoutOrNull(400) {
                        snapshotFlow { nav.currentBackStackEntry?.id }.first { it != curId }
                    }
                    if (frozenUnderlay != null) {
                        // 封面期间真实目标页已经在下面完整绘制：等它（尤其弹窗玻璃 backdrop）稳定几帧再交接。
                        repeat(4) { withFrameNanos { } }
                        containerReturnHold = false
                    } else {
                        repeat(2) { withFrameNanos { } }
                    }
                    if (nav.currentBackStackEntry?.id != curId) {
                        if (suppressPredictiveExitRoute == curRoute) suppressPredictiveExitRoute = null
                        if (suppressPredictiveExitEntryId == curId) suppressPredictiveExitEntryId = null
                    }
                    containerTransition.returning = false
                    holdUnderlayFrame = null
                }
            } else {
                pushSlideHost.suppressContent = false
                containerTransition.returning = false
                containerReturnHold = false
                holdUnderlayFrame = null
            }
        }
        if (swipeBackEnabled) {
            androidx.activity.compose.PredictiveBackHandler { backEvents ->
                try {
                    backEvents.collect { event ->
                        if (!predictiveClosing) {
                            predictivePopped = false
                            // 拖动阶段（未松手）：子页缩成 86% 圆角浮层卡片、背景压暗，底层页面实时露出，
                            // 和训练页预测性返回同款；此时不往来源卡片收，只有松手才收回去。
                            containerTransition.keepUnderlying = true
                            swipeFromRight = event.swipeEdge == androidx.activity.BackEventCompat.EDGE_RIGHT
                            swipeBack.snapTo(event.progress.coerceIn(0f, 1f))
                        }
                    }
                    val exitingRoute = route
                    val exitingEntry = nav.currentBackStackEntry
                    // 记录出栈前仍在组合里的沉浸页数量（可能不止本页，例如训练页上再开动作历史）：
                    // 出栈后数量变少才算本页真正从组合里移除。
                    val baseImmersive = pushSlideHost.immersiveComposed
                    // 该路由对应的容器来源 key：松手收回到来源后要用它触发“回到现场”动作（如重开弹窗并高亮来源行）。
                    val exitingSourceKey: String? =
                        com.fitnote.app.ui.components.ContainerRoutes.sourceKey(exitingRoute, exitingEntry?.arguments)
                    val origin: PredictiveReturnOrigin? = when {
                        exitingSourceKey != null -> {
                            com.fitnote.app.ui.components.ContainerSourceRegistry
                                .resolveOrigin(exitingSourceKey)
                                ?.takeIf { it.bounds.width > 1f && it.bounds.height > 1f }
                                ?.let { PredictiveReturnOrigin(it.bounds, it.cornerPx) }
                        }
                        exitingRoute == "workout/{date}" -> workoutShare.session?.source?.container
                            ?.takeIf { it.bounds.width > 1f && it.bounds.height > 1f }
                            ?.let { PredictiveReturnOrigin(it.bounds, it.cornerPx) }
                        else -> null
                    }
                    suppressPredictiveExitRoute = exitingRoute
                    suppressPredictiveExitEntryId = exitingEntry?.id
                    predictiveTarget = origin
                    val containerExit = isContainerChildRoute(exitingRoute)
                    predictiveClosing = true
                    pageScope.launch {
                        try {
                            // 松手阶段：从松手时的浮层卡片位置直接收拢回来源卡片（没有来源则原地缩小淡出）；
                            // 实时图层缩放，不抓窗口截图，松手后立刻开始动画。
                            predictiveReturn.snapTo(0f)
                            val duration = if (origin != null) 280 else 150
                            predictiveReturn.animateTo(
                                1f,
                                tween(duration, easing = androidx.compose.animation.core.CubicBezierEasing(0.35f, 0f, 0.2f, 1f))
                            )
                            // 卡片已落到来源位置：立刻把 NavHost 实时层藏起来 + 卸载旧页内容再出栈。
                            // 旧子页随后会留在 NavHost 里直到退出过渡结束，这期间既看不见（图层隐藏+内容卸载）
                            // 也点不到（没有子页交互节点），彻底避免卡片收好后子页又整屏闪一下。
                            predictivePopped = true
                            holdUnderlayFrame = exitingEntry?.id?.let { containerUnderlayFrames[it] }
                            // 容器子页已由 predictivePopped 整层隐藏，不再销毁重建其内容，避免返回时重播展开动画闪一下。
                            if (!containerExit) pushSlideHost.suppressContent = true
                            skipNextReturnDelay = true
                            nav.completeEarlyPop()
                            // 容器已收回来源位置：恢复现场（如弹窗行来源 → 无动画重开弹窗并高亮该行）。
                            exitingSourceKey?.let {
                                com.fitnote.app.ui.components.ContainerSourceRegistry.invokeReturnAction(it)
                            }
                            // 等返回栈切到来源页，并给 NavHost 两帧时间把旧页移出组合（不按沉浸页计数判断：
                            // 来源页自己的 ImmersivePage 同时重新组合，计数一减一增不会变小）。
                            withTimeoutOrNull(400) {
                                snapshotFlow { nav.currentBackStackEntry?.destination?.route }.first { it != exitingRoute }
                            }
                            repeat(2) { withFrameNanos { } }
                            if (exitingRoute == "workout/{date}") {
                                val s = workoutShare.session
                                if (s != null) workoutShare.clear(s)
                            }
                            // 同一帧先用冻结封面盖住上层，再恢复底层页、卸载标记与各动画状态，最后才撤掉 NavHost 隐藏；
                            // 目标页在封面下面画稳 4 帧再撤封面，避免目标页首帧花屏闪一下。
                            containerReturnHold = true
                            topPagesCovered = false
                            containerTransition.keepUnderlying = false
                            predictiveSnapshot = null
                            predictiveClosing = false
                            predictiveTarget = null
                            swipeBack.snapTo(0f)
                            predictiveReturn.snapTo(0f)
                            if (!containerExit) pushSlideHost.suppressContent = false
                            if (suppressPredictiveExitRoute == exitingRoute) suppressPredictiveExitRoute = null
                            if (suppressPredictiveExitEntryId == exitingEntry?.id) suppressPredictiveExitEntryId = null
                            predictivePopped = false
                            repeat(4) { withFrameNanos { } }
                            // 更多弹窗的玻璃宿主在容器子页打开时被卸载，返回时才重新挂载：
                            // 刚挂载的前几帧只有空白玻璃或透明文字（玻璃层/内容层还没画齐），
                            // 等宿主真正画稳几帧再撤封面，避免撤封面瞬间闪一下透明菜单。
                            if (mePanelMorphHost.entry != null && mePanelMorphHost.drawnFrames < 4) {
                                withTimeoutOrNull(400) {
                                    while (mePanelMorphHost.drawnFrames < 4) {
                                        mePanelMorphHost.warmTick++
                                        withFrameNanos { }
                                    }
                                }
                            }
                            containerReturnHold = false
                            holdUnderlayFrame = null
                        } finally {
                            // 异常路径也不能把底层页面一直锁在隐藏/屏蔽状态。
                            if (nav.currentBackStackEntry?.destination?.route != exitingRoute) {
                                topPagesCovered = false
                                containerTransition.keepUnderlying = false
                                predictiveClosing = false
                                pushSlideHost.suppressContent = false
                                predictivePopped = false
                                containerReturnHold = false
                                holdUnderlayFrame = null
                            }
                        }
                    }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    if (!predictiveClosing) {
                        // 取消：浮层卡片用弹簧回到整屏；预测性返回协程已被取消，放进 NonCancellable 才能播完回弹。
                        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                            swipeBack.animateTo(0f, Motion.spec(Motion.PressRelease))
                            containerTransition.keepUnderlying = false
                        }
                    }
                    throw e
                }
            }
        }
        // 容器变换子页打开期间、以及预测性返回/返回按钮收回过渡期间：底层画“来源页”整页冻结快照，
        // 而不是 NavHost 下面那层顶层日历；等来源页重新上屏（suppressContent 解除、子页关闭）才撤掉。
        val containerUnderlay = isContainerChildRoute(route) || predictiveClosing ||
            predictivePopped || pushSlideHost.suppressContent || containerReturnHold
        val currentUnderlayFrame = entry?.id?.let { containerUnderlayFrames[it] }
        val underlayFrame = when {
            containerReturnHold -> holdUnderlayFrame
            containerUnderlay -> currentUnderlayFrame ?: holdUnderlayFrame
            else -> null
        }
        // 冻结封面（containerReturnHold）盖在最上层期间，下面不再画快照场景，而是露出真实目标页：
        // 环境底、顶部常驻页、真实弹窗宿主全部正常组合绘制，玻璃 backdrop 也在这几帧里录好，
        // 撤封面时直接露出已经画稳的真实页面，不再有“快照→空页→快照→真实页”的闪动。
        val snapshotSceneDrawn = containerUnderlay && !containerReturnHold
        // 底栏跟着容器收回交接：非弹窗来源（直接页面进入的子页）在收回后段随容器缩回淡入，
        // 并在封面期继续显示在快照上方，不能让底栏等页面切回后才突然补出场。
        val containerReturning = containerTransition.returning
        val returnSceneFrame = if (containerReturnHold) holdUnderlayFrame else (currentUnderlayFrame ?: holdUnderlayFrame)
        val canShowBottomBarOnReturn =
            containerReturning && returnSceneFrame?.dialogScene == ContainerDialogScene.None
        // 组件调试页弹窗 / 更多弹窗 → 子页：弹窗不消失，而是作为冻结来源场景留在容器页下面；
        // 返回落定后由返回封面短暂承接，再无缝交还给根布局顶层的真实弹窗宿主。
        val labDialogSceneActive = snapshotSceneDrawn && underlayFrame?.dialogScene == ContainerDialogScene.LabDialog
        val mePanelSceneActive = snapshotSceneDrawn && underlayFrame?.dialogScene == ContainerDialogScene.MePanel
        // 底部抽屉全屏时底页会缩小下沉，露出来的底层固定为纯黑，深浅色模式一致。
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (sheetHost.pageShrink > 0.001f) drawRect(Color.Black)
            }
        )
        if (containerUnderlay) {
            // 来源页整页冻结位图：画在页面层（会被录进 backdrop 的那层）之外，
            // 本帧先于页面层绘制，子页内容透明处、预测性返回缩卡、返回到来源的飞行途中看到的都是来源页。
            val frame = underlayFrame
            if (frame != null && !containerReturnHold) {
                // 整屏快照已包含来源页上的菜单弹窗/暗幕/底栏，直接整张铺底即可；
                // 若再叠加一层合成弹窗，会和快照里的弹窗/暗幕形成两层（多一重压暗、层次错位）。
                Box(Modifier.fillMaxSize().drawBehind { drawImage(frame.image) })
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer {
            val shrink = sheetHost.pageShrink.coerceIn(0f, 1f)
            if (shrink > 0.001f) {
                // mochi 底部面板同款：底页以顶边为原点缩到 0.93 倍、整体下移露出状态栏空间，顶部收成大圆角。
                val s = 1f - 0.07f * shrink
                scaleX = s
                scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                translationY = shrink * 22.dp.toPx()
                val corner = 32.dp * shrink
                shape = androidx.compose.foundation.shape.RoundedCornerShape(
                    topStart = corner, topEnd = corner, bottomStart = 0.dp, bottomEnd = 0.dp
                )
                clip = true
            }
        }.layerBackdrop(backdrop)) {
            if (!containerUnderlay || containerReturnHold) {
                AmbientBackground(dark, Modifier.fillMaxSize().layerBackdrop(ambientBackdrop))
            }
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    TopTabPagesHost(
                        dark = dark,
                        route = route,
                        visited = visitedTopTabs,
                        tabSlide = tabSlide,
                        pageHeader = pageHeader,
                        vm = vm,
                        nav = nav,
                        accountVm = accountVm,
                        accountState = accountState,
                        backupTabRequest = backupTabRequest,
                        onRequestedTabConsumed = { backupTabRequest = -1 },
                        workoutShare = workoutShare,
                        // 训练页（workout/{date}）常驻保留日历在底下：预测性返回缩卡时直接露出完整日历，不做整块停画。
                        covered = (containerUnderlay && !containerReturnHold) || (topPagesCovered && route != "workout/{date}" &&
                            swipeBack.value <= 0.001f && !containerTransition.keepUnderlying),
                        predictiveReveal = { swipeBack.value.coerceIn(0f, 1f) },
                        // 训练页也直接用冻结来源快照：快照里自带底栏，若继续画实时日历（底栏被隐藏）会盖掉快照里的底栏，
                        // 返回收缩全程底部缺一块，直到落定撤封面才补出来。
                        underlaySnapshotShown = containerUnderlay && !containerReturnHold && underlayFrame != null
                    )
                    // 日历→训练页容器表面（Container Transform 的「面」）：画在日历之上、训练页内容之下，
                    // 随 containerProgress 从源日期格/今日胶囊展开到全屏并淡出交还环境底；
                    // 进度只在绘制 lambda 里读取，逐帧不触发重组。
                    val containerSession = workoutShare.session
                    if (containerSession != null && containerSession.containerVisible) {
                        WorkoutShareContainer(containerSession, dark, colors.primary, Modifier.fillMaxSize())
                    }
                    // 预测性返回时背景压暗一层，缩小的子页卡片和底层页面之间形成层级/空间感；卡片本身在暗层之上不受影响。
                    Box(
                        Modifier.fillMaxSize().drawBehind {
                            val p = swipeBack.value.coerceIn(0f, 1f)
                            val close = if (predictiveClosing) predictiveReturn.value.coerceIn(0f, 1f) else 0f
                            val dim = 0.22f * p * (1f - close)
                            if (dim > 0.001f) {
                                // 全屏均匀压暗，不挖空底栏、不裁底部区域。
                                drawRect(Color.Black.copy(alpha = dim))
                            }
                        }
                    )
                    NavHost(
                        navController = nav,
                        startDestination = "calendar",
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            if (predictivePopped) {
                                // 已出栈但旧页还没从组合里移除：整层隐藏，避免卡片收好后旧子页又整屏露出来。
                                alpha = 0f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                clip = false
                                return@graphicsLayer
                            }
                            if (predictiveClosing && predictiveSnapshot != null) {
                                // 松手后的飞行阶段由静态卡片图接管，实时子页隐藏，只把它当已被移除处理。
                                alpha = 0f
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                clip = false
                                return@graphicsLayer
                            }
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                            alpha = 1f
                            clip = false
                            val p = swipeBack.value.coerceIn(0f, 1f)
                            val closing = predictiveClosing
                            if (p > 0.001f || closing) {
                                val w = size.width
                                val h = size.height
                                if (w > 1f && h > 1f) {
                                    val dir = if (swipeFromRight) -1f else 1f
                                    val s0 = 1f - 0.14f * p
                                    var left = w * (1f - s0) / 2f + w * 0.03f * p * dir
                                    var top = h * (1f - s0) / 2f
                                    var right = w * (1f + s0) / 2f + w * 0.03f * p * dir
                                    var bottom = h * (1f + s0) / 2f
                                    var visualCorner = 36.dp.toPx() * p
                                    var layerAlpha = 1f
                                    val t = if (closing) predictiveReturn.value.coerceIn(0f, 1f) else 0f
                                    if (closing && t > 0f) {
                                        val target = predictiveTarget
                                        if (target != null) {
                                            // 收回到点击进入的来源（日历日期格/今日胶囊 或 模板卡片）：位置、尺寸、圆角一起对齐。
                                            left += (target.bounds.left - left) * t
                                            top += (target.bounds.top - top) * t
                                            right += (target.bounds.right - right) * t
                                            bottom += (target.bounds.bottom - bottom) * t
                                            visualCorner += (target.cornerPx - visualCorner) * t
                                        } else {
                                            // 没有记录的来源页：原地再缩一点并淡出，不弹回整屏。
                                            val cx = (left + right) / 2f
                                            val cy = (top + bottom) / 2f
                                            val k = 1f - 0.18f * t
                                            val hw = (right - left) / 2f * k
                                            val hh = (bottom - top) / 2f * k
                                            left = cx - hw
                                            right = cx + hw
                                            top = cy - hh
                                            bottom = cy + hh
                                            layerAlpha = 1f - t
                                        }
                                    }
                                    // 训练页占位来源是又宽又扁的今日胶囊：实时页面收后半程会被压成一道细条，
                                    // 在收拢后段把实时内容淡掉，露出 canvas 里同底色卡片继续收回胶囊。
                                    if (closing && route == "workout/{date}") {
                                        layerAlpha = ((0.72f - t) / 0.32f).coerceIn(0f, 1f)
                                    }
                                    val sx = (right - left) / w
                                    val sy = (bottom - top) / h
                                    if (sx > 0.001f && sy > 0.001f) {
                                        scaleX = sx
                                        scaleY = sy
                                        translationX = (left + right) / 2f - w / 2f
                                        translationY = (top + bottom) / 2f - h / 2f
                                        // 先换算成缩放后的视觉圆角，再除以各轴缩放得到图层局部圆角，避免非等比缩小时圆角被拉变形。
                                        val localRx = (visualCorner / sx).coerceAtMost(w / 2f)
                                        val localRy = (visualCorner / sy).coerceAtMost(h / 2f)
                                        shape = PredictiveCloseShape(localRx, localRy)
                                        clip = true
                                        alpha = layerAlpha
                                    }
                                }
                            }
                        },
                        // 页面切换过渡（无回弹减速；时长与曲线见 Motion 的 Page* token）：
                        // - 顶部五页互切：由 TopTabPage 按点击方向整排轻推（旧页移出 + 新页反侧滑入并轻微淡入）。
                        //   这里的前向 enter 只提供一段无视觉变化的占位（PageTabHold），让 NavHost 在轻推期间保留旧页；
                        // - 进入任意沉浸页：新页整宽从右滑入（Motion.tweenPagePushIn），旧页保持静止被盖住（无视差）。
                        //   滑入由 ImmersivePage 自己驱动：首帧画完（含首次组合耗时）后才开始计时，NavHost 的
                        //   前向 enter 只提供一段无视觉变化的占位时长（PagePushHold），这期间旧页仍被保留在原位垫底；
                        //   占位结束 NavHost 才释放旧页；
                        // - 返回（popBackStack / 系统返回 / 沉浸页经 popUpTo 跳回顶部页）：当前页向右滑出，旧页静止露出；
                        // - 关闭动效（系统移除动画）时全部退回硬切。
                        enterTransition = {
                            when {
                                !transitionMotion -> EnterTransition.None
                                // 容器变换子页：来源页冻结快照（弹窗来源则是快照+弹窗场景）已经垫在底层，
                                // 旧来源页必须立刻移除，不能再按占位保留在 NavHost 里盖住底层场景（否则弹窗先消失）。
                                isContainerChildRoute(targetState.destination.route.orEmpty()) -> EnterTransition.None
                                targetState.destination.isTopLevelRoute() -> {
                                    if (tabSlide.active && initialState.destination.isTopLevelRoute()) {
                                        // 正向轻推 from→to：长占位让旧页陪完整段滑动；收尾回退（to→from）只短占位，
                                        // 0.99→1 肉眼无感，等 NavHost 真正切到 from 后再继续下一段
                                        if (initialState.destination.route == tabSlide.from &&
                                            targetState.destination.route == tabSlide.to
                                        ) {
                                            fadeIn(tween(tabHoldMs), initialAlpha = 0.99f)
                                        } else {
                                            fadeIn(tween(tabBackHoldMs), initialAlpha = 0.99f)
                                        }
                                    } else {
                                        EnterTransition.None
                                    }
                                }
                                else -> {
                                    // 注意 initialAlpha 不能写 1f：1→1 会被 Compose 当成空动画直接完成，NavHost 当帧就把旧页移除，
                                    // 滑入的新页底下就只剩根环境光（发空）。0.99→1 肉眼无感，但能让过渡真正占用 PagePushHold 的时长。
                                    fadeIn(tween(pushHoldMs), initialAlpha = 0.99f)
                                }
                            }
                        },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = {
                            if (initialState.id == suppressPredictiveExitEntryId ||
                                initialState.destination.route == suppressPredictiveExitRoute ||
                                isContainerChildRoute(initialState.destination.route.orEmpty())
                            ) {
                                // 容器变换子页的收回动画由 ContainerTransformPage 自己按同一进度画完，
                                // 出栈后不能再让 NavHost 把整张子页横向滑出盖在来源页上，否则落定后会再闪一下。
                                ExitTransition.None
                            } else {
                            val shareReverse = initialState.destination.route == "workout/{date}" &&
                                workoutShare.session?.let { it.reverseHold || it.reversedDone } == true
                            if (!transitionMotion ||
                                (initialState.destination.isTopLevelRoute() && targetState.destination.isTopLevelRoute())
                            ) {
                                ExitTransition.None
                            } else if (shareReverse) {
                                // 共享元素反向：训练页内容此刻已淡出，它的环境底与日历环境底完全相同，
                                // pop 当帧直接移除旧训练页，只留根布局的飞行标题 + 日历内容淡入。
                                // 不能再用占位把旧训练页留在日历上层——否则它虽不可见，里面的输入框/动作历史
                                // 入口仍在组合中并会截获点击，用户看到日历后立即点日期格就会误触旧训练页内容。
                                ExitTransition.None
                            } else {
                                slideOutHorizontally(Motion.tweenPagePopOut(systemAnimatorScale)) { (it * 0.30f).toInt() }
                            }
                            }
                        }
                    ) {
                    composable("calendar") { TopTabPlaceholder() }
                    composable(
                        "year/{year}",
                        arguments = listOf(navArgument("year") { type = NavType.IntType })
                    ) { back ->
                        val initialYear = back.arguments?.getInt("year") ?: java.time.LocalDate.now().year
                        ImmersivePage(dark, selfManagedTopChrome = true, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "year/$initialYear",
                                onPopBack = immediateContainerPop,
                                insets = com.fitnote.app.ui.components.ContainerTransformInsets.NavigationBarsOnly
                            ) {
                                YearCalendarScreen(
                                    vm = vm,
                                    nav = nav,
                                    initialYear = initialYear
                                )
                            }
                        }
                    }
                    composable("templates") { TopTabPlaceholder() }
                    composable("actions") { TopTabPlaceholder() }
                    composable("stats") { TopTabPlaceholder() }
                    composable("profile") { TopTabPlaceholder() }
                    composable("profile-backup") {
                        ImmersivePage(dark) {
                            BackupScreen(
                                vm, nav, accountVm, accountState, header = topHeader,
                                requestedTab = backupTabRequest.takeIf { it >= 0 },
                                onRequestedTabConsumed = { backupTabRequest = -1 }
                            )
                        }
                    }
                    composable("profile-body") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "profile-body",
                                onPopBack = immediateContainerPop
                            ) { BodyDataScreen(vm, nav) }
                        }
                    }
                    composable("profile-anniversaries") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "profile-anniversaries",
                                onPopBack = immediateContainerPop
                            ) { AnniversariesScreen(vm, nav) }
                        }
                    }
                    composable("profile-plan") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "profile-plan",
                                onPopBack = immediateContainerPop
                            ) { TrainingPlanScreen(vm, nav) }
                        }
                    }
                    composable("profile-settings") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "profile-settings",
                                onPopBack = immediateContainerPop
                            ) { SettingsScreen(vm, nav) }
                        }
                    }
                    composable("profile-rest-overlay") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "profile-rest-overlay",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                FloatingTimerSettingsScreen(onBack = back)
                            }
                        }
                    }
                    composable("account") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "account",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                AccountConnectionScreen(
                                    accountVm,
                                    onBack = back,
                                    onOpenCloudBackup = {
                                        backupTabRequest = 1
                                        nav.navigate("profile") {
                                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true; restoreState = true
                                        }
                                    }
                                )
                            }
                        }
                    }
                    composable("notifications") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "notifications",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                NotificationInboxRoute(
                                    session = accountState.session,
                                    vm = notificationVm,
                                    onBack = back,
                                    onLogin = { nav.navigate("account") { launchSingleTop = true } },
                                    onNavigate = { target ->
                                        when (target) {
                                            is NotificationTarget.TemplateShare -> nav.navigate(
                                                "template-sharing?focus=${target.recordId}" +
                                                    "&label=${android.net.Uri.encode(target.label.orEmpty())}"
                                            ) { launchSingleTop = true }
                                            is NotificationTarget.PlanShare -> nav.navigate(
                                                "plan-sharing?focus=${target.recordId}" +
                                                    "&label=${android.net.Uri.encode(target.label.orEmpty())}"
                                            ) { launchSingleTop = true }
                                            is NotificationTarget.Feedback -> nav.navigate(
                                                "feedback?focus=${target.feedbackId}"
                                            ) { launchSingleTop = true }
                                            is NotificationTarget.CloudBackup -> {
                                                backupTabRequest = 1
                                                nav.navigate("profile") {
                                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                                    launchSingleTop = true; restoreState = true
                                                }
                                            }
                                            NotificationTarget.InboxFallback -> Unit
                                        }
                                    }
                                )
                            }
                        }
                    }
                    composable(
                        "template-sharing?focus={focus}&label={label}",
                        arguments = listOf(
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("label") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { back ->
                        ImmersivePage(dark, selfManagedTopChrome = true, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "template-sharing",
                                onPopBack = immediateContainerPop,
                                insets = com.fitnote.app.ui.components.ContainerTransformInsets.NavigationBarsOnly
                            ) { pop ->
                                TemplateSharingRoute(
                                    accountState = accountState,
                                    onBack = pop,
                                    onLogin = { nav.navigate("account") { launchSingleTop = true } },
                                    initialFocusId = back.arguments?.getLong("focus")?.takeIf { it > 0L },
                                    initialFocusLabel = back.arguments?.getString("label").orEmpty()
                                )
                            }
                        }
                    }
                    composable(
                        "plan-sharing?autoPublish={autoPublish}&focus={focus}&label={label}",
                        arguments = listOf(
                            navArgument("autoPublish") { type = NavType.BoolType; defaultValue = false },
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("label") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { back ->
                        ImmersivePage(dark, selfManagedTopChrome = true, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "plan-sharing",
                                onPopBack = immediateContainerPop,
                                insets = com.fitnote.app.ui.components.ContainerTransformInsets.NavigationBarsOnly
                            ) { pop ->
                                com.fitnote.app.planshare.PlanSharingRoute(
                                    accountState = accountState,
                                    onBack = pop,
                                    onLogin = { nav.navigate("account") { launchSingleTop = true } },
                                    autoPublish = back.arguments?.getBoolean("autoPublish") == true,
                                    initialFocusId = back.arguments?.getLong("focus")?.takeIf { it > 0L },
                                    initialFocusLabel = back.arguments?.getString("label").orEmpty()
                                )
                            }
                        }
                    }
                    composable(
                        "feedback?focus={focus}",
                        arguments = listOf(
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L }
                        )
                    ) { back ->
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "feedback",
                                onPopBack = immediateContainerPop
                            ) { pop ->
                                FeedbackRoute(
                                    accountState = accountState.session,
                                    vm = feedbackVm,
                                    onBack = pop,
                                    onLogin = { nav.navigate("account") { launchSingleTop = true } },
                                    initialFocusId = back.arguments?.getLong("focus")?.takeIf { it > 0L }
                                )
                            }
                        }
                    }
                    composable("reminders") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "reminders",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                TrainingReminderScreen(reminderVm, vm, onBack = back)
                            }
                        }
                    }
                    composable("guide") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "guide",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                HelpGuideScreen(onBack = back)
                            }
                        }
                    }
                    composable("motion-demo") { ImmersivePage(dark) { MotionDemoScreen(onBack = { nav.popBackStack() }) } }
                    composable("ui-hierarchy-lab") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "ui-hierarchy-lab",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                UiHierarchyDemoScreen(onBack = back)
                            }
                        }
                    }
                    composable("dark-readability-lab") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "dark-readability-lab",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                DarkReadabilityDemoScreen(onBack = back)
                            }
                        }
                    }
                    composable("light-highlight-lab") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "light-highlight-lab",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                LightHighlightDemoScreen(onBack = back)
                            }
                        }
                    }
                    composable("component-lab") {
                        ImmersivePage(dark, containerTransform = true) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "component-lab",
                                onPopBack = immediateContainerPop
                            ) { back ->
                                ComponentLabScreen(
                                    onBack = back,
                                    onNavigate = { target -> nav.navigate(target) { launchSingleTop = true } }
                                )
                            }
                        }
                    }
                    composable(
                        "lab/container/{key}",
                        arguments = listOf(androidx.navigation.navArgument("key") {
                            type = androidx.navigation.NavType.StringType
                            defaultValue = ""
                        })
                    ) { back ->
                        val labKey = back.arguments?.getString("key").orEmpty()
                        // 组件调试页的容器变换测试子页：慢放倍率由调试页滑杆写入 ContainerLabMotion.scale，
                        // 业务页不包这层 Provider（恒 1×）；测试页与业务页共用同一个 ContainerTransformPage 引擎。
                        CompositionLocalProvider(
                            com.fitnote.app.ui.components.LocalContainerMotionScale provides ContainerLabMotion.scale
                        ) {
                            ImmersivePage(dark, containerTransform = true) {
                                LabContainerPage(
                                    sourceKey = labKey.takeIf { it.isNotEmpty() && it != "none" },
                                    onBack = immediateContainerPop
                                )
                            }
                        }
                    }
                    composable("day/{date}") { back ->
                        ImmersivePage(dark) {
                            DayDetailScreen(vm, nav, back.arguments?.getString("date").orEmpty())
                        }
                    }
                    composable("workout/{date}") { back ->
                        val workoutDate = back.arguments?.getString("date").orEmpty()
                        ImmersivePage(
                            dark,
                            selfManagedTopChrome = true,
                            containerTransform = true
                        ) {
                            com.fitnote.app.ui.components.ContainerTransformRoute(
                                sourceKey = "workout/$workoutDate",
                                onPopBack = immediateContainerPop,
                                insets = com.fitnote.app.ui.components.ContainerTransformInsets.NavigationBarsOnly,
                                solidReverse = true
                            ) {
                                WorkoutScreen(vm, nav, workoutDate)
                            }
                        }
                    }
                    composable("template/{id}") { back ->
                        ImmersivePage(dark, selfManagedTopChrome = true, containerTransform = true) {
                            TemplateDetailScreen(
                                vm = vm,
                                nav = nav,
                                id = back.arguments?.getString("id").orEmpty(),
                                onBack = immediateContainerPop
                            )
                        }
                    }
                    composable("action-history/{actionId}") { back ->
                        ImmersivePage(dark, containerTransform = true) {
                            ActionHistoryScreen(
                                actionId = back.arguments?.getString("actionId").orEmpty(),
                                onBack = immediateContainerPop
                            )
                        }
                    }
                }
            }
        }
        }
        // 返回封面统一画在最顶层（见文件末尾 UpdateDialogHost 之后），这里不再画非弹窗封面。
        // 底栏在容器子页打开/收回过程中由整屏来源快照里的底栏呈现，真实底栏不叠在快照上；
        // 返回落定进入封面期时（containerReturnHold）真实底栏无动画直接到位，被最顶层同一张封面盖住，
        // 等下面真实页面+真实底栏/弹窗都画稳后一次性撤封面，不会先缺底栏再补出来。
        // 进入子页当帧也直接无动画隐藏：不能用底栏默认的 fadeOut + slideOutVertically 退出动画，
        // 那会让底栏连同玻璃阴影整体往下挪一下再消失（从阴影位置能看出底栏在动）。
        val barSnap = containerUnderlay || containerReturnHold || enteringImmersive
        val barVisibleNow = ((!immersive && !enteringImmersive) || containerReturnHold) &&
            !returningFromImmersive && !predictivePopped
        AnimatedVisibility(
            visible = barVisibleNow,
            enter = if (barSnap) EnterTransition.None else fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 6 },
            exit = if (barSnap) ExitTransition.None else fadeOut(tween(120)) + slideOutVertically(tween(120)) { it / 6 },
            // ExitTransition.None 仍会多保留一帧内容绘制：底栏显隐改为外层 graphicsLayer alpha 立即归零，
            // 多出的那一帧真实底栏不会叠到快照底栏上（否则那一帧底栏玻璃/阴影双画、从菜单来时还不带菜单暗幕）。
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer {
                if (!barVisibleNow) {
                    alpha = 0f
                    return@graphicsLayer
                }
                if (containerReturnHold) {
                    alpha = 1f
                } else {
                    // 底栏跟着容器表面交接：前进时等容器铺到 75% 后再在最后 25% 淡出，返回时随容器收缩回到 75% 重新淡入；
                    // 都不再在起飞当帧突然消失。容器子页返回改由整屏快照承接底栏，这里只处理训练页共享元素会话。
                    val s = workoutShare.session
                    if (s != null && (s.forwardStarted || s.reversing) && !s.reversedDone) {
                        val p = s.containerProgress.value.coerceIn(0f, 1f)
                        alpha = ((1f - p) / 0.25f).coerceIn(0f, 1f)
                    } else alpha = 1f
                }
            }
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                // Progressive blur (tutorial shader) fades scrolling content into the background
                // behind the floating glass tab bar. Sibling of the recorded layer, so no self-draw.
                ProgressiveBlurFade(
                    backdrop = backdrop,
                    tint = colors.background,
                    tintIntensity = if (dark) 0.72f else 0.55f,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(132.dp)
                )
                val selectedTabIndex = tabs.indexOfFirst { (target, _) -> (pendingTopTab ?: route) == target }.coerceAtLeast(0)
                val onTabSelect: (Int) -> Unit = remember(requestTopTab) {
                    { index -> requestTopTab(tabs[index].first) }
                }
                LiquidBottomBar(
                    backdrop = backdrop,
                    tabs = liquidTabs,
                    selectedIndex = selectedTabIndex,
                    onSelect = onTabSelect,
                    modifier = Modifier.navigationBarsPadding()
                        .mochiGuideAnchor("guide-tabs")
                        .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 28.dp).height(72.dp),
                    // The bubble-pill look is now fixed on; the 气泡填充 preference only controls the
                    // training-page "上次第 N 组" history bubble.
                    pillEnabled = true,
                    useBackdrop = visualPlan.useBackdrop,
                    fallbackTint = colors.surface.copy(alpha = .97f),
                    dark = dark,
                    pillPositionOverride = null
                )
            }
        }
        // 转场期间（标题飞行/容器展开未完成、返回收回动画未结束）屏蔽全屏触摸：
        // 此时训练页可能正透明或正被移出，仍在组合树里的可点击元素会截获落在日历上的点击
        // （表现为「明明点的是日历格，却触发了训练页同位置的内容」）。等会话真正清理完才放行。
        val shareInputBlocking = shareSession?.let { s ->
            // 返回时只拦到收回动画播完（reversedDone）：那之后训练页已随 pop 移除、画面只剩在日历之上
            // 收尾的容器/标题浮层，触摸可以直接落到日历上，便于立刻再点一次重新进场；
            // 会话本身稍后由清理 effect 复位，不再连带多拦一段。
            (s.forwardStarted && !s.forwardCompleted) || (s.reversing && (!s.reversedDone || !s.screenDisposed))
        } == true
        if (shareInputBlocking) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                        }
                    }
                }
            )
        }
        // 训练页预测性返回松手后：不压扁实时页面，只画一块与训练页底色一致的圆角卡片从浮层位置收回今日胶囊。
        if (predictiveClosing && route == "workout/{date}") {
            val cardColor = MaterialTheme.colorScheme.background
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (w > 1f && h > 1f) {
                    val p = swipeBack.value.coerceIn(0f, 1f)
                    val dir = if (swipeFromRight) -1f else 1f
                    val s0 = 1f - 0.14f * p
                    var left = w * (1f - s0) / 2f + w * 0.03f * p * dir
                    var top = h * (1f - s0) / 2f
                    var right = w * (1f + s0) / 2f + w * 0.03f * p * dir
                    var bottom = h * (1f + s0) / 2f
                    var corner = 36.dp.toPx() * p
                    val t = predictiveReturn.value.coerceIn(0f, 1f)
                    val target = predictiveTarget
                    if (target != null) {
                        left += (target.bounds.left - left) * t
                        top += (target.bounds.top - top) * t
                        right += (target.bounds.right - right) * t
                        bottom += (target.bounds.bottom - bottom) * t
                        corner += (target.cornerPx - corner) * t
                    } else {
                        val cx = (left + right) / 2f
                        val cy = (top + bottom) / 2f
                        val k = 1f - 0.18f * t
                        val hw = (right - left) / 2f * k
                        val hh = (bottom - top) / 2f * k
                        left = cx - hw
                        right = cx + hw
                        top = cy - hh
                        bottom = cy + hh
                    }
                    val cardAlpha = if (target != null) ((1f - t) / 0.18f).coerceIn(0f, 1f) else 1f - t
                    if (cardAlpha > 0.001f && right - left > 1f && bottom - top > 1f) {
                        val rr = CornerRadius(corner.coerceAtLeast(0f), corner.coerceAtLeast(0f))
                        drawRoundRect(
                            color = cardColor.copy(alpha = cardAlpha),
                            topLeft = Offset(left, top),
                            size = Size(right - left, bottom - top),
                            cornerRadius = rr
                        )
                    }
                }
            }
        }
        // 预测性返回松手后的静态卡片图：从松手位置平滑收回到来源卡片/日历格（或淡出），避免重绘整张子页卡顿。
        val predictiveSnapNow = predictiveSnapshot
        if (predictiveSnapNow != null) {
            Canvas(Modifier.fillMaxSize()) {
                val t = predictiveReturn.value.coerceIn(0f, 1f)
                val from = predictiveSnapFrom
                val target = predictiveTarget
                var left = from.left
                var top = from.top
                var right = from.right
                var bottom = from.bottom
                var corner = predictiveSnapCorner
                var cardAlpha = 1f
                if (target != null) {
                    left += (target.bounds.left - left) * t
                    top += (target.bounds.top - top) * t
                    right += (target.bounds.right - right) * t
                    bottom += (target.bounds.bottom - bottom) * t
                    corner += (target.cornerPx - corner) * t
                    // 落点前 18% 淡出静态图，无缝交还给底下已经在原位的那张真实卡片/日历格。
                    cardAlpha = ((1f - t) / 0.18f).coerceIn(0f, 1f)
                } else {
                    val cx = (left + right) / 2f
                    val cy = (top + bottom) / 2f
                    val k = 1f - 0.18f * t
                    val hw = (right - left) / 2f * k
                    val hh = (bottom - top) / 2f * k
                    left = cx - hw
                    right = cx + hw
                    top = cy - hh
                    bottom = cy + hh
                    corner *= 1f - 0.2f * t
                    cardAlpha = 1f - t
                }
                if (cardAlpha > 0.001f && right - left > 1f && bottom - top > 1f) {
                    val rr = CornerRadius(corner.coerceAtLeast(0f), corner.coerceAtLeast(0f))
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                rect = Rect(left, top, right, bottom),
                                topLeft = rr,
                                topRight = rr,
                                bottomRight = rr,
                                bottomLeft = rr
                            )
                        )
                    }
                    clipPath(path) {
                        drawImage(
                            image = predictiveSnapNow,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(predictiveSnapNow.width, predictiveSnapNow.height),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(
                                (right - left).roundToInt().coerceAtLeast(1),
                                (bottom - top).roundToInt().coerceAtLeast(1)
                            ),
                            alpha = cardAlpha
                        )
                    }
                }
            }
        }
        // 组件调试页“弹窗菜单行”弹窗：挂在根布局，跨测试页路由保持同一份组成（不再随调试页销毁而消失）。
        if (ContainerLabDialogState.open) {
            GlassDialog(
                visible = true,
                onDismissRequest = { ContainerLabDialogState.open = false },
                maxWidth = 340.dp
            ) {
                LabContainerRowDialogContent(onNavigate = { target ->
                    nav.navigate(target) { launchSingleTop = true }
                })
            }
            // 点行进入测试页时把 entry 标成 instant，返回后宿主重新接管时直接落终态，不重播进场动画。
            SideEffect {
                if (ContainerLabDialogState.instant) dialogHost.markInstant()
            }
        }
        // 弹窗作为冻结来源场景时由底层/返回封面里的场景宿主绘制，这里不再叠一层顶层宿主。
        if (!labDialogSceneActive) GlassDialogHost(dialogHost)
        GlassMorphDialogHost(morphDialogHost)
        if (!mePanelSceneActive) GlassMorphDialogHost(mePanelMorphHost)
        GlassBubbleDialogHost(bubbleDialogHost)
        GlassMenuOverlayHost(menuOverlayHost)
        GlassSheetHost(sheetHost)
        com.fitnote.app.ui.components.FitToastHost()
        if (showMePanel) {
            CompositionLocalProvider(LocalGlassMorphDialog provides mePanelMorphHost) {
                MePanelDialog(
                    accountState = accountState,
                    dark = dark,
                    settings = settings,
                    autoBackupState = autoBackup,
                    notificationUnreadCount = notificationUnreadCount,
                    sourceBounds = headerMeBounds,
                    highlightedKey = null,
                    scrollState = mePanelScrollState,
                    onDismiss = { showMePanel = false },
                    onNavigate = { target ->
                        // 弹窗保持打开：导航后由根布局冻结成来源场景垫在容器页下面，返回时恢复原菜单现场（不加重启高亮标记）。
                        mePanelMorphHost.markInstant()
                        mePanelFrozen = true
                        mePanelHighlightKey = null
                        mePanelNavPending[0] = true
                        nav.navigate(target) { launchSingleTop = true }
                    },
                    onUpdateSettings = { transform -> vm.updateSettings(transform) },
                    onOpenAutoBackup = { rowBounds ->
                        autoBackupAnchor = rowBounds
                        showMePanel = false
                        showAutoBackupDialog = true
                    },
                    onCheckUpdate = {
                        showMePanel = false
                        com.fitnote.app.update.UpdateCenter.manualCheck(appContext)
                    }
                )
            }
        }
        if (showAutoBackupDialog) {
            GlassBubbleDialog(
                visible = true,
                sourceBounds = autoBackupAnchor,
                onDismissRequest = { showAutoBackupDialog = false },
                title = "",
                iconRes = null,
                maxWidth = 560.dp,
                verticalMargin = 24.dp,
                panelCornerRadius = 30.dp,
                anchorCornerRadius = 14.dp,
                anchorHole = false,
                content = {
                    AutoBackupSettingsDialogContent(
                        state = autoBackup,
                        onEnabledChange = { vm.setAutoBackupEnabled(it) },
                        onRetry = { vm.retryAutoBackupNow() },
                        onDismiss = { showAutoBackupDialog = false }
                    )
                }
            )
        }
        if (showFirstWorkoutGuide) {
            GlassDialog(visible = true, onDismissRequest = closeFirstWorkoutGuide) {
                FirstWorkoutGuideDialogContent(
                    dontShowAgain = guideDontShowAgain,
                    onDontShowAgainChange = { guideDontShowAgain = it },
                    onDismiss = closeFirstWorkoutGuide
                )
            }
        }
        // 备份导入确认弹窗必须画在根 Box 内（与其它弹窗宿主同层）：GlassDialog 依赖根层提供的
        // LocalGlassDialogHost，若放在 CompositionLocalProvider 之外会因宿主为空静默不显示（点“恢复”无反应）。
        if (pending != null) ImportDialog(vm, busy)
        UpdateDialogHost()
        // 容器变换返回落定后的冻结封面：必须画在所有页面/底栏/弹窗宿主之上，且直接用整屏来源快照
        // （含底栏、暗幕、菜单弹窗）盖住。下面真实目标页已经带着同一套底栏/弹窗先画稳几帧，
        // 撤封面时是“同一张画面 → 同一张真实画面”的逐像素交接，不再闪弹窗、闪底栏或透出子页页头。
        if (containerReturnHold) {
            val holdFrame = holdUnderlayFrame
            if (holdFrame != null) {
                Box(
                    Modifier.fillMaxSize()
                        .drawBehind { drawImage(holdFrame.image) }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        }
                )
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (immersive) 16.dp else 100.dp))
        // 共享元素飞行文字：绘制在 NavHost、底栏、弹层之上，从日历源文字一路变形到训练页顶栏标题。
        val flyingSession = workoutShare.session
        if (flyingSession != null && flyingSession.overlayVisible) {
            WorkoutShareOverlay(
                session = flyingSession,
                targetStyle = MaterialTheme.typography.titleLarge,
                targetColor = colors.onSurface,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
    }
    }
    }
}

/**
 * 容器变换的“弹窗来源场景”层：用来源页冻结快照铺底并录制为独立 backdrop，
 * 再把同一份玻璃弹窗以非交互、无进场动画的静态终态画在上面；
 * 容器页在它上面展开/收回时，弹窗始终留在底下自然被盖住和露出，不会先消失再出现。
 */
@Composable
private fun LabDialogSceneOverlay(
    snapshot: ImageBitmap,
    dialogHost: GlassDialogHostState,
    modifier: Modifier = Modifier,
    blockInput: Boolean = false
) {
    val sceneBackdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(sceneBackdrop)) {
            // 快照必须作为 layerBackdrop 的子节点绘制，才会被录进 sceneBackdrop 供弹窗玻璃采样
            // （写在同一个 Modifier 链的 drawBehind 里不会进入 backdrop）。
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawImage(snapshot) }
            )
        }
        CompositionLocalProvider(
            LocalGlassBackdrop provides sceneBackdrop,
            LocalSurfaceBackdrop provides sceneBackdrop
        ) {
            GlassDialogHost(
                state = dialogHost,
                modifier = Modifier.fillMaxSize(),
                interactive = false,
                skipIntro = true
            )
        }
        if (blockInput) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}

/**
 * 更多弹窗（GlassMorphDialog）作为容器变换来源场景时的静态层：
 * 用来源页冻结快照铺底并录成独立 backdrop，再把同一份液态滴出弹窗以非交互终态画在上面；
 * 容器页在它上面展开/收回时弹窗全程留在底下，返回后再交还顶层真实宿主。
 */
@Composable
private fun MePanelSceneOverlay(
    snapshot: ImageBitmap,
    morphDialogHost: GlassMorphDialogHostState,
    modifier: Modifier = Modifier,
    blockInput: Boolean = false
) {
    val sceneBackdrop = rememberLayerBackdrop()
    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(sceneBackdrop)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawImage(snapshot) }
            )
        }
        CompositionLocalProvider(
            LocalGlassBackdrop provides sceneBackdrop,
            LocalSurfaceBackdrop provides sceneBackdrop
        ) {
            GlassMorphDialogHost(
                state = morphDialogHost,
                modifier = Modifier.fillMaxSize(),
                interactive = false,
                skipIntro = true
            )
        }
        if (blockInput) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
            )
        }
    }
}

/** 根环境底的配色快照：AmbientBackground 与容器变换的展开表面共用同一份，保证两处逐像素同底。 */
private class AmbientPalette(
    val background: Color,
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val accentAlpha: Float,
    val dotColor: Color
)

@Composable
private fun rememberAmbientPalette(dark: Boolean): AmbientPalette {
    val background = MaterialTheme.colorScheme.background
    return remember(dark, background) {
        AmbientPalette(
            background = background,
            primary = if (dark) DarkAmbientBlue else LightAmbientBlue,
            secondary = if (dark) DarkAmbientCyan else LightAmbientCyan,
            accent = if (dark) Color(0xFF3A2166) else Color(0xFFD9D4FF),
            accentAlpha = if (dark) .55f else .50f,
            dotColor = if (dark) Color.White.copy(alpha = .075f) else Color(0xFF1B2A4A).copy(alpha = .065f)
        )
    }
}

@Composable
private fun AmbientBackground(dark: Boolean, modifier: Modifier = Modifier) {
    val palette = rememberAmbientPalette(dark)
    Canvas(modifier) { drawAmbient(palette) }
}

/** 根环境底的实际绘制：底色 + 三团径向光 + 点阵（容器表面也复用这一份，保证与目的页底图完全一致）。 */
private fun DrawScope.drawAmbient(palette: AmbientPalette) {
    // iOS 风格纯色底：去掉原来的三团彩色光晕与点阵，浅色 #F2F2F7 / 深色 #000000。
    drawRect(palette.background)
}

/**
 * 日历→训练页的容器表面（Container Transform 的「面」）：把与根环境底逐像素一致的底图，
 * 裁进一个从源日期格/今日胶囊矩形补间到全屏的圆角窗口里（[ShareSession.containerProgress] 驱动）。
 * 颜色与目的页/根底完全一致，只有形状在变，所以不会出现不同颜色的色块闪烁；
 * 首尾各 8% 进度淡入/淡出，避免起点叠副本感与反向落位闪烁。进度只在绘制/图层 lambda 里读，不逐帧重组。
 */
@Composable
private fun WorkoutShareContainer(session: ShareSession, dark: Boolean, rimColor: Color, modifier: Modifier = Modifier) {
    val container = session.source.container ?: return
    val palette = rememberAmbientPalette(dark)
    Box(
        modifier.graphicsLayer {
            val p = session.containerProgress.value.coerceIn(0f, 1f)
            alpha = (p / 0.04f).coerceIn(0f, 1f)
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = session.containerProgress.value.coerceIn(0f, 1f)
            // 正向落定后训练页环境底已在上面接管（底图同源），容器不用再画；反向收回期间保持可画。
            if (p >= 0.999f && !session.reversing) return@Canvas
            val src = container.bounds
            val w = size.width
            val h = size.height
            val left = src.left * (1f - p)
            val top = src.top * (1f - p)
            val right = src.right + (w - src.right) * p
            val bottom = src.bottom + (h - src.bottom) * p
            val rw = (right - left).coerceAtLeast(0f)
            val rh = (bottom - top).coerceAtLeast(0f)
            if (rw <= 0.5f || rh <= 0.5f) return@Canvas
            val radius = (container.cornerPx * (1f - p)).coerceIn(0f, minOf(rw, rh) * 0.5f)
            val round = RoundRect(Rect(left, top, right, bottom), CornerRadius(radius, radius))
            val path = Path().apply { addRoundRect(round) }
            clipPath(path) { drawAmbient(palette) }
        }
    }
}

@Composable
private fun ImportDialog(vm: FitNoteViewModel, busy: Boolean) {
    val p by vm.pendingImport.collectAsStateWithLifecycle()
    val value = p ?: return
    GlassAlert(onDismissRequest = { if (!busy) vm.cancelImport() }, title = { Text("确认导入这份备份？") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("文件日期键 ${value.summary.rawDayKeys} · 有效日 ${value.summary.days}")
            Text("当前动作 ${value.summary.actions} · 模板 ${value.summary.templates}")
            Text("组记录 ${value.summary.entries} · 阶段 ${value.summary.stages} · 历史归档动作 ${value.summary.archivedActions}")
            if (value.summary.ignoredEmptyDays > 0) {
                Text("忽略 ${value.summary.ignoredEmptyDays} 个只有废弃字段或没有训练事实的日期；它们不计入有效日。", color = MaterialTheme.colorScheme.primary)
            }
            if (value.summary.ignoredLegacyFields.isNotEmpty()) Text("已下线的旧字段不会恢复：${value.summary.ignoredLegacyFields.joinToString().take(120)}")
            Text(
                if (value.summary.isFull) {
                    "覆盖会一次替换本机训练及其兼容资料；合并按日期覆盖同一天，保留文件外日期，并合并分类。训练偏好、计划与统计基线有值时以文件为准。"
                } else {
                    "这是增量备份：导入始终按日期合并，同一天由文件事实覆盖，文件外日期保留；不会用文件外的空白删除本机日期。"
                }
            )
        }
    }, confirmButton = {
        Row {
            TextButton(onClick = { vm.confirmImport(false) }, enabled = !busy) {
                Text(if (value.summary.isFull) "合并" else "合并增量")
            }
            if (value.summary.isFull) {
                Button(onClick = { vm.confirmImport(true) }, enabled = !busy) { Text("覆盖恢复") }
            }
        }
    }, dismissButton = { TextButton(onClick = vm::cancelImport, enabled = !busy) { Text("取消") } })
}

















