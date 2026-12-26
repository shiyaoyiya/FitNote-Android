package com.fitnote.app.ui.components

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * 全 App 统一的轻震入口（#57）。
 *
 * - 走系统 [View.performHapticFeedback] + [HapticFeedbackConstants] 常量：不需要 VIBRATE 权限，
 *   系统关闭触感反馈 / 设备无振动马达 / 触感强度为 0 时系统会直接忽略（本类静默跳过，不崩溃）；
 * - 提供几种语义化档位供各处复用：
 *   - [tick]：轻刻度——滑杆过档、开关过中点、底栏切换 / 拖动过半；
 *   - [selection]：选中——筛选芯片；
 *   - [confirm]：完成——完成一组训练、长按确认按满；
 *   - [longPress]：长按起手。
 * - 后续控件（滑杆 #60、开关 #61、长按确认 #76、底栏 #59）直接调用本入口，不再各自申请 Vibrator。
 */
@Stable
class FitHaptics internal constructor(private val view: View?) {

    private fun perform(constant: Int) {
        val target = view ?: return
        try {
            target.performHapticFeedback(constant)
        } catch (_: Throwable) {
            // 设备不支持 / 测试环境没有真实 View 时静默跳过。
        }
    }

    /** 轻刻度：滑杆过档、开关过中点、底栏切换。 */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    /** 选中：筛选芯片等。 */
    fun selection() = perform(HapticFeedbackConstants.CONTEXT_CLICK)

    /** 完成：完成一组训练、按满长按确认。 */
    fun confirm() = perform(HapticFeedbackConstants.CONFIRM)

    /** 长按起手。 */
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)
}

@Composable
fun rememberFitHaptics(): FitHaptics {
    val view = LocalView.current
    return remember(view) { FitHaptics(view) }
}