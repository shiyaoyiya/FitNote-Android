package com.fitnote.app.data

import com.fitnote.app.domain.ThemeSettings

fun TrainingPreferencesEntity.toThemeSettings() = ThemeSettings(
    themeMode = themeMode,
    defaultRestSeconds = defaultRestSeconds,
    autoFill = autoFill,
    entryOrder = entryOrder,
    showTodayEntry = showTodayEntry,
    glassAutoDegrade = glassAutoDegrade,
    partBaselines = partBaselines,
    bubbleFill = bubbleFill,
    liquidGlassEnabled = liquidGlassEnabled,
    idleMinutes = idleMinutes
)

fun ThemeSettings.toEntity() = TrainingPreferencesEntity(
    themeMode = themeMode,
    defaultRestSeconds = defaultRestSeconds.coerceIn(15, 600),
    autoFill = autoFill,
    entryOrder = if (entryOrder == "repsFirst") "repsFirst" else "weightFirst",
    showTodayEntry = showTodayEntry,
    glassAutoDegrade = glassAutoDegrade,
    bubbleFill = bubbleFill,
    liquidGlassEnabled = liquidGlassEnabled,
    idleMinutes = idleMinutes.takeIf { it in setOf(30, 60, 90, 120) } ?: 90,
    partBaselines = partBaselines
)
