package com.fitnote.app.platform

import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import com.fitnote.app.MainActivity
import com.fitnote.app.data.ThemeModeCache
import kotlin.math.hypot
import kotlin.math.roundToInt

/** The three liquid-glass display styles for the rest countdown floating window. */
enum class OverlayTimerStyle(val key: String, val title: String, val subtitle: String) {
    BASIC("basic", "基础样式", "最简、最省事的样式。"),
    CARD("card", "卡片样式", "信息更完整。"),
    BALL("ball", "悬浮球样式", "更小更紧凑。");

    companion object {
        fun fromKey(raw: String?): OverlayTimerStyle =
            entries.firstOrNull { it.key == raw } ?: BASIC
    }
}

/** 悬浮窗尺寸：玻璃本体尺寸 + 四周留给柔和投影/外发光的透明留白。 */
object OverlayTimerMetrics {
    const val SHADOW_PAD_DP = 8f

    /**
     * 悬浮窗整体视觉缩放。三种样式的玻璃尺寸、投影留白、字号、描边、圆环全部按同一比例等比缩放：
     * 1.0 为最初原始尺寸，0.5 为缩小一半；现在取 0.625（在缩小一半的基础上再放大 25%），
     * 原有比例、圆角与液态玻璃质感保持不变。
     */
    const val VISUAL_SCALE = 0.625f

    /** 未缩放前的玻璃逻辑尺寸（dp），绘制时在这个坐标系里画，再由画布统一乘以 [VISUAL_SCALE]。 */
    fun glassWidthDp(style: OverlayTimerStyle): Float = when (style) {
        OverlayTimerStyle.BASIC -> 166f
        OverlayTimerStyle.CARD -> 234f
        OverlayTimerStyle.BALL -> 114f
    }

    fun glassHeightDp(style: OverlayTimerStyle): Float = when (style) {
        OverlayTimerStyle.BASIC -> 58f
        OverlayTimerStyle.CARD -> 158f
        OverlayTimerStyle.BALL -> 114f
    }

    /** 实际窗口尺寸（dp，已乘 [VISUAL_SCALE]）：玻璃本体 + 四周投影留白。 */
    fun widthDp(style: OverlayTimerStyle): Float =
        (glassWidthDp(style) + SHADOW_PAD_DP * 2f) * VISUAL_SCALE

    fun heightDp(style: OverlayTimerStyle): Float =
        (glassHeightDp(style) + SHADOW_PAD_DP * 2f) * VISUAL_SCALE

    /** 实际投影留白（dp，已乘 [VISUAL_SCALE]）。 */
    const val SCALED_SHADOW_PAD_DP = SHADOW_PAD_DP * VISUAL_SCALE
}

object RestOverlayContract {
    const val EXTRA_OPEN_REST_COUNTDOWN = "com.fitnote.extra.OPEN_REST_COUNTDOWN"

    /** 这次休息计时所属的训练日期（yyyy-MM-dd），从悬浮窗点回 App 时定位到对应的训练页。 */
    const val EXTRA_REST_WORKOUT_DATE = "com.fitnote.extra.REST_WORKOUT_DATE"
}

/**
 * 记录当前休息计时所属的训练日期（SharedPreferences，不动 Room 表结构）。
 * 休息结束后的“再来一组”、±10 秒调整都不会改写它；只有新一次开始休息才会刷新。
 */
object RestTimerMeta {
    private const val PREFS = "fitnote_rest_timer_meta"
    private const val KEY_WORKOUT_DATE = "workout_date"
    private val DATE_REGEX = Regex("\\d{4}-\\d{2}-\\d{2}")

    fun saveWorkoutDate(context: Context, date: String?) {
        val clean = date?.trim()?.takeIf { DATE_REGEX.matches(it) } ?: return
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_WORKOUT_DATE, clean).apply()
    }

    fun workoutDate(context: Context): String? =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_WORKOUT_DATE, null)
            ?.takeIf { DATE_REGEX.matches(it) }
}

/** 悬浮窗玻璃跟随 App 的深浅主题：深色主题用烟熏深玻璃，浅色主题用清透白玻璃。 */
fun isAppDarkTheme(context: Context): Boolean {
    return when (ThemeModeCache(context).readOrDefault()) {
        "dark" -> true
        "light" -> false
        else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
}

/** Persisted preferences for the floating rest countdown (kept out of Room to avoid a schema change). */
class RestOverlayPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext
        .getSharedPreferences("fitnote_rest_overlay", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ENABLED, value).apply()

    var style: OverlayTimerStyle
        get() = OverlayTimerStyle.fromKey(prefs.getString(KEY_STYLE, null))
        set(value) = prefs.edit().putString(KEY_STYLE, value.key).apply()

    /** 0 = docked to the left screen edge, 1 = docked to the right edge. */
    var dockSide: Int
        get() = prefs.getInt(KEY_SIDE, 1)
        set(value) = prefs.edit().putInt(KEY_SIDE, value).apply()

    /** Last vertical position in pixels, or -1 when nothing was saved yet. */
    var posY: Int
        get() = prefs.getInt(KEY_Y, -1)
        set(value) = prefs.edit().putInt(KEY_Y, value).apply()

    fun canDrawOverlay(): Boolean = Settings.canDrawOverlays(appContext)

    private companion object {
        const val KEY_ENABLED = "enabled"
        const val KEY_STYLE = "style"
        const val KEY_SIDE = "dock_side"
        const val KEY_Y = "pos_y"
    }
}

/**
 * Owns the system overlay window used for the rest-timer countdown. Runs entirely on the main
 * thread; callers may invoke it from any thread.
 *
 * - Shown while the rest timer is running and FitNote is in the background (when enabled + permission granted).
 * - Hidden whenever FitNote returns to the foreground or the timer is stopped.
 * - When the countdown reaches zero it flips to the "休息结束" state in place and dismisses itself
 *   after [FINISHED_DISPLAY_MS].
 */
object FloatingTimerOverlay {
    const val FINISHED_DISPLAY_MS = 8_000L
    private const val TICK_INTERVAL_MS = 220L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowView: FloatingTimerView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var attachedContext: Context? = null
    private var state: OverlayState? = null
    private var ticker: Runnable? = null
    private var autoHide: Runnable? = null
    private var snapAnimator: ValueAnimator? = null

    private data class OverlayState(
        var endAt: Long,
        var durationSeconds: Int,
        var label: String,
        var style: OverlayTimerStyle,
        var finished: Boolean = false,
        var finishedShownAt: Long = 0L
    )

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
    }

    fun isShowingFinished(): Boolean = state?.finished == true

    fun showRunning(
        context: Context,
        endAt: Long,
        durationSeconds: Int,
        label: String,
        style: OverlayTimerStyle
    ) = onMain {
        val app = context.applicationContext
        if (!Settings.canDrawOverlays(app)) return@onMain
        if (endAt <= System.currentTimeMillis()) return@onMain
        cancelAutoHide()
        if (windowView != null && state?.style != style) removeInternal()
        if (windowView == null) {
            val prefs = RestOverlayPrefs(app)
            val view = FloatingTimerView(app, prefs, object : FloatingTimerView.Callbacks {
                override fun onTap() {
                    openAppCountdown(app)
                    hide()
                }

                override fun onDragStart() {
                    snapAnimator?.cancel()
                    snapAnimator = null
                }

                override fun onDragBy(dx: Float, dy: Float) {
                    moveWindowBy(app, dx, dy)
                }

                override fun onDragEnd() {
                    snapToEdgeAndPersist(app)
                }
            })
            view.configure(style, finished = false, remainingSeconds = ceilSeconds(endAt), totalSeconds = durationSeconds, label = label)
            view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val params = buildLayoutParams(app, view, prefs)
            val wm = app.getSystemService(WindowManager::class.java)
            try {
                wm.addView(view, params)
            } catch (_: Throwable) {
                return@onMain
            }
            windowView = view
            layoutParams = params
            attachedContext = app
        }
        state = OverlayState(endAt, durationSeconds.coerceAtLeast(1), label, style, finished = false)
        applyToView()
        startTicker()
    }

    /** Flips the visible overlay into the "休息结束" state and schedules its auto-dismiss. */
    fun markFinished(context: Context) = onMain {
        val st = state ?: return@onMain
        if (windowView == null || st.finished) return@onMain
        st.finished = true
        st.finishedShownAt = System.currentTimeMillis()
        applyToView()
        scheduleAutoHide()
    }

    fun hide() = onMain { removeInternal() }

    /** Hides the overlay only when it is still showing the running state (keeps the 8s finished state). */
    fun hideRunning() = onMain {
        if (state?.finished != true) removeInternal()
    }

    private fun removeInternal() {
        cancelAutoHide()
        ticker?.let(mainHandler::removeCallbacks)
        ticker = null
        snapAnimator?.cancel()
        snapAnimator = null
        val view = windowView
        val ctx = attachedContext
        if (view != null && ctx != null) {
            runCatching { ctx.getSystemService(WindowManager::class.java).removeViewImmediate(view) }
        }
        windowView = null
        layoutParams = null
        attachedContext = null
        state = null
    }

    private fun startTicker() {
        ticker?.let(mainHandler::removeCallbacks)
        val runnable = object : Runnable {
            override fun run() {
                val st = state ?: return
                if (windowView == null) return
                if (!st.finished && System.currentTimeMillis() >= st.endAt) {
                    st.finished = true
                    st.finishedShownAt = System.currentTimeMillis()
                    applyToView()
                    scheduleAutoHide()
                } else {
                    applyToView()
                }
                mainHandler.postDelayed(this, TICK_INTERVAL_MS)
            }
        }
        ticker = runnable
        mainHandler.post(runnable)
    }

    private fun scheduleAutoHide() {
        cancelAutoHide()
        val st = state ?: return
        val delay = (st.finishedShownAt + FINISHED_DISPLAY_MS - System.currentTimeMillis()).coerceAtLeast(0L)
        val runnable = Runnable { removeInternal() }
        autoHide = runnable
        mainHandler.postDelayed(runnable, delay)
    }

    private fun cancelAutoHide() {
        autoHide?.let(mainHandler::removeCallbacks)
        autoHide = null
    }

    private fun applyToView() {
        val st = state ?: return
        val view = windowView ?: return
        val remaining = if (st.finished) 0 else ceilSeconds(st.endAt)
        // 悬浮窗固定使用深色烟熏液态玻璃样式，不再跟随 App 主题切换。
        view.configure(st.style, st.finished, remaining, st.durationSeconds, st.label)
    }

    private fun ceilSeconds(endAt: Long): Int =
        (((endAt - System.currentTimeMillis()).coerceAtLeast(0L) + 999L) / 1000L).toInt()

    private fun buildLayoutParams(
        app: Context,
        view: FloatingTimerView,
        prefs: RestOverlayPrefs
    ): WindowManager.LayoutParams {
        val density = app.resources.displayMetrics.density
        val metrics = app.resources.displayMetrics
        val w = view.measuredWidth
        val h = view.measuredHeight
        // 玻璃本体（不含投影留白）离屏幕边缘 12dp。
        val margin = ((12f - OverlayTimerMetrics.SCALED_SHADOW_PAD_DP) * density).roundToInt().coerceAtLeast(0)
        val x = if (prefs.dockSide == 0) margin else (metrics.widthPixels - w - margin).coerceAtLeast(margin)
        val savedY = prefs.posY
        val y = if (savedY >= 0) {
            savedY.coerceIn(0, (metrics.heightPixels - h).coerceAtLeast(0))
        } else {
            (metrics.heightPixels * 0.24f).toInt().coerceAtLeast(0)
        }
        val params = WindowManager.LayoutParams(
            w,
            h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = x
        params.y = y
        // 这里刻意不使用 FLAG_BLUR_BEHIND / setBlurBehindRadius：
        // 该标志的官方语义是“模糊窗口背后的整屏”，并不是只模糊窗口自身区域；
        // 实测在小米 HyperOS 上还表现为：刚弹出时不模糊，一拖动就整屏糊掉，并且模糊层会把
        // 悬浮窗之外的触摸全部吃掉（屏幕划不动）。所以悬浮窗改为 100% 自绘液态玻璃：
        // 通透玻璃底 + 镜面高光 + 斜向反光带 + 内圈折射高光 + 外圈描边 + 柔和投影，
        // 外观对齐 App 内的 GlassDialog，且各机型表现一致、不影响触摸。
        return params
    }

    private fun moveWindowBy(app: Context, dx: Float, dy: Float) {
        val params = layoutParams ?: return
        val view = windowView ?: return
        val metrics = app.resources.displayMetrics
        val minVisible = (30 * metrics.density).roundToInt()
        params.x = (params.x + dx.roundToInt()).coerceIn(-(view.width - minVisible), metrics.widthPixels - minVisible)
        params.y = (params.y + dy.roundToInt()).coerceIn(0, (metrics.heightPixels - view.height).coerceAtLeast(0))
        runCatching { app.getSystemService(WindowManager::class.java).updateViewLayout(view, params) }
    }

    private fun snapToEdgeAndPersist(app: Context) {
        val params = layoutParams ?: return
        val view = windowView ?: return
        val wm = app.getSystemService(WindowManager::class.java)
        val metrics = app.resources.displayMetrics
        // 贴边时让玻璃本体（而不是含投影留白的窗口）离屏幕边缘 12dp。
        val margin = (12 * metrics.density).roundToInt() - (OverlayTimerMetrics.SCALED_SHADOW_PAD_DP * metrics.density).roundToInt()
        val center = params.x + view.width / 2f
        val side = if (center < metrics.widthPixels / 2f) 0 else 1
        val targetX = if (side == 0) margin else (metrics.widthPixels - view.width - margin).coerceAtLeast(margin)
        RestOverlayPrefs(app).apply {
            dockSide = side
            posY = params.y
        }
        val startX = params.x
        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 180L
            addUpdateListener { anim ->
                val x = anim.animatedValue as Int
                params.x = x
                runCatching { wm.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun openAppCountdown(app: Context) {
        val intent = Intent(app, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(RestOverlayContract.EXTRA_OPEN_REST_COUNTDOWN, true)
            // 用“开始这次休息时所在的训练日期”，而不是点按那一刻的今天：
            // 跨零点训练的休息计时如果在第二天凌晨点悬浮窗，之前会错误跳到第二天的“安排训练”页。
            RestTimerMeta.workoutDate(app)?.let { putExtra(RestOverlayContract.EXTRA_REST_WORKOUT_DATE, it) }
        }
        runCatching { app.startActivity(intent) }
    }
}

/**
 * Custom hardware-accelerated view that renders the three liquid-glass styles.
 *
 * 视觉对齐 App 内的 GlassDialog（kyant backdrop 的玻璃对话框）：清透的半透明玻璃底、镜面高光、
 * 内圈折射高光、外圈描边与柔和投影；跟随 App 深浅主题切换“白透玻璃”与“烟熏深玻璃”。
 */
internal class FloatingTimerView(
    context: Context,
    private val prefs: RestOverlayPrefs,
    private val callbacks: Callbacks
) : View(context) {
    interface Callbacks {
        fun onTap()
        fun onDragStart()
        fun onDragBy(dx: Float, dy: Float)
        fun onDragEnd()
    }

    private val density = context.resources.displayMetrics.density
    private val scaledDensity = context.resources.displayMetrics.scaledDensity
    private fun dp(value: Float) = value * density
    private fun sp(value: Float) = value * scaledDensity
    private fun withAlpha(color: Int, alpha: Float): Int =
        (color and 0x00FFFFFF) or ((alpha.coerceIn(0f, 1f) * 255f).roundToInt() shl 24)

    private var style = OverlayTimerStyle.BASIC
    private var finished = false
    private var remainingSeconds = 0
    private var totalSeconds = 90
    private var actionLabel = ""

    /** 悬浮窗只做深色烟熏液态玻璃样式（视觉观感最好），不再跟随 App 深浅主题切换。 */
    private val dark = true

    // ---- 主题配色（浅色主题=白透玻璃+深色字；深色主题=烟熏玻璃+白字） ----
    private val ink: Int get() = if (dark) 0xF2FFFFFF.toInt() else 0xFF0B1626.toInt()
    private val inkSoft: Int get() = if (dark) 0xC4FFFFFF.toInt() else 0xA60B1626.toInt()
    private val accentColor: Int
        get() = if (finished) {
            if (dark) 0xFF34C759.toInt() else 0xFF0B8A44.toInt()
        } else {
            if (dark) 0xFF3EA8FF.toInt() else 0xFF0566E0.toInt()
        }
    private val accentLight: Int
        get() = if (finished) {
            if (dark) 0xFF7CE495.toInt() else 0xFF4FD184.toInt()
        } else {
            if (dark) 0xFF7EC4FF.toInt() else 0xFF58A8FF.toInt()
        }
    private val timerInk: Int get() = if (dark) Color.WHITE else accentColor
    private val trackColor: Int get() = if (dark) 0x2EFFFFFF else 0x1F0B1626
    private val chipFillColor: Int get() = if (dark) 0x24FFFFFF else 0x140B1626
    private val chipStrokeColor: Int get() = if (dark) 0x33FFFFFF else 0x1F0B1626

    // 玻璃底色（通透感优先：浅色主题约 40%~62% 不透明度，深色主题约 37%~55%，背景直接透出来）
    private val bodyTop: Int get() = if (dark) 0x8C1A1E26.toInt() else 0x9EFFFFFF.toInt()
    private val bodyMid: Int get() = if (dark) 0x5E13161D.toInt() else 0x6BF2F7FF.toInt()
    private val bodyBottom: Int get() = if (dark) 0x7015191F.toInt() else 0x7AFFFFFF.toInt()
    private val sheenTop: Int get() = if (dark) 0x40FFFFFF else 0x59FFFFFF
    private val bandColor: Int get() = if (dark) 0x26FFFFFF else 0x40FFFFFF
    private val bottomGlow: Int get() = if (dark) 0x26FFFFFF else 0x40FFFFFF
    private val innerShadowEnd: Int get() = if (dark) 0x59000000 else 0x240F2A4F
    private val beadAlpha: Float get() = if (dark) 0.36f else 0.55f
    private val outerRimColors: IntArray
        get() = if (dark) intArrayOf(0xF2FFFFFF.toInt(), 0x59FFFFFF, 0x40FFFFFF)
        else intArrayOf(0xFFFFFFFF.toInt(), 0x6BFFFFFF, 0x4D152C4A)
    private val innerRimColors: IntArray
        get() = if (dark) intArrayOf(0xB3FFFFFF.toInt(), 0x14FFFFFF, 0x4DFFFFFF)
        else intArrayOf(0xE6FFFFFF.toInt(), 0x24FFFFFF, 0x73FFFFFF)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val beadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.2f)
    }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
    }
    private val innerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.4f)
    }
    private val regularText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val boldText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val chipFillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chipStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringTrackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(6f)
        strokeCap = Paint.Cap.ROUND
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(6f)
        strokeCap = Paint.Cap.ROUND
    }
    private val glassPath = Path()

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    /**
     * 是否接收触摸。悬浮窗窗口里为 true（可点按、拖动）；
     * 设置页里作为样式预览嵌进 Compose 时必须为 false，否则它会吃掉落在预览本体上的点击，
     * 导致外层样式卡片收不到点击事件（表现为只有点卡片空白处才能选中）。
     */
    var interactive: Boolean = true

    fun configure(
        newStyle: OverlayTimerStyle,
        finished: Boolean,
        remainingSeconds: Int,
        totalSeconds: Int,
        label: String
    ) {
        val styleChanged = this.style != newStyle
        this.style = newStyle
        this.finished = finished
        this.remainingSeconds = remainingSeconds.coerceAtLeast(0)
        this.totalSeconds = totalSeconds.coerceAtLeast(1)
        this.actionLabel = label
        if (styleChanged) requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = dp(OverlayTimerMetrics.widthDp(style)).roundToInt()
        val height = dp(OverlayTimerMetrics.heightDp(style)).roundToInt()
        setMeasuredDimension(width, height)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && hypot(event.rawX - downRawX, event.rawY - downRawY) > touchSlop) {
                    dragging = true
                    callbacks.onDragStart()
                }
                if (dragging) {
                    callbacks.onDragBy(event.rawX - lastRawX, event.rawY - lastRawY)
                }
                lastRawX = event.rawX
                lastRawY = event.rawY
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    callbacks.onDragEnd()
                } else {
                    performClick()
                    callbacks.onTap()
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                if (dragging) callbacks.onDragEnd()
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        // 整套绘制都在“未缩放逻辑坐标系”里进行，再通过画布统一缩放 VISUAL_SCALE：
        // 玻璃尺寸、圆角、投影、描边、字号、圆环全部等比缩小，视觉比例与质感完全不变。
        val scale = OverlayTimerMetrics.VISUAL_SCALE
        val logicalWidth = width / scale
        val logicalHeight = height / scale
        canvas.save()
        canvas.scale(scale, scale)
        val pad = dp(OverlayTimerMetrics.SHADOW_PAD_DP)
        val g = RectF(pad, pad, logicalWidth - pad, logicalHeight - pad)
        when (style) {
            OverlayTimerStyle.BASIC -> drawBasic(canvas, g, g.height() / 2f)
            OverlayTimerStyle.CARD -> drawCard(canvas, g, dp(28f))
            OverlayTimerStyle.BALL -> drawBall(canvas, g, g.width() / 2f)
        }
        canvas.restore()
    }

    /**
     * 自绘液态玻璃本体：柔和投影 → 通透玻璃底 → 镜面雾面高光 → 斜向油膜反光带 → 左上镜面光斑 →
     * 底部内侧反光 → 底部内沿厚度暗部 → 内圈折射高光 → 外圈描边。
     */
    private fun drawGlass(canvas: Canvas, g: RectF, radius: Float) {
        val w = g.width()
        val h = g.height()

        // 0) 柔和投影：画在玻璃外侧的留白里，让玻璃片像浮在桌面之上。
        val shadowBase = if (dark) 0.085f else 0.06f
        val layers = 5
        for (i in layers downTo 1) {
            val t = i.toFloat() / layers
            val spread = dp(1.1f) * i
            val dy = dp(2.2f) * (0.4f + 0.6f * t)
            shadowPaint.color = withAlpha(0xFF000000.toInt(), shadowBase * (1f - t * 0.75f))
            canvas.drawRoundRect(
                g.left - spread,
                g.top - spread * 0.45f + dy,
                g.right + spread,
                g.bottom + spread * 0.8f + dy,
                radius + spread,
                radius + spread,
                shadowPaint
            )
        }

        // 1) 玻璃底色
        fillPaint.shader = LinearGradient(
            g.left, g.top, g.left, g.bottom,
            intArrayOf(bodyTop, bodyMid, bodyBottom),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(g, radius, radius, fillPaint)

        glassPath.reset()
        glassPath.addRoundRect(g, radius, radius, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(glassPath)

        // 2) 上半部镜面雾面高光
        fillPaint.shader = LinearGradient(
            g.left, g.top, g.left, g.top + h * 0.52f,
            intArrayOf(sheenTop, 0x00FFFFFF),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(g.left, g.top, g.right, g.top + h * 0.52f, fillPaint)

        // 3) 斜向油膜反光带（左上 → 右下），让玻璃有“液态”的流动反光
        fillPaint.shader = LinearGradient(
            g.left, g.top, g.right, g.bottom,
            intArrayOf(0x00FFFFFF, bandColor, 0x00FFFFFF),
            floatArrayOf(0.02f, 0.2f, 0.52f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(g.left, g.top, g.right, g.bottom, fillPaint)

        // 4) 左上角镜面光斑（被压扁的椭圆高光点，模拟镜片反射的灯光）
        val beadR = w * 0.34f
        beadPaint.shader = RadialGradient(
            0f, 0f, beadR,
            intArrayOf(withAlpha(0xFFFFFFFF.toInt(), beadAlpha), 0x00FFFFFF),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.save()
        canvas.translate(g.left + w * 0.22f, g.top + h * 0.14f)
        canvas.scale(1f, 0.4f)
        canvas.drawCircle(0f, 0f, beadR, beadPaint)
        canvas.restore()

        // 5) 底部内侧反光
        fillPaint.shader = LinearGradient(
            g.left, g.bottom - h * 0.42f, g.left, g.bottom,
            intArrayOf(0x00FFFFFF, bottomGlow),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(g.left, g.bottom - h * 0.42f, g.right, g.bottom, fillPaint)

        // 6) 底部内沿暗部：给玻璃加出厚度感
        val insetShadow = dp(2f)
        innerShadowPaint.shader = LinearGradient(
            g.left, g.bottom - h * 0.5f, g.left, g.bottom,
            intArrayOf(0x00000000, innerShadowEnd),
            null,
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(
            RectF(g.left + insetShadow, g.top + insetShadow, g.right - insetShadow, g.bottom - insetShadow),
            (radius - insetShadow).coerceAtLeast(0f),
            (radius - insetShadow).coerceAtLeast(0f),
            innerShadowPaint
        )

        // 7) 内圈折射高光（镜片边缘的焦散亮线）
        val insetRim = dp(2.6f)
        innerRimPaint.shader = LinearGradient(
            g.left, g.top, g.left, g.bottom,
            innerRimColors,
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(
            RectF(g.left + insetRim, g.top + insetRim, g.right - insetRim, g.bottom - insetRim),
            (radius - insetRim).coerceAtLeast(0f),
            (radius - insetRim).coerceAtLeast(0f),
            innerRimPaint
        )

        canvas.restore()

        // 8) 外圈描边（上亮下淡/下缘带一圈冷灰轮廓，白底上也能看出玻璃边界）
        rimPaint.shader = LinearGradient(
            g.left, g.top, g.left, g.bottom,
            outerRimColors,
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(g, radius, radius, rimPaint)
    }

    private fun drawText(
        canvas: Canvas,
        text: String,
        x: Float,
        baseline: Float,
        sizeSp: Float,
        color: Int,
        bold: Boolean = false,
        align: Paint.Align = Paint.Align.CENTER
    ) {
        val paint = if (bold) boldText else regularText
        paint.textSize = sp(sizeSp)
        paint.color = color
        paint.textAlign = align
        // 深色玻璃上的白字带柔和暗影；浅色玻璃上的深色字带一圈很淡的白色光晕，
        // 玻璃更透之后，在深色壁纸透上来或杂色区域里依然清晰。
        if (dark) paint.setShadowLayer(dp(3f), 0f, dp(1f), 0x66000000)
        else paint.setShadowLayer(dp(2.6f), 0f, dp(0.4f), 0x8CFFFFFF.toInt())
        canvas.drawText(text, x, baseline, paint)
        paint.clearShadowLayer()
    }

    private fun timeText(seconds: Int): String = "%02d:%02d".format(seconds / 60, seconds % 60)

    private fun drawBasic(canvas: Canvas, g: RectF, radius: Float) {
        drawGlass(canvas, g, radius)
        val cy = g.centerY()
        drawText(
            canvas,
            if (finished) "休息结束" else "休息中",
            g.left + dp(22f), cy + sp(4.5f), 12.5f, inkSoft, align = Paint.Align.LEFT
        )
        drawText(
            canvas,
            timeText(remainingSeconds),
            g.right - dp(20f), cy + sp(7.5f), 21f, timerInk, bold = true, align = Paint.Align.RIGHT
        )
    }

    private fun drawCard(canvas: Canvas, g: RectF, radius: Float) {
        drawGlass(canvas, g, radius)
        val w = g.width()
        val h = g.height()
        // 顶部状态胶囊：小圆点 + 文案
        val chipText = if (finished) "已完成" else "休息中"
        regularText.textSize = sp(12f)
        val textWidth = regularText.measureText(chipText)
        val dotRadius = dp(3.4f)
        val dotGap = dp(6f)
        val chipPadH = dp(12f)
        val chipHeight = dp(26f)
        val chipWidth = chipPadH * 2 + dotRadius * 2 + dotGap + textWidth
        val chipLeft = g.left + (w - chipWidth) / 2f
        val chipTop = g.top + dp(20f)
        val chipRect = RectF(chipLeft, chipTop, chipLeft + chipWidth, chipTop + chipHeight)
        chipFillPaint.color = chipFillColor
        chipStrokePaint.color = chipStrokeColor
        canvas.drawRoundRect(chipRect, chipHeight / 2f, chipHeight / 2f, chipFillPaint)
        canvas.drawRoundRect(chipRect, chipHeight / 2f, chipHeight / 2f, chipStrokePaint)
        dotPaint.color = accentColor
        canvas.drawCircle(chipLeft + chipPadH + dotRadius, chipTop + chipHeight / 2f, dotRadius, dotPaint)
        drawText(
            canvas, chipText,
            chipLeft + chipPadH + dotRadius * 2 + dotGap, chipTop + chipHeight / 2f + sp(4.3f),
            12f, ink, align = Paint.Align.LEFT
        )
        // 标题
        drawText(
            canvas, if (finished) "休息结束" else "休息倒计时",
            g.centerX(), chipTop + chipHeight + dp(23f), 15f, ink, bold = true
        )
        // 大号倒计时
        drawText(
            canvas, timeText(remainingSeconds),
            g.centerX(), g.top + h * 0.70f, 36f, timerInk, bold = true
        )
        // 底部信息：有来源动作名显示“下一组 · 动作名”，否则显示总时长
        val subtitle = when {
            finished -> "可以开始下一组了"
            actionLabel.isNotBlank() && actionLabel != "组间休息" -> "下一组 · $actionLabel"
            else -> "总时长 ${timeText(totalSeconds)}"
        }
        drawText(canvas, subtitle, g.centerX(), g.bottom - dp(19f), 12.5f, inkSoft)
    }

    private fun drawBall(canvas: Canvas, g: RectF, radius: Float) {
        drawGlass(canvas, g, radius)
        val cx = g.centerX()
        val cy = g.centerY()
        val ringInset = dp(17f)
        val ringRect = RectF(g.left + ringInset, g.top + ringInset, g.right - ringInset, g.bottom - ringInset)
        ringTrackPaint.color = trackColor
        canvas.drawArc(ringRect, -90f, 360f, false, ringTrackPaint)
        val fraction = if (finished) 0f else (remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
        if (fraction > 0f) {
            val shader = SweepGradient(cx, cy, intArrayOf(accentColor, accentLight), floatArrayOf(0f, 1f))
            shader.setLocalMatrix(Matrix().apply { setRotate(-90f, cx, cy) })
            ringPaint.shader = shader
            canvas.drawArc(ringRect, -90f, 360f * fraction, false, ringPaint)
        }
        drawText(canvas, timeText(remainingSeconds), cx, cy + sp(2f), 20f, timerInk, bold = true)
        drawText(canvas, "/ ${timeText(totalSeconds)}", cx, cy + sp(19f), 10f, inkSoft)
    }

    @Suppress("unused")
    private fun readPrefsStyle(): OverlayTimerStyle = prefs.style
}