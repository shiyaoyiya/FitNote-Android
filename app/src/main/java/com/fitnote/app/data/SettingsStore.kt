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

class SettingsStore(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val rest = intPreferencesKey("rest_seconds")
        val autoFill = booleanPreferencesKey("auto_fill")
        val entryOrder = stringPreferencesKey("entry_order")
        val today = booleanPreferencesKey("today_entry")
        val glass = booleanPreferencesKey("glass_auto_degrade")
        val baselines = stringPreferencesKey("part_baselines")
        val idle = intPreferencesKey("idle_minutes")
    }

    private fun read(p: Preferences) = ThemeSettings(
        themeMode = p[Keys.theme] ?: "system",
        defaultRestSeconds = p[Keys.rest] ?: 90,
        autoFill = p[Keys.autoFill] ?: true,
        entryOrder = p[Keys.entryOrder] ?: "weightFirst",
        showTodayEntry = p[Keys.today] ?: true,
        glassAutoDegrade = p[Keys.glass] ?: true,
        partBaselines = p[Keys.baselines] ?: "",
        idleMinutes = p[Keys.idle]?.let(TrainingRules::normalizeIdleMinutes)
            ?: TrainingRules.DEFAULT_IDLE_MINUTES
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
            p[Keys.glass] = next.glassAutoDegrade
            p[Keys.baselines] = next.partBaselines
            p[Keys.idle] = TrainingRules.normalizeIdleMinutes(next.idleMinutes)
        }
    }
    suspend fun inheritLegacyTheme(isDark: Boolean) = update { it.copy(themeMode = if (isDark) "dark" else "light") }
}
