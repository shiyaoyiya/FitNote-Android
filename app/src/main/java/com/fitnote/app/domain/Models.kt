package com.fitnote.app.domain

enum class SetType(val label: String) { NORMAL("普通"), DROP("递减"), INCREASING("递增"), REST_PAUSE("暂停"), COMPOUND("复合") }

enum class BodyweightMode(val label: String) {
    EXTERNAL("负重"),
    BODYWEIGHT("自重"),
    ASSISTED("辅助"),
    WEIGHTED("负重自重")
}

/** 自重类动作在训练卡片上可逐组切换的三种模式（顺序即下拉选项顺序）。 */
enum class SwitchableMode(val mode: BodyweightMode, val label: String) {
    BODYWEIGHT(BodyweightMode.BODYWEIGHT, "自重"),
    WEIGHTED(BodyweightMode.WEIGHTED, "负重"),
    ASSISTED(BodyweightMode.ASSISTED, "辅助")
}

/** 单边休息开启时给每条组记录打的侧别标记。 */
enum class SetSide(val key: String, val label: String) {
    LEFT("LEFT", "左侧"),
    RIGHT("RIGHT", "右侧");

    val other: SetSide get() = if (this == LEFT) RIGHT else LEFT

    companion object {
        fun fromKey(raw: String?): SetSide? = entries.firstOrNull { it.key == raw?.trim()?.uppercase() }
        fun labelOf(raw: String?): String = fromKey(raw)?.label.orEmpty()
    }
}

/** 休息结束提示音（媒体音量播放）。 */
enum class TimerSound(val key: String, val label: String) {
    CHIME("CHIME", "清脆三连"),
    BELL("BELL", "柔和钟声"),
    PULSE("PULSE", "电子脉冲"),
    BUZZ("BUZZ", "渐强蜂鸣"),
    VIBRATE_ONLY("VIBRATE_ONLY", "仅震动");

    companion object {
        fun fromKey(raw: String?): TimerSound =
            entries.firstOrNull { it.key == raw?.trim()?.uppercase() } ?: CHIME
    }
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
    val stages: List<Stage>,
    val side: String? = null,
    val mode: BodyweightMode? = null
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
    val themeMode: String = "light",
    val defaultRestSeconds: Int = 90,
    val autoFill: Boolean = true,
    val entryOrder: String = "weightFirst",
    val showTodayEntry: Boolean = true,
    val showQuickWeightEntry: Boolean = false,
    val glassAutoDegrade: Boolean = true,
    val partBaselines: String = "",
    val bubbleFill: Boolean = true,
    val liquidGlassEnabled: Boolean = false,
    val idleMinutes: Int = TrainingRules.DEFAULT_IDLE_MINUTES,
    val autoStartRest: Boolean = true,
    val chestBackLegRestSeconds: Int = 180,
    val shoulderArmRestSeconds: Int = 120,
    val absRestSeconds: Int = 60,
    val sideRestEnabled: Boolean = false,
    val sideRestSeconds: Int = 60,
    val timerSound: String = TimerSound.CHIME.key
)
