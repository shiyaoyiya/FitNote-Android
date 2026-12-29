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

    /** 首页三步分步引导是否已经展示过（只展示一次，不随备份导出）。 */
    fun isHomeTourSeen(): Boolean = prefs.getBoolean(KEY_HOME_TOUR_SEEN, false)

    fun setHomeTourSeen(value: Boolean = true) {
        prefs.edit().putBoolean(KEY_HOME_TOUR_SEEN, value).apply()
    }

    private companion object {
        const val KEY_DISMISSED_FOREVER = "first_workout_guide_dismissed_forever"
        const val KEY_HOME_TOUR_SEEN = "home_guide_tour_seen"
    }
}