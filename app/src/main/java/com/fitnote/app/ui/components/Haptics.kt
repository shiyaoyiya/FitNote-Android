package com.fitnote.app.ui.components

import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 触觉反馈入口：和 mochi-compose 的 MochiHaptics 完全同款做法 ——
 * 不走 Vibrator 自定义毫秒（那种会发闷、发散），而是调用 View.performHapticFeedback 的系统调校触感常量，
 * 由厂商马达驱动给出短促、扎实的波形。tick 额外加 24ms 节流，避免一次拖动连发。
 */
@Stable
class FitHaptics internal constructor(private val view: View?) {
    private var lastTickAt = 0L

    private fun perform(constant: Int) {
        try {
            view?.performHapticFeedback(constant)
        } catch (_: Throwable) {
            // 测试环境或宿主不支持时静默跳过。
        }
    }

    /** 轻刻度（底栏切换、滑杆过档、分段切换、抽屉换档）：CLOCK_TICK，短促扎实。 */
    fun tick() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTickAt < TICK_GAP_MS) return
        lastTickAt = now
        perform(HapticFeedbackConstants.CLOCK_TICK)
    }

    /** 列表选中：CONTEXT_CLICK。 */
    fun selection() = perform(HapticFeedbackConstants.CONTEXT_CLICK)

    /** 完成/确认：CONFIRM（低版本退 CONTEXT_CLICK）。 */
    fun confirm() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.CONTEXT_CLICK
    )

    /** 长按成立：LONG_PRESS。 */
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    /** 越过会改变松手结果的手势阈值：GESTURE_THRESHOLD_ACTIVATE（低版本退 CONFIRM）。 */
    fun threshold() = perform(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM
        else HapticFeedbackConstants.CONTEXT_CLICK
    )

    companion object {
        /** 与 mochi 一致：同一实例两次 tick 至少间隔 24ms。 */
        const val TICK_GAP_MS = 24L
    }
}

@Composable
fun rememberFitHaptics(): FitHaptics {
    val view = LocalView.current
    return remember(view) { FitHaptics(view) }
}