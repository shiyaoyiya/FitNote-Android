package com.fitnote.app.data

import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRules

fun TrainingPreferencesEntity.toThemeSettings() = ThemeSettings(
    themeMode = themeMode,
    defaultRestSeconds = defaultRestSeconds,
    autoFill = autoFill,
    entryOrder = entryOrder,
    showTodayEntry = showTodayEntry,
    showQuickWeightEntry = showQuickWeightEntry && showTodayEntry,
    glassAutoDegrade = glassAutoDegrade,
    partBaselines = partBaselines,
    bubbleFill = bubbleFill,
    liquidGlassEnabled = liquidGlassEnabled,
    idleMinutes = TrainingRules.normalizeIdleMinutes(idleMinutes),
    autoStartRest = autoStartRest,
    chestBackLegRestSeconds = chestBackLegRestSeconds.coerceIn(15, 600),
    shoulderArmRestSeconds = shoulderArmRestSeconds.coerceIn(15, 600),
    absRestSeconds = absRestSeconds.coerceIn(15, 600),
    sideRestEnabled = sideRestEnabled,
    sideRestSeconds = sideRestSeconds.coerceIn(15, 120),
    timerSound = com.fitnote.app.domain.TimerSound.fromKey(timerSound).key
)

fun ThemeSettings.toEntity() = TrainingPreferencesEntity(
    themeMode = themeMode,
    defaultRestSeconds = defaultRestSeconds.coerceIn(15, 600),
    autoFill = autoFill,
    entryOrder = if (entryOrder == "repsFirst") "repsFirst" else "weightFirst",
    showTodayEntry = showTodayEntry,
    showQuickWeightEntry = showQuickWeightEntry && showTodayEntry,
    glassAutoDegrade = glassAutoDegrade,
    bubbleFill = bubbleFill,
    liquidGlassEnabled = liquidGlassEnabled,
    idleMinutes = TrainingRules.normalizeIdleMinutes(idleMinutes),
    partBaselines = partBaselines,
    autoStartRest = autoStartRest,
    chestBackLegRestSeconds = chestBackLegRestSeconds.coerceIn(15, 600),
    shoulderArmRestSeconds = shoulderArmRestSeconds.coerceIn(15, 600),
    absRestSeconds = absRestSeconds.coerceIn(15, 600),
    sideRestEnabled = sideRestEnabled,
    sideRestSeconds = sideRestSeconds.coerceIn(15, 120),
    timerSound = com.fitnote.app.domain.TimerSound.fromKey(timerSound).key
)
