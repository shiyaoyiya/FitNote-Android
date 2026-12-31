package com.fitnote.app.platform

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/**
 * 锁屏后组间休息到点提醒能否正常触发。
 *
 * 小米 HyperOS / MIUI 在息屏时会冻结第三方应用的整个 UID（即使有前台服务、精确闹钟和
 * PARTIAL_WAKE_LOCK）。被冻结后 Handler 不会跑，AlarmManager 的闹钟也会被 Greezer 记为
 * `cached alarm!` 暂存起来，直到亮屏才投递，表现就是锁屏后到点不响铃、不震动，连“休息结束”
 * 通知也不会准时出现。
 *
 * 实测 HyperOS 4.0（Android 17，2410CRP4CC）：
 * - 只开「自启动」不够：省电策略为「智能限制后台运行」（默认）时，息屏仍会 freezeUid 并缓存闹钟；
 * - 把「省电策略」设为「无限制」（等价于加入电池优化白名单 `deviceidle whitelist`，
 *   `PowerManager.isIgnoringBatteryOptimizations` 为 true）后，PolicyMaker 判定为
 *   NO_RESTRICT_APP，不再冻结，锁屏下闹钟和提示音都能准点触发；
 * - 另外开启「自启动」可避免应用在后台被清理/限制拉起。
 * 所以锁屏提醒需要同时满足：自启动开启 + 省电策略「无限制」。
 */
object RestAlertPermissions {
    /** 旧版小米自启动 op；`adb shell cmd appops get <pkg>` 里显示为 `MIUIOP(10008)`。 */
    private const val MIUI_OP_AUTO_START = 10008

    /** HyperOS 4.0 自启动使用的新 op（`MIUIOP(10053)`）：系统界面开启自启动时会同时放开 10053 与 10008。 */
    private const val MIUI_OP_AUTO_START_V2 = 10053

    /** 锁屏提醒被系统限制的两种原因，任一为 true 都需要用户去应用信息页处理。 */
    data class LockScreenAlertState(
        val autoStartBlocked: Boolean,
        val batteryRestricted: Boolean
    ) {
        val blocked: Boolean get() = autoStartBlocked || batteryRestricted
    }

    private fun isXiaomiFamily(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        return manufacturer.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Redmi", ignoreCase = true) ||
            brand.equals("POCO", ignoreCase = true)
    }

    /**
     * 读取当前锁屏提醒限制状态。非小米系一律返回未受限，避免误报打扰。
     * 读不到自启动状态时按未关闭处理（不误报），省电策略读取失败同样不误报。
     */
    fun lockScreenAlertState(context: Context): LockScreenAlertState {
        if (!isXiaomiFamily()) return LockScreenAlertState(autoStartBlocked = false, batteryRestricted = false)
        return LockScreenAlertState(
            autoStartBlocked = readMiuiAutoStartState(context) == AUTO_START_DISABLED,
            batteryRestricted = !isBatteryUnrestricted(context)
        )
    }

    /** 确认会被系统冻结时返回 true（小米系且自启动关闭或省电策略不是「无限制」）。 */
    fun lockScreenAlertBlocked(context: Context): Boolean = lockScreenAlertState(context).blocked

    /** 省电策略「无限制」⇔ 在电池优化白名单内（`dumpsys deviceidle whitelist`）。 */
    private fun isBatteryUnrestricted(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
    }

    /** 读小米自启动开关：返回 [AUTO_START_ALLOWED] / [AUTO_START_DISABLED]，读不到返回 null。 */
    private fun readMiuiAutoStartState(context: Context): Int? {
        // 1) 小米框架私有接口：android.miui.AppOpsUtils.getApplicationAutoStart(Context, String)
        val viaMiuiUtils = runCatching {
            val cls = Class.forName("android.miui.AppOpsUtils")
            val method = cls.getMethod("getApplicationAutoStart", Context::class.java, String::class.java)
            method.invoke(null, context, context.packageName) as? Int
        }.getOrNull()
        if (viaMiuiUtils == AUTO_START_ALLOWED || viaMiuiUtils == AUTO_START_DISABLED) return viaMiuiUtils

        // 2) 依次读 HyperOS 4.0 的 10053 与旧版 10008，两个 op 都走 AppOpsManager.checkOpNoThrow。
        for (op in intArrayOf(MIUI_OP_AUTO_START_V2, MIUI_OP_AUTO_START)) {
            val mode = runCatching {
                val aom = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching null
                val method = AppOpsManager::class.java.getMethod(
                    "checkOpNoThrow",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    String::class.java
                )
                method.invoke(aom, op, Process.myUid(), context.packageName) as? Int
            }.getOrNull()
            when (mode) {
                AppOpsManager.MODE_ALLOWED -> return AUTO_START_ALLOWED
                AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> return AUTO_START_DISABLED
            }
        }
        return null
    }

    /** 打开系统应用信息页：HyperOS 的「自启动」开关和「省电策略」都在这个页面里。 */
    fun openAppInfo(context: Context) {
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    private const val AUTO_START_ALLOWED = 0
    private const val AUTO_START_DISABLED = 1
}
