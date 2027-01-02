package com.fitnote.app.ui.components

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 统一的新版液态玻璃弹窗外观参数（来自玻璃质感调试页「新弹窗玻璃」）：
 * 真实窗口快照 → 10dp 模糊 + 1.06 倍中心放大（背景字体产生轻微形变）→ 深色 #26262A 80% / 浅色白 55% 膜
 * → 顶部内收 sheen → 28dp/10dp 大投影 + 统一贴边高光。只替换玻璃外观层，各弹窗自己的开合/液滴动效不动。
 */
internal object FitNewDialogGlassLook {
    const val blurDp = 10f
    const val zoom = 1.06f
    const val tintDark = 0.80f
    const val tintLight = 0.55f
    const val sheenDark = 0.06f
    const val sheenLight = 0.16f
    const val shadowRadiusDp = 28f
    const val shadowOffsetYDp = 10f
    const val shadowAlphaDark = 0.58f
    const val shadowAlphaLight = 0.26f
    const val innerRadiusDp = 10f
    const val innerAlphaDark = 0.10f
    const val innerAlphaLight = 0.50f
}

/** 什么都不画的空 backdrop（给保留圆角裁切/阴影的 drawBackdrop 用）。 */
internal object FitEmptyBackdrop : Backdrop {
    override val isCoordinatesDependent: Boolean = false
    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) = Unit
}

/**
 * 把主窗口快照按“弹窗玻璃坐标系”画出来：原点对齐玻璃盒左上角，并以当前玻璃中心为轴放大 [zoom]。
 * 布局每次 measure 后把 [geom] 写成 [boxLeft, boxTop, zoomCenterX, zoomCenterY]（宿主本地坐标）。
 * kyant 的 drawPlainBackdrop 会先 translate(padding)，所以这里直接以玻璃盒左上角为 (0,0) 即可。
 */
internal class FitDialogSnapshotBackdrop(
    private val snapshot: ImageBitmap?,
    private val hostOrigin: Offset,
    private val geom: FloatArray,
    private val zoom: Float = FitNewDialogGlassLook.zoom
) : Backdrop {
    override val isCoordinatesDependent: Boolean = false

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val image = snapshot ?: return
        if (geom.size < 4) return
        val dx = -(hostOrigin.x + geom[0])
        val dy = -(hostOrigin.y + geom[1])
        scale(zoom, zoom, Offset(geom[2], geom[3])) {
            drawImage(image = image, topLeft = Offset(dx, dy))
        }
    }
}

/**
 * 主题切换时（弹窗仍开着、不能重抓整窗快照，否则会把弹窗自己录进去）改用页面实时 backdrop，
 * 同样以弹窗玻璃中心为轴放大 [zoom]，让弹窗背景随新主题同步更新，不会残留旧主题快照。
 */
internal class FitLiveZoomedBackdrop(
    private val delegate: Backdrop,
    private val geom: FloatArray,
    private val zoom: Float = FitNewDialogGlassLook.zoom
) : Backdrop {
    override val isCoordinatesDependent: Boolean
        get() = delegate.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        if (geom.size < 4) {
            with(delegate) { drawBackdrop(density, coordinates, layerBlock) }
            return
        }
        scale(zoom, zoom, Offset(geom[2], geom[3])) {
            with(delegate) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}

/** 弹窗打开当帧抓到的窗口快照及其所属主题（用于主题切换时判断快照是否过期）。 */
internal data class FitDialogWindowSnapshot(
    val image: ImageBitmap?,
    val dark: Boolean
)

/**
 * 弹窗打开当帧用 PixelCopy 抓主窗口快照；收起动画期间保留快照，直到下一次打开才替换。
 * 不在主题变化时重抓（此时弹窗仍在画面上，会用实时 backdrop 兜底）。
 */
@Composable
internal fun rememberFitDialogWindowSnapshot(
    visible: Boolean,
    token: Any?,
    dark: Boolean
): FitDialogWindowSnapshot {
    val view = LocalView.current
    val latestDark by rememberUpdatedState(dark)
    var snapshot by remember { mutableStateOf<FitDialogWindowSnapshot?>(null) }
    LaunchedEffect(visible, token) {
        if (visible) {
            val themeAtCapture = latestDark
            snapshot = FitDialogWindowSnapshot(captureFitWindowSnapshot(view), themeAtCapture)
        }
    }
    return snapshot ?: FitDialogWindowSnapshot(null, dark)
}

internal suspend fun captureFitWindowSnapshot(view: View): ImageBitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    val window = view.findFitActivityWindow() ?: return null
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { cont ->
        PixelCopy.request(
            window,
            Rect(0, 0, view.width, view.height),
            bitmap,
            { result ->
                if (cont.isActive) {
                    cont.resume(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null)
                }
            },
            Handler(Looper.getMainLooper())
        )
    }
}

private fun View.findFitActivityWindow(): Window? {
    var ctx = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}
