package com.fitnote.app.planshare

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.TemplateEntity
import java.util.UUID

/** 本次导入中某个动作的落地决策：复用本地同名唯一动作，否则新建。 */
data class PlannedAction(
    val remoteName: String,
    val targetSets: Int,
    val localActionId: String,
    val createsAction: Boolean
)

/** 本次导入中某个内嵌模板的落地决策：一律新建副本，重名顺延后缀。 */
data class PlannedTemplate(
    val dayIndex: Int,
    val snapshotName: String,
    val color: String,
    val localTemplateId: String,
    val actions: List<PlannedAction>
)

data class PlanImportPlan(
    val templates: List<PlannedTemplate>,
    val newActionIds: List<String>
)

/**
 * 导入落地的纯逻辑规划：基于本地现有动作/模板决定复用与副本命名，不落库。
 * Room 协调器只负责把规划结果在单事务里写下去。
 */
object PlanImportPlanner {

    fun plan(
        snapshot: PlanSnapshot,
        localActions: List<ActionEntity>,
        localTemplates: List<TemplateEntity>
    ): PlanImportPlan {
        val activeActions = localActions.filter { it.deletedAt == null && !it.archived }
        val byName = activeActions.groupBy { it.name.trim() }
        val activeTemplates = localTemplates.filter { it.deletedAt == null }
        val occupiedNames = activeTemplates.mapTo(mutableSetOf()) { it.name.trim().lowercase() }

        val plannedTemplates = snapshot.days.filter { it.isTraining }.map { day ->
            val sourceName = day.templateName?.trim().orEmpty()
            val copyName = nextCopyName(sourceName, occupiedNames)
            occupiedNames.add(copyName.lowercase())
            val plannedActions = day.actions.map { remote ->
                val matched = byName[remote.name.trim()]?.singleOrNull()
                if (matched != null) {
                    PlannedAction(
                        remoteName = remote.name,
                        targetSets = remote.targetSets,
                        localActionId = matched.id,
                        createsAction = false
                    )
                } else {
                    val newId = "u:${UUID.randomUUID()}"
                    PlannedAction(
                        remoteName = remote.name,
                        targetSets = remote.targetSets,
                        localActionId = newId,
                        createsAction = true
                    )
                }
            }
            PlannedTemplate(
                dayIndex = day.day - 1,
                snapshotName = copyName,
                color = day.color ?: PlanSnapshot.DEFAULT_COLOR,
                localTemplateId = "u:${UUID.randomUUID()}",
                actions = plannedActions
            )
        }

        val newActionIds = plannedTemplates.flatMap { it.actions.filter(PlannedAction::createsAction) }
            .map { it.localActionId }
            .distinct()
        return PlanImportPlan(templates = plannedTemplates, newActionIds = newActionIds)
    }

    internal fun nextCopyName(sourceName: String, occupiedNames: Set<String>): String {
        val trimmed = sourceName.trim()
        val base = "$trimmed（共享）"
        if (base.lowercase() !in occupiedNames) return base
        var suffix = 2
        while (true) {
            val candidate = "$trimmed（共享 $suffix）"
            if (candidate.lowercase() !in occupiedNames) return candidate
            suffix++
        }
    }
}
