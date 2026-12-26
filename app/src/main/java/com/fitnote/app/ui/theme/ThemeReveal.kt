package com.fitnote.app.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 主题切换请求入口：mode 为 "light" / "dark" / "system"，origin 是点击点在根布局里的像素坐标。
 * 由 MainActivity 提供，所有深浅切换入口（更多弹窗行、设置页三选芯片）都走这里。
 */
@Stable
class ThemeModeSwitcher(private val onRequest: (mode: String, origin: Offset) -> Unit) {
    fun requestThemeMode(mode: String, origin: Offset) = onRequest(mode, origin)
}

val LocalThemeModeSwitcher = staticCompositionLocalOf<ThemeModeSwitcher?> { null }

/**
 * 记录按下的瞬间在根布局中的坐标，不消费事件，可叠在 clickable / FilterChip 外层使用。
 */
@Composable
fun Modifier.onTapOrigin(onTap: (Offset) -> Unit): Modifier {
    val callback by rememberUpdatedState(onTap)
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return this
        .onGloballyPositioned { coordinates[0] = it }
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val attached = coordinates[0]?.takeIf { it.isAttached }
                val origin = attached?.localToRoot(down.position) ?: down.position
                callback(origin)
            }
        }
}

/**
 * 深浅主题的圆形扩散切换。
 *
 * 点击时先用 PixelCopy 把当前整窗画面截成快照，底层立刻切到目标主题；快照盖在最上层，只在
 * 圆形区域外绘制（圆内露出新主题），半径从点击点以硬边一直扩到离点击点最远的屏幕角。
 * 页面内容全程不缩放、不位移；动画期间旧主题区域是静止的（快照），新主题区域是实时的。
 * 动画中途再次点击会重新截取当前画面并从新的点击点重新扩散。
 */
@Stable
class ThemeRevealController(
    initialDark: Boolean,
    private val captureFrame: (onCaptured: (ImageBitmap?) -> Unit) -> Unit
) {
    var derivedDark by mutableStateOf(initialDark)
        private set
    var overrideDark by mutableStateOf<Boolean?>(null)
        private set
    var snapshot by mutableStateOf<ImageBitmap?>(null)
        private set
    var origin by mutableStateOf(Offset.Zero)
        private set
    var maxRadius by mutableFloatStateOf(0f)
        private set
    var progress by mutableFloatStateOf(1f)
        private set
    var animating by mutableStateOf(false)
        private set
    var statusBarDark by mutableStateOf(initialDark)
        private set
    var navigationBarDark by mutableStateOf(initialDark)
        private set

    private var viewportSize = IntSize.Zero
    private var statusInsetPx = 0f
    private var navigationInsetPx = 0f

    private var pendingRequest: RevealRequest? = null
    private var capturing = false
    private var animationJob: Job? = null

    val effectiveDark: Boolean get() = overrideDark ?: derivedDark

    fun updateViewport(size: IntSize, statusInset: Float, navigationInset: Float) {
        viewportSize = size
        statusInsetPx = statusInset
        navigationInsetPx = navigationInset
    }

    /** 持久化设置回流后的主题值。截屏未落定前不能用它改写画面，否则会抢先闪切。 */
    fun syncDerived(dark: Boolean) {
        derivedDark = dark
        if (capturing || pendingRequest != null) return
        if (animating) {
            if (overrideDark == dark) overrideDark = null
        } else {
            overrideDark = null
            statusBarDark = dark
            navigationBarDark = dark
        }
    }

    /** 不播动画直接切换（系统减少动效或截屏失败兜底）。 */
    fun applyInstant(targetDark: Boolean) {
        animationJob?.cancel()
        animationJob = null
        pendingRequest = null
        snapshot = null
        animating = false
        progress = 1f
        if (targetDark != effectiveDark) {
            overrideDark = if (derivedDark == targetDark) null else targetDark
        }
        statusBarDark = targetDark
        navigationBarDark = targetDark
    }

    fun requestReveal(targetDark: Boolean, origin: Offset, scope: CoroutineScope) {
        if (targetDark == effectiveDark) return
        // 先钉住当前可见主题，防止数据库回流的目标主题在快照完成前抢先改写底层画面。
        overrideDark = effectiveDark
        animationJob?.cancel()
        animationJob = null
        pendingRequest = RevealRequest(targetDark, origin)
        pump(scope)
    }

    private fun pump(scope: CoroutineScope) {
        if (capturing) return
        val request = pendingRequest ?: return
        pendingRequest = null
        capturing = true
        captureFrame { image ->
            capturing = false
            if (pendingRequest != null) {
                // 截屏期间又有更新的点击：丢弃旧快照，按最新点击重新截当前画面。
                pump(scope)
                return@captureFrame
            }
            if (image == null) applyInstant(request.targetDark) else commitReveal(request, image, scope)
            pump(scope)
        }
    }

    private fun commitReveal(request: RevealRequest, image: ImageBitmap, scope: CoroutineScope) {
        val w = viewportSize.width.toFloat()
        val h = viewportSize.height.toFloat()
        if (w <= 0f || h <= 0f) {
            applyInstant(request.targetDark)
            return
        }
        val ox = request.origin.x.coerceIn(0f, w)
        val oy = request.origin.y.coerceIn(0f, h)
        val farthest = max(
            max(hypot(ox, oy), hypot(w - ox, oy)),
            max(hypot(ox, h - oy), hypot(w - ox, h - oy))
        )
        if (farthest <= 0f) {
            applyInstant(request.targetDark)
            return
        }
        origin = Offset(ox, oy)
        maxRadius = farthest
        snapshot = image
        progress = 0f
        overrideDark = request.targetDark
        animating = true
        // 圆前沿扫到状态栏 / 导航栏区域时，再把系统栏图标切成新主题的明暗。
        val statusFraction = (max(0f, oy - statusInsetPx) / farthest).coerceIn(0f, 1f)
        val navigationFraction = (max(0f, (h - navigationInsetPx) - oy) / farthest).coerceIn(0f, 1f)
        animationJob?.cancel()
        animationJob = scope.launch {
            val anim = Animatable(0f)
            anim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = REVEAL_DURATION_MS, easing = REVEAL_EASING)
            ) {
                progress = value
                if (value >= statusFraction) statusBarDark = request.targetDark
                if (value >= navigationFraction) navigationBarDark = request.targetDark
            }
            progress = 1f
            statusBarDark = request.targetDark
            navigationBarDark = request.targetDark
            snapshot = null
            animating = false
            overrideDark = if (derivedDark == request.targetDark) null else request.targetDark
        }
    }

    private data class RevealRequest(val targetDark: Boolean, val origin: Offset)

    companion object {
        /** 对齐 mochi 主题揭开时长（640ms）与缓动：之前 420ms + 前快后慢曲线，圆还没看清就扫完了。 */
        const val REVEAL_DURATION_MS = 640
        val REVEAL_EASING = CubicBezierEasing(0.3f, 0f, 0.12f, 1f)
    }
}

/** 盖在整个应用最上层的旧主题快照：圆内露出底层新主题，圆边缘用柔和渐变过渡到旧主题。 */
@Composable
fun ThemeRevealOverlay(controller: ThemeRevealController, modifier: Modifier = Modifier) {
    val snapshot = controller.snapshot ?: return
    Canvas(modifier) {
        val width = size.width.roundToInt()
        val height = size.height.roundToInt()
        if (width <= 0 || height <= 0) return@Canvas
        val dst = IntSize(width, height)
        val radius = controller.maxRadius * controller.progress
        if (radius <= 0f) {
            drawImage(image = snapshot, dstSize = dst)
        } else {
            // 圆内（dist ≤ radius）完全透明露出新主题，随后在宽 feather 的环带内平滑过渡为
            // 不透明的旧主题快照；环带宽度按最大半径取固定比例，整段扩散的柔边粗细保持一致。
            val feather = (controller.maxRadius * FEATHER_RATIO).coerceAtLeast(1f)
            val gradientRadius = radius + feather
            val innerStop = (radius / gradientRadius).coerceIn(0f, 1f)
            val mask = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to Color.Transparent,
                    innerStop to Color.Transparent,
                    1f to Color.Black
                ),
                center = controller.origin,
                radius = gradientRadius
            )
            drawIntoCanvas { canvas ->
                canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
                drawImage(image = snapshot, dstSize = dst)
                drawRect(brush = mask, blendMode = BlendMode.DstIn)
                canvas.restore()
            }
        }
    }
}

private const val FEATHER_RATIO = 0.18f
