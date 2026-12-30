package com.fitnote.app.platform

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * 锁屏后组间休息到点提醒能否正常触发。
 *
 * 小米 HyperOS / MIUI 在息屏时会冻结第三方应用的整个 UID（即使有前台服务、精确闹钟和
 * PARTIAL_WAKE_LOCK），被冻结后 Handler 和闹钟广播都要等亮屏才执行，表现就是锁屏后到点
 * 不响铃、不震动，连“休息结束”通知也不会准时出现。只有开启「自启动」（AppOps
 * MIUIOP(10008) 为 allow）后，PowerKeeper 才会判定为 NO_RESTRICT_APP 不再冻结。
 */
object RestAlertPermissions {
    /** 小米自启动 op；`adb shell cmd appops get <pkg>` 里显示为 `MIUIOP(10008)`。 */
    private const val MIUI_OP_AUTO_START = 10008

    private fun isXiaomiFamily(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        return manufacturer.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Xiaomi", ignoreCase = true) ||
            brand.equals("Redmi", ignoreCase = true) ||
            brand.equals("POCO", ignoreCase = true)
    }

    /**
     * 确认会被系统冻结时返回 true：仅小米系手机且「自启动」明确是关闭。
     * 非小米、读不到状态（接口异常或返回值未知）一律返回 false，避免误报打扰。
     */
    fun lockScreenAlertBlocked(context: Context): Boolean {
        if (!isXiaomiFamily()) return false
        return readMiuiAutoStartState(context) == AUTO_START_DISABLED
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

        // 2) AppOpsManager.checkOpNoThrow(int op, int uid, String pkg)（MIUI 在 AppOps 里扩展了 op 10008）
        val mode = runCatching {
            val aom = context.getSystemService(AppOpsManager::class.java) ?: return@runCatching null
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            method.invoke(aom, MIUI_OP_AUTO_START, Process.myUid(), context.packageName) as? Int
        }.getOrNull()
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> AUTO_START_ALLOWED
            AppOpsManager.MODE_IGNORED, AppOpsManager.MODE_ERRORED -> AUTO_START_DISABLED
            else -> null
        }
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
