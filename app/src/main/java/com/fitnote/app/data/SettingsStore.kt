package com.fitnote.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.fitNoteDataStore by preferencesDataStore("fitnote_settings")

/** 同步镜像最近一次保存的主题，供首帧渲染前直接读取，避免先按默认主题画一帧再切换。 */
class ThemeModeCache(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("fitnote_ui_cache", Context.MODE_PRIVATE)

    fun read(): String? = prefs.getString(KEY_THEME, null)?.trim()?.lowercase()

    /** 缓存缺失时按浅色（App 默认主题）启动，避免系统深色设备先闪一帧深色。 */
    fun readOrDefault(): String = read()?.takeIf { it == "system" || it == "light" || it == "dark" } ?: "light"

    fun write(themeMode: String) {
        prefs.edit().putString(KEY_THEME, themeMode.trim().lowercase()).commit()
    }

    /** 旧版本默认主题是“跟随系统/深色”，升级后首次启动一次性切到默认浅色。 */
    fun needsDefaultLightMigration(): Boolean = !prefs.getBoolean(KEY_DEFAULT_LIGHT_MIGRATED, false)

    fun markDefaultLightMigrated() {
        prefs.edit().putBoolean(KEY_DEFAULT_LIGHT_MIGRATED, true).apply()
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_DEFAULT_LIGHT_MIGRATED = "default_light_migrated_v1"
    }
}

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val rest = intPreferencesKey("rest_seconds")
        val autoFill = booleanPreferencesKey("auto_fill")
        val entryOrder = stringPreferencesKey("entry_order")
        val today = booleanPreferencesKey("today_entry")
        val quickWeight = booleanPreferencesKey("quick_weight_entry")
        val glass = booleanPreferencesKey("glass_auto_degrade")
        val baselines = stringPreferencesKey("part_baselines")
        val idle = intPreferencesKey("idle_minutes")
        val autoStartRest = booleanPreferencesKey("auto_start_rest")
        val restChestBackLeg = intPreferencesKey("rest_chest_back_leg_seconds")
        val restShoulderArm = intPreferencesKey("rest_shoulder_arm_seconds")
        val restAbs = intPreferencesKey("rest_abs_seconds")
        val sideRestEnabled = booleanPreferencesKey("side_rest_enabled")
        val sideRestSeconds = intPreferencesKey("side_rest_seconds")
        val timerSound = stringPreferencesKey("timer_sound")
    }

    private fun read(p: Preferences) = ThemeSettings(
        themeMode = p[Keys.theme] ?: "light",
        defaultRestSeconds = p[Keys.rest] ?: 90,
        autoFill = p[Keys.autoFill] ?: true,
        entryOrder = p[Keys.entryOrder] ?: "weightFirst",
        showTodayEntry = p[Keys.today] ?: true,
        showQuickWeightEntry = (p[Keys.quickWeight] ?: false) && (p[Keys.today] ?: true),
        glassAutoDegrade = p[Keys.glass] ?: true,
        partBaselines = p[Keys.baselines] ?: "",
        idleMinutes = p[Keys.idle]?.let(TrainingRules::normalizeIdleMinutes)
            ?: TrainingRules.DEFAULT_IDLE_MINUTES,
        autoStartRest = p[Keys.autoStartRest] ?: true,
        chestBackLegRestSeconds = p[Keys.restChestBackLeg] ?: 180,
        shoulderArmRestSeconds = p[Keys.restShoulderArm] ?: 120,
        absRestSeconds = p[Keys.restAbs] ?: 60,
        sideRestEnabled = p[Keys.sideRestEnabled] ?: false,
        sideRestSeconds = (p[Keys.sideRestSeconds] ?: 60).coerceIn(15, 120),
        timerSound = p[Keys.timerSound] ?: com.fitnote.app.domain.TimerSound.CHIME.key
    )

    val settings: Flow<ThemeSettings> = context.fitNoteDataStore.data.map(::read)
    suspend fun update(transform: (ThemeSettings) -> ThemeSettings) {
        context.fitNoteDataStore.edit { p ->
            val current = read(p)
            val next = transform(current)
            p[Keys.theme] = next.themeMode
            p[Keys.rest] = next.defaultRestSeconds.coerceIn(15, 600)
            p[Keys.autoFill] = next.autoFill
            p[Keys.entryOrder] = next.entryOrder
            p[Keys.today] = next.showTodayEntry
            p[Keys.quickWeight] = next.showQuickWeightEntry && next.showTodayEntry
            p[Keys.glass] = next.glassAutoDegrade
            p[Keys.baselines] = next.partBaselines
            p[Keys.idle] = TrainingRules.normalizeIdleMinutes(next.idleMinutes)
            p[Keys.autoStartRest] = next.autoStartRest
            p[Keys.restChestBackLeg] = next.chestBackLegRestSeconds.coerceIn(15, 600)
            p[Keys.restShoulderArm] = next.shoulderArmRestSeconds.coerceIn(15, 600)
            p[Keys.restAbs] = next.absRestSeconds.coerceIn(15, 600)
            p[Keys.sideRestEnabled] = next.sideRestEnabled
            p[Keys.sideRestSeconds] = next.sideRestSeconds.coerceIn(15, 120)
            p[Keys.timerSound] = next.timerSound
        }
    }
    suspend fun inheritLegacyTheme(isDark: Boolean) = update { it.copy(themeMode = if (isDark) "dark" else "light") }
}
