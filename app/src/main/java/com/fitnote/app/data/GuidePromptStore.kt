package com.fitnote.app.data

import android.content.Context

/** 本机保存「第一次训练新手指引弹窗」的永久关闭开关，不随备份导出或恢复。 */
class GuidePromptStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("fitnote_guide_prompt", Context.MODE_PRIVATE)

    fun isDismissedForever(): Boolean = prefs.getBoolean(KEY_DISMISSED_FOREVER, false)

    fun setDismissedForever(value: Boolean = true) {
        prefs.edit().putBoolean(KEY_DISMISSED_FOREVER, value).apply()
    }

    private companion object {
        const val KEY_DISMISSED_FOREVER = "first_workout_guide_dismissed_forever"
    }
}