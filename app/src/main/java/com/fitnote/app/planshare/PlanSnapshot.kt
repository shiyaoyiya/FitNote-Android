package com.fitnote.app.planshare

import com.fitnote.app.domain.TrainingPlanRules

/**
 * 计划分享快照（planData，version 1）。与 `planexchange.PlanTextCodec` 的交换文本完全独立：
 * 这里冻结的是每天的模板名、颜色、动作与目标组数，不依赖接收方本地已有同名模板。
 *
 * 纯 JVM 逻辑：不触碰 Room / Android，便于单元测试覆盖校验、摘要派生与编解码。
 */
data class SnapshotAction(
    val name: String,
    val targetSets: Int
)

data class SnapshotDay(
    val day: Int,
    val kind: String,
    val templateName: String?,
    val color: String?,
    val actions: List<SnapshotAction>
) {
    val isTraining: Boolean get() = kind == KIND_TRAINING

    companion object {
        const val KIND_TRAINING = "training"
        const val KIND_REST = "rest"
    }
}

data class PlanStripDay(
    val day: Int,
    val kind: String,
    val templateName: String?,
    val color: String?
)

data class PlanSnapshot(
    val version: Int = 1,
    val mode: String,
    val length: Int,
    val days: List<SnapshotDay>
) {
    val trainingDayCount: Int get() = days.count { it.isTraining }
    val templateCount: Int
        get() = days.filter { it.isTraining }
            .mapNotNull { it.templateName?.trim()?.lowercase() }
            .distinct()
            .size
    val actionCount: Int get() = days.sumOf { it.actions.size }
    val totalSets: Int get() = days.sumOf { day -> day.actions.sumOf { it.targetSets } }

    val dayStrip: List<PlanStripDay>
        get() = days.map { PlanStripDay(it.day, it.kind, it.templateName, it.color) }

    companion object {
        const val VERSION = 1
        const val DEFAULT_COLOR = "#378BFF"
        const val MAX_SHARE_CYCLE_DAYS = 14
        val COLOR_PATTERN = Regex("^#[0-9A-F]{6}$")
    }
}

/** 计划分享快照的校验与摘要派生，前后端同一套规则（契约 v1）。 */
object PlanSnapshotRules {

    fun normalizeColor(raw: String?): String {
        val color = raw?.trim()?.uppercase().orEmpty()
        return if (PlanSnapshot.COLOR_PATTERN.matches(color)) color else PlanSnapshot.DEFAULT_COLOR
    }

    /**
     * 校验一份快照。失败返回可读的中文消息（尽可能指明第几天）；成功返回 Unit。
     * @param requireTrainingDay 是否要求至少一个训练日（提交时要求；下载/导入时同样拦截全休息）。
     */
    fun validate(snapshot: PlanSnapshot, requireTrainingDay: Boolean = true): Result<Unit> = runCatching {
        require(snapshot.version == PlanSnapshot.VERSION) { "快照版本不支持" }
        require(snapshot.mode == "cycle" || snapshot.mode == "weekly") { "计划模式必须是 cycle 或 weekly" }
        if (snapshot.mode == "weekly") {
            require(snapshot.length == 7) { "周计划必须为 7 天" }
        } else {
            require(snapshot.length in 1..PlanSnapshot.MAX_SHARE_CYCLE_DAYS) {
                "循环计划天数需在 1 到 ${PlanSnapshot.MAX_SHARE_CYCLE_DAYS} 天之间"
            }
        }
        require(snapshot.days.size == snapshot.length) { "逐日安排必须正好有 ${snapshot.length} 天" }
        val seen = mutableSetOf<Int>()
        snapshot.days.forEachIndexed { index, day ->
            require(day.day == index + 1 && seen.add(day.day)) {
                "日号必须从 1 到 ${snapshot.length} 连续且不重复"
            }
            require(day.kind == SnapshotDay.KIND_TRAINING || day.kind == SnapshotDay.KIND_REST) {
                "第 ${day.day} 天的类型无效"
            }
            if (day.isTraining) {
                val name = day.templateName?.trim().orEmpty()
                require(name.isNotEmpty()) { "第 ${day.day} 天缺少模板名称" }
                require(day.actions.isNotEmpty()) { "第 ${day.day} 天的模板「$name」至少需要 1 个动作" }
                day.actions.forEach { action ->
                    require(action.name.isNotBlank()) { "第 ${day.day} 天存在动作名为空的动作" }
                    require(action.targetSets in 1..20) {
                        "第 ${day.day} 天的动作「${action.name}」目标组数需在 1 到 20 之间"
                    }
                }
            }
        }
        if (requireTrainingDay) {
            require(snapshot.trainingDayCount >= 1) { "全休息的计划不能分享" }
        }
    }
}
