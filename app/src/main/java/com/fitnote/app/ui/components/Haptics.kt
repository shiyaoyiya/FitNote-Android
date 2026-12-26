package com.fitnote.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView

/**
 * 全 App 统一的轻震入口（#57）。
 *
 * 原先直接走系统 HapticFeedbackConstants，实际时长完全由厂商/系统决定（不少机型 CLOCK_TICK / CONTEXT_CLICK 会拖到 25–50ms）。
 * 现在改为直接控制振动器时长（单位毫秒），做到短促干净；没有振幅控制 / 无振动器时退回系统轻震。
 */
@Stable
class FitHaptics internal constructor(
    private val view: View?,
    private val vibrator: Vibrator?,
) {
    private fun vibrateMs(ms: Long, fallbackConstant: Int) {
        val v = vibrator
        if (v != null && v.hasVibrator()) {
            try {
                val effect = if (Build.VERSION.SDK_INT >= 26) {
                    VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
                } else {
                    @Suppress("DEPRECATION")
                    VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                v.vibrate(effect)
                return
            } catch (_: Throwable) {
                // 某些 ROM 限制后台振动时静默回落。
            }
        }
        try {
            view?.performHapticFeedback(fallbackConstant)
        } catch (_: Throwable) {
            // 测试环境没有真实 View 时静默跳过。
        }
    }

    /** 轻刻度（滑杆过档、开关过中点、底栏切换、抽屉过档）：8ms。 */
    fun tick() = vibrateMs(TICK_MS, HapticFeedbackConstants.CLOCK_TICK)

    /** 选中（筛选芯片、列表项）：10ms。 */
    fun selection() = vibrateMs(SELECTION_MS, HapticFeedbackConstants.CONTEXT_CLICK)

    /** 完成（完成一组训练、长按确认按满）：16ms。 */
    fun confirm() = vibrateMs(CONFIRM_MS, HapticFeedbackConstants.CONFIRM)

    /** 长按起手：12ms。 */
    fun longPress() = vibrateMs(LONG_PRESS_MS, HapticFeedbackConstants.LONG_PRESS)

    companion object {
        /** 以下为各档位振动时长（毫秒），想更短/更长直接改这里即可。 */
        const val TICK_MS = 8L
        const val SELECTION_MS = 10L
        const val CONFIRM_MS = 16L
        const val LONG_PRESS_MS = 12L
    }
}

@Composable
fun rememberFitHaptics(): FitHaptics {
    val view = LocalView.current
    val context = LocalContext.current
    return remember(view, context) {
        val vibrator = try {
            if (Build.VERSION.SDK_INT >= 31) {
                val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        } catch (_: Throwable) {
            null
        }
        FitHaptics(view, vibrator)
    }
}