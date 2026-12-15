package com.fitnote.app.data

import androidx.room.withTransaction

sealed interface DayActionChangeResult {
    data object Applied : DayActionChangeResult
    data object AlreadyPresent : DayActionChangeResult
    data class NeedsConfirmation(
        val actionId: String,
        val validSetCount: Int
    ) : DayActionChangeResult
    data class Rejected(val reason: String) : DayActionChangeResult
}

/**
 * Changes only the selected day's action snapshot. Template definitions and recorded sets are
 * never rewritten; removing an action hides its day row so existing facts keep their action id.
 */
class DayActionService(private val db: AppDatabase) {
    suspend fun add(date: String, actionId: String): DayActionChangeResult = db.withTransaction {
        val dao = db.dao()
        val snapshot = primarySnapshot(dao, date)
            ?: return@withTransaction DayActionChangeResult.Rejected("当天尚未安排模板")
        val action = dao.actions().firstOrNull {
            it.id == actionId && it.deletedAt == null && !it.archived
        } ?: return@withTransaction DayActionChangeResult.Rejected("动作不存在或已从动作库移除")
        val rows = rowsFor(dao, date, snapshot.id)
        val existing = rows.firstOrNull { it.actionId == actionId }
        if (existing?.included == true) {
            return@withTransaction DayActionChangeResult.AlreadyPresent
        }
        val position = rows.filter { it.included }.maxOfOrNull { it.position }?.plus(1) ?: 0
        val added = existing?.copy(position = position, included = true)
            ?: DayActionEntity(date, snapshot.id, action.id, position, targetSets = 0)
        dao.putDayActions(listOf(added))
        DayActionChangeResult.Applied
    }

    suspend fun remove(
        date: String,
        actionId: String,
        confirmed: Boolean = false
    ): DayActionChangeResult = db.withTransaction {
        val dao = db.dao()
        val snapshot = primarySnapshot(dao, date)
            ?: return@withTransaction DayActionChangeResult.Rejected("当天尚未安排模板")
        val rows = rowsFor(dao, date, snapshot.id)
        val existing = rows.firstOrNull { it.actionId == actionId }
        if (existing?.included == false) return@withTransaction DayActionChangeResult.Applied

        val entries = dao.entries().filter { it.date == date && it.actionId == actionId }
        val stageEntryIds = dao.stages().mapTo(mutableSetOf()) { it.entryId }
        val validSetCount = entries.count { !it.isPlaceholder && it.id in stageEntryIds }
        if (validSetCount > 0 && !confirmed) {
            return@withTransaction DayActionChangeResult.NeedsConfirmation(
                actionId = actionId,
                validSetCount = validSetCount
            )
        }

        val hidden = existing?.copy(included = false)
            ?: DayActionEntity(
                date = date,
                templateId = snapshot.id,
                actionId = actionId,
                position = rows.maxOfOrNull { it.position }?.plus(1) ?: 0,
                targetSets = 0,
                included = false
            )
        dao.putDayActions(listOf(hidden))
        DayActionChangeResult.Applied
    }

    suspend fun reorder(
        date: String,
        orderedActionIds: List<String>
    ): DayActionChangeResult = db.withTransaction {
        val dao = db.dao()
        val snapshot = primarySnapshot(dao, date)
            ?: return@withTransaction DayActionChangeResult.Rejected("当天尚未安排模板")
        if (orderedActionIds.distinct().size != orderedActionIds.size) {
            return@withTransaction DayActionChangeResult.Rejected("当天动作顺序不能重复")
        }
        val rows = rowsFor(dao, date, snapshot.id)
        val controlledIds = rows.mapTo(mutableSetOf()) { it.actionId }
        val implicitEntryIds = dao.entries()
            .asSequence()
            .filter { it.date == date && it.actionId !in controlledIds }
            .map { it.actionId }
            .distinct()
            .toList()
        val expectedIds = rows.filter { it.included }.map { it.actionId } + implicitEntryIds
        if (orderedActionIds.size != expectedIds.size || orderedActionIds.toSet() != expectedIds.toSet()) {
            return@withTransaction DayActionChangeResult.Rejected("当天动作集合已变化，请重试")
        }

        val orderedRows = orderedActionIds.mapIndexed { index, actionId ->
            rows.firstOrNull { it.actionId == actionId }?.copy(position = index, included = true)
                ?: DayActionEntity(date, snapshot.id, actionId, index, targetSets = 0)
        }
        val hiddenRows = rows.filter { !it.included }
            .sortedWith(compareBy<DayActionEntity> { it.position }.thenBy { it.actionId })
            .mapIndexed { index, row ->
                row.copy(position = orderedActionIds.size + index)
            }
        dao.putDayActions(orderedRows + hiddenRows)
        DayActionChangeResult.Applied
    }

    private suspend fun primarySnapshot(dao: FitNoteDao, date: String): DayTemplateEntity? =
        dao.dayTemplates()
            .filter { it.date == date && !it.isAerobic }
            .minWithOrNull(compareBy<DayTemplateEntity> { it.position }.thenBy { it.id })

    private suspend fun rowsFor(
        dao: FitNoteDao,
        date: String,
        templateId: String
    ): List<DayActionEntity> = dao.dayActions()
        .filter { it.date == date && it.templateId == templateId }
        .sortedBy { it.position }
}
