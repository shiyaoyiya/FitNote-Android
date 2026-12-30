package com.fitnote.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import kotlin.math.min

/**
 * 容器变换的来源形状：圆角矩形 / 胶囊 / 圆形。
 * 起始圆角按控件自身形状封顶（min(w, h) / 2），胶囊和圆形自然从半圆头长出来，不再统一成固定圆角矩形。
 */
sealed interface ContainerSourceShape {
    data class Rounded(val corner: Dp) : ContainerSourceShape
    data object Capsule : ContainerSourceShape
    data object Circle : ContainerSourceShape
}

internal fun ContainerSourceShape.cornerPxFor(width: Float, height: Float, density: Density): Float {
    val cap = min(width, height) / 2f
    return when (this) {
        is ContainerSourceShape.Rounded -> with(density) { min(corner.toPx(), cap) }
        ContainerSourceShape.Capsule, ContainerSourceShape.Circle -> cap
    }
}

/**
 * 通用容器变换的来源控件（[Modifier.containerSource] 配套）：
 * - 自动跟踪控件在根布局里的矩形（[boundsInRoot]）与按形状算出的圆角；
 * - 持续把控件当前绘制内容录进 [layer]，点击/长按那一刻调用 [record] 即拿到真实卡片内容快照；
 * - 注册成实时锚点：页面进入/返回时按 key 查得到它此刻的位置（列表没滚过时与点击那一刻一致）。
 */
@Stable
class ContainerSource internal constructor(
    val key: String,
    internal val shape: ContainerSourceShape,
    internal val color: Color
) {
    internal var bounds: Rect? = null
    internal var cornerPx: Float = 0f
    internal var layer: GraphicsLayer? = null
    internal var density: Density? = null

    /** 点击/长按来源控件时调用：把当前矩形、圆角、底色、图层快照登记为这个 key 的来源。 */
    fun record() {
        ContainerSourceRegistry.record(key, bounds, cornerPx, color, layer)
    }

    /** 先记录来源再执行跳转，保证目的页首帧就能拿到来源快照。 */
    fun recordThen(action: () -> Unit) {
        record()
        action()
    }

    internal fun updateBounds(newBounds: Rect) {
        bounds = newBounds
        cornerPx = density?.let { shape.cornerPxFor(newBounds.width, newBounds.height, it) } ?: 0f
    }
}

@Composable
fun rememberContainerSource(
    key: String,
    shape: ContainerSourceShape,
    color: Color
): ContainerSource {
    val density = LocalDensity.current
    val layer = rememberGraphicsLayer()
    val source = remember(key, shape, color) { ContainerSource(key, shape, color) }
    SideEffect {
        source.density = density
        source.layer = layer
    }
    DisposableEffect(key, source) {
        ContainerSourceRegistry.attach(key, source)
        onDispose { ContainerSourceRegistry.detach(key, source) }
    }
    return source
}

/** 常用写法：圆角/胶囊/圆形来源，底色默认取当前主题 surface（弹窗/页面底色）。 */
@Composable
fun rememberContainerSource(
    key: String,
    shape: ContainerSourceShape = ContainerSourceShape.Rounded(16.dp)
): ContainerSource = rememberContainerSource(key, shape, MaterialTheme.colorScheme.surface)

/**
 * 给来源控件挂上：根布局矩形跟踪 + 图层快照录制 + 实时锚点（由 [rememberContainerSource] 完成）。
 * 放在控件最外层 Modifier 链的开头，保证录到的就是整块控件的真实画面。
 */
fun Modifier.containerSource(source: ContainerSource): Modifier =
    this
        .onGloballyPositioned { source.updateBounds(it.boundsInRoot()) }
        .drawWithContent {
            val layer = source.layer
            if (layer != null) {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            } else {
                drawContent()
            }
        }

/**
 * 全应用统一的容器变换来源登记表：
 * - 点击/长按时 [record] 记下最后一次来源（矩形、圆角、底色、快照）；
 * - 实时锚点表 [live] 记录当前仍在组合里的来源控件，目标页进场时按 key 解析能得到它此刻的位置；
 * - 从弹窗行进入页面时，来源页面用 [registerReturnAction] 登记「返回时恢复现场」（比如重开弹窗、滚回原位置），
 *   容器收回落定后由引擎调用 [invokeReturnAction]。
 */
object ContainerSourceRegistry {
    private var recordedKey: String? = null
    private var recorded: ContainerTransformOrigin? = null
    // 按 key 保留每个入口最近一次点击的来源：嵌套容器页（如 模板广场→我的分享→账号）
    // 返回外层页面后仍能从自己的来源收回，不会被更深处入口覆盖。
    // 必须限量：每条来源都带着被点控件整块画面的位图快照（约 1~3MB/张）以及来源图层引用，
    // 之前只增不删，压测里随机点各张动作历史卡片、模板、日历格等动态 key 时堆一路上涨到 OOM。
    // 只保留最近 MAX_RECORDED_ORIGINS 个入口，超出按最久未使用淘汰（嵌套返回深度远小于 8）。
    private const val MAX_RECORDED_ORIGINS = 8
    private val recordedOrigins = object : LinkedHashMap<String, ContainerTransformOrigin>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, ContainerTransformOrigin>?
        ): Boolean = size > MAX_RECORDED_ORIGINS
    }
    private val live = mutableMapOf<String, ContainerSource>()
    private var returnActionKey: String? = null
    private var returnAction: (() -> Unit)? = null

    internal fun attach(key: String, source: ContainerSource) {
        live[key] = source
    }

    internal fun detach(key: String, source: ContainerSource) {
        if (live[key] === source) live.remove(key)
    }

    fun record(
        key: String,
        bounds: Rect?,
        cornerPx: Float,
        color: Color,
        layer: GraphicsLayer? = null,
        snapshot: ImageBitmap? = null
    ) {
        if (key.isBlank() || bounds == null || bounds.width <= 1f || bounds.height <= 1f) return
        // 点击当帧来源控件还在组合里、图层内容有效；同步拷成位图再登记给目的页，
        // 否则导航后来源页/图层被回收，容器开场只剩一块空白底色（表现为点击闪一下）。
        // API 28+ 的 GraphicsLayer.toImageBitmap 内部是同步 Picture→Bitmap，runBlocking 不会切线程阻塞。
        val resolvedSnapshot = snapshot ?: layer?.let { l ->
            runCatching { runBlocking { l.toImageBitmap() } }.getOrNull()
        }
        recordedKey = key
        // 已经拿到像素快照时不再保留来源图层引用：图层只在没有快照时兜底绘制，
        // 留在这里只会让登记表拖住已退出组合的图层对象。
        val origin = ContainerTransformOrigin(
            bounds,
            cornerPx,
            color,
            if (resolvedSnapshot == null) layer else null,
            resolvedSnapshot
        )
        recorded = origin
        recordedOrigins[key] = origin
    }

    /** 登记「返回这个来源 key 时要恢复的现场」；传 null 清除。 */
    fun registerReturnAction(key: String, action: (() -> Unit)?) {
        returnActionKey = key
        returnAction = action
    }

    fun clearReturnAction(key: String? = null) {
        if (key == null || returnActionKey == key) {
            returnActionKey = null
            returnAction = null
        }
    }

    internal fun invokeReturnAction(key: String?) {
        if (key != null && returnActionKey == key) {
            val action = returnAction
            returnActionKey = null
            returnAction = null
            action?.invoke()
        }
    }

    /** 解析某 key 的来源：优先点击当帧录下来的来源（带有效元素快照），其次实时锚点。 */
    fun resolveOrigin(key: String?): ContainerTransformOrigin? {
        if (key.isNullOrEmpty()) return null
        recordedOrigins[key]?.takeIf { it.snapshot != null }?.let { return it }
        val src = live[key]
        val b = src?.bounds
        if (src != null && b != null && b.width > 1f && b.height > 1f) {
            return ContainerTransformOrigin(b, src.cornerPx, src.color, src.layer)
        }
        recordedOrigins[key]?.let { return it }
        return if (recordedKey == key) recorded else null
    }

    fun clear() {
        recordedKey = null
        recorded = null
        recordedOrigins.clear()
        live.clear()
        returnActionKey = null
        returnAction = null
    }
}