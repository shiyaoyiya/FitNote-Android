package com.fitnote.app.data

import android.content.Context
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.SetSide

/**
 * 训练页动作卡片的本地界面状态（不写入 Room，也不进入备份/云同步）：
 * - 折叠状态：按「训练日期 + 动作」记忆，跨页面、跨重启保留；
 * - 自动收起是否已触发：每张卡片每天只自动收起一次；
 * - 当天自选的自重类模式（自重/负重/辅助）：切一次后当天后续组沿用；
 * - 手动切换的当前侧别（单边休息），保存一组后清空并回到按记录自动推算。
 */
class WorkoutCardStateStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isCollapsed(date: String, actionId: String): Boolean =
        prefs.getBoolean(collapsedKey(date, actionId), false)

    fun setCollapsed(date: String, actionId: String, collapsed: Boolean) {
        prefs.edit().putBoolean(collapsedKey(date, actionId), collapsed).apply()
    }

    fun isAutoCollapsed(date: String, actionId: String): Boolean =
        prefs.getBoolean(autoKey(date, actionId), false)

    fun markAutoCollapsed(date: String, actionId: String) {
        prefs.edit().putBoolean(autoKey(date, actionId), true).apply()
    }

    fun modeOverride(date: String, actionId: String): BodyweightMode? =
        prefs.getString(modeKey(date, actionId), null)
            ?.let { raw -> runCatching { BodyweightMode.valueOf(raw) }.getOrNull() }

    fun setModeOverride(date: String, actionId: String, mode: BodyweightMode?) {
        prefs.edit().apply {
            if (mode == null) remove(modeKey(date, actionId)) else putString(modeKey(date, actionId), mode.name)
        }.apply()
    }

    fun sideOverride(date: String, actionId: String): SetSide? =
        SetSide.fromKey(prefs.getString(sideKey(date, actionId), null))

    fun setSideOverride(date: String, actionId: String, side: SetSide?) {
        prefs.edit().apply {
            if (side == null) remove(sideKey(date, actionId)) else putString(sideKey(date, actionId), side.key)
        }.apply()
    }

    private fun collapsedKey(date: String, actionId: String) = "collapsed:$date:$actionId"
    private fun autoKey(date: String, actionId: String) = "auto:$date:$actionId"
    private fun modeKey(date: String, actionId: String) = "mode:$date:$actionId"
    private fun sideKey(date: String, actionId: String) = "side:$date:$actionId"

    private companion object {
        const val PREFS = "fitnote_workout_card_state"
    }
}