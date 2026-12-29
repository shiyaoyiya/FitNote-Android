package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity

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

/**
 * 动作级「记录方式」三选一：
 * - [STANDARD] 常规：记总重量，容量 ×1；
 * - [WEIGHT_X2] 单侧计重：重量只填一侧，容量 ×2；不分左右、不用单边休息（双手同时做或单手轮流做都归这类）；
 * - [SIDE_SPLIT] 分侧训练：左右分开做、左右各记一组，换侧使用单边休息，容量已天然覆盖两侧（不再 ×2）。
 */
enum class ActionRecordMode(
    val key: String,
    val label: String,
    /** 动作库卡片、训练卡片、模板详情/导出等处的胶囊文案；空串表示不显示标识。 */
    val capsule: String
) {
    STANDARD("STANDARD", "常规", ""),
    WEIGHT_X2("WEIGHT_X2", "单侧计重", ""),
    SIDE_SPLIT("SIDE_SPLIT", "单侧间歇", "单侧间歇");

    /** 容量口径：常规 ×1；单侧计重和分侧训练的无侧别整组记录都按 ×2。 */
    val doublesWholeEntryVolume: Boolean get() = this != STANDARD

    companion object {
        fun fromKey(raw: String?): ActionRecordMode? =
            entries.firstOrNull { it.key == raw?.trim()?.uppercase() }

        /** 新字段缺失/不识别（旧数据）时按旧的 isUnilateral 布尔值回退：勾过的当单侧计重，否则常规。 */
        fun resolve(raw: String?, legacyUnilateral: Boolean): ActionRecordMode =
            fromKey(raw) ?: if (legacyUnilateral) WEIGHT_X2 else STANDARD
    }
}

/** 读取动作当前生效的记录方式；旧数据（无 recordMode）按 isUnilateral 回退。 */
fun ActionEntity?.resolvedRecordMode(): ActionRecordMode =
    if (this == null) ActionRecordMode.STANDARD
    else ActionRecordMode.resolve(recordMode, isUnilateral)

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
    val sideRestSeconds: Int = 60,
    val timerSound: String = TimerSound.CHIME.key
)
