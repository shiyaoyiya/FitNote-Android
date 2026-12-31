package com.fitnote.app.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.withContext

/**
 * 生产环境页面使用 Compose 默认动画时钟，会乘系统「动画时长缩放」（本机常见 0.5×），
 * 而弹窗宿主把动画时钟固定回设计时基 1×，让实际页面的速度与设计稿一致。
 *
 * 调试对照页需要慢放时，通过 [GlassDialogDebugMotion.timeScale] 临时放大动画时长
 * （1f = 正常，2f = 0.5× 速度，4f = 0.25× 速度），页面退出时必须恢复 1f。
 */
val LocalGlassDialogWallClockMotion = compositionLocalOf { false }

/** 仅供弹窗调试页控制的全局动画时长倍率；默认 1f，生产业务不受影响。 */
object GlassDialogDebugMotion {
    var timeScale by mutableFloatStateOf(1f)
}

internal class GlassDialogMotionScale(override val scaleFactor: Float) : MotionDurationScale

internal suspend fun <T> withGlassDialogWallClockMotion(
    enabled: Boolean,
    timeScale: Float = 1f,
    block: suspend () -> T
): T {
    val scale = if (enabled) timeScale else 1f
    return if (scale != 1f) withContext(GlassDialogMotionScale(scale)) { block() } else block()
}
