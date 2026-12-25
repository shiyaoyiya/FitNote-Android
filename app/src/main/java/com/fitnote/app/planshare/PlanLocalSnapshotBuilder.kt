package com.fitnote.app.planshare

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules

/**
 * 从本地已保存的分化计划冻结一份分享快照。快照在表单打开时一次性生成，
 * 之后本地计划再修改不影响本次待审核内容。
 *
 * 校验语义对齐 `TrainingPlanRules.resolveDay`：槽位缺失/停用 → 休息；槽位启用但模板
 * 已删除/归档 → 拦下；模板没有有效动作 → 拦下。
 */
object PlanLocalSnapshotBuilder {

    data class FrozenResult(
        val snapshot: PlanSnapshot,
        val mode: String,
        val length: Int
    )

    fun build(
        plan: PlanEntity?,
        slots: List<PlanSlotEntity>,
        templates: List<TemplateEntity>,
        actions: List<ActionEntity>,
        templateActions: List<TemplateActionEntity>
    ): Result<FrozenResult> = runCatching {
        requireNotNull(plan) { "当前还没有已保存的分化计划" }
        require(plan.enabled) { "分化计划已停用，请先启用后再分享" }

        val mode = TrainingPlanRules.normalizeMode(plan.mode)
        val rawLength = TrainingPlanRules.planLength(mode, plan.cycleLength)
        if (mode == "cycle") {
            require(plan.cycleLength <= PlanSnapshot.MAX_SHARE_CYCLE_DAYS) {
                "循环计划最长 ${PlanSnapshot.MAX_SHARE_CYCLE_DAYS} 天，当前 ${plan.cycleLength} 天，请缩短后再分享"
            }
        }
        val length = rawLength

        val activeTemplates = templates.filter { it.deletedAt == null }
        val activeById = activeTemplates.associateBy { it.id }
        val activeActions = actions.filter { it.deletedAt == null && !it.archived }
        val actionsById = activeActions.associateBy { it.id }
        val linksByTemplate = templateActions
            .filter { it.templateId in activeById }
            .groupBy { it.templateId }
            .mapValues { entry -> entry.value.sortedBy { it.position } }
        val slotsByDay = slots
            .filter { TrainingPlanRules.normalizeMode(it.mode) == mode }
            .associateBy { it.dayIndex }

        val days = (0 until length).map { index ->
            val dayNumber = index + 1
            val slot = slotsByDay[index]
            if (slot == null || !slot.enabled) {
                SnapshotDay(dayNumber, SnapshotDay.KIND_REST, null, null, emptyList())
            } else {
                val template = slot.templateId?.let(activeById::get)
                if (template == null) {
                    val label = slot.templateName.ifBlank { "未知模板" }
                    throw IllegalArgumentException(
                        "第 $dayNumber 天的模板「$label」已删除或归档"
                    )
                }
                val validLinks = linksByTemplate[template.id].orEmpty().mapNotNull { link ->
                    val action = actionsById[link.actionId] ?: return@mapNotNull null
                    val name = action.name.trim()
                    if (name.isEmpty()) return@mapNotNull null
                    if (link.targetSets !in 1..20) return@mapNotNull null
                    SnapshotAction(name, link.targetSets)
                }
                require(validLinks.isNotEmpty()) {
                    "第 $dayNumber 天的模板「${template.name}」没有可用动作"
                }
                SnapshotDay(
                    day = dayNumber,
                    kind = SnapshotDay.KIND_TRAINING,
                    templateName = template.name.trim(),
                    color = PlanSnapshotRules.normalizeColor(template.color),
                    actions = validLinks
                )
            }
        }

        val snapshot = PlanSnapshot(
            version = PlanSnapshot.VERSION,
            mode = mode,
            length = length,
            days = days
        )
        PlanSnapshotRules.validate(snapshot).getOrThrow()
        FrozenResult(snapshot, mode, length)
    }
}
