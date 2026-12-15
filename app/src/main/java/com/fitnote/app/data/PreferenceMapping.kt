package com.fitnote.app.data

import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRules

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
    idleMinutes = TrainingRules.normalizeIdleMinutes(idleMinutes)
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
    idleMinutes = TrainingRules.normalizeIdleMinutes(idleMinutes),
    partBaselines = partBaselines
)
