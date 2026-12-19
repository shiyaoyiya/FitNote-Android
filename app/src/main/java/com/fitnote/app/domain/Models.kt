package com.fitnote.app.domain

enum class SetType(val label: String) { NORMAL("普通"), DROP("递减"), INCREASING("递增"), REST_PAUSE("暂停"), COMPOUND("复合") }

enum class BodyweightMode(val label: String) {
    EXTERNAL("负重"),
    BODYWEIGHT("自重"),
    ASSISTED("辅助"),
    WEIGHTED("负重自重")
}

enum class SessionState { TODO, ACTIVE, COMPLETED, REST }

data class Stage(
    val id: String,
    val position: Int,
    val reps: Int,
    val weightKg: Double
)

data class Entry(
    val id: String,
    val actionId: String,
    val type: SetType,
    val isPlaceholder: Boolean,
    val stages: List<Stage>
)

data class PlannedAction(
    val actionId: String,
    val position: Int,
    val targetSets: Int
)

data class SessionFacts(
    val date: String,
    val isRestDay: Boolean = false,
    val plannedSets: Int = 0,
    val validSets: Int = 0,
    val startedAt: Long? = null,
    val lastActiveAt: Long? = null,
    val finishedAt: Long? = null,
    val reopenedAt: Long? = null,
    /** 计划内还没练满目标组数的动作数；>0 时即使总组数够了也不算完成。 */
    val unfinishedPlannedActions: Int = 0
)

data class SessionResolution(
    val state: SessionState,
    val endedAt: Long? = null,
    val shouldPersistCompletion: Boolean = false
)

data class BodyProfile(
    val gender: String = "未设置",
    val birthYearMonth: String = "",
    val heightCm: Double = 0.0,
    val weightKg: Double = 0.0,
    val activityFactor: Double = 1.2
)

data class BackupSummary(
    val days: Int,
    val actions: Int,
    val templates: Int,
    val entries: Int,
    val stages: Int,
    val archivedActions: Int,
    val ignoredEmptyDays: Int,
    val ignoredLegacyFields: List<String>,
    val isFull: Boolean,
    val rawDayKeys: Int = days
)

data class ThemeSettings(
    val themeMode: String = "system",
    val defaultRestSeconds: Int = 90,
    val autoFill: Boolean = true,
    val entryOrder: String = "weightFirst",
    val showTodayEntry: Boolean = true,
    val glassAutoDegrade: Boolean = true,
    val partBaselines: String = "",
    val bubbleFill: Boolean = true,
    val liquidGlassEnabled: Boolean = false,
    val idleMinutes: Int = TrainingRules.DEFAULT_IDLE_MINUTES,
    val autoStartRest: Boolean = true,
    val chestBackLegRestSeconds: Int = 180,
    val shoulderArmRestSeconds: Int = 120,
    val absRestSeconds: Int = 60
)
