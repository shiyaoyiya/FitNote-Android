package com.fitnote.app

import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TrainingDraftEntity
import com.fitnote.app.domain.SessionState
import com.fitnote.app.domain.SetType
import com.fitnote.app.domain.TrainingRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/** Owns formal set writes, placeholder conversion and draft persistence. */
internal class TrainingEntryCoordinator(
    private val db: AppDatabase,
    private val scope: CoroutineScope,
    private val sessions: TrainingSessionCoordinator,
    private val notify: (String) -> Unit
) {
    private val dao = db.dao()

    private fun today() = LocalDate.now().toString()

    fun saveEntry(
        date: String,
        actionId: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        editingId: String? = null,
        side: String? = null,
        mode: String? = null
    ) = scope.launch(Dispatchers.IO) {
        val validStages = inputStages.filter { it.first > 0 && it.second.isFinite() }
        if (validStages.isEmpty()) {
            if (editingId != null) {
                val wasPlaceholder = deleteEntryInternal(editingId)
                if (wasPlaceholder != null) {
                    if (!wasPlaceholder) sessions.reconcileSessions()
                    notify(if (wasPlaceholder) "占位组已删除，训练进度和其他结果未改变" else "组记录已删除")
                }
            }
            return@launch
        }
        try {
            writeFormalEntry(date, actionId, type, validStages, editingId, requirePlaceholder = false, side = side, mode = mode)
        } catch (e: Exception) {
            notify("本组保存失败：${e.message ?: "写入错误"}")
            return@launch
        }
        sessions.reconcileSessions()
        notify("本组已保存")
    }

    fun convertPlaceholder(
        id: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        side: String? = null,
        mode: String? = null
    ) = scope.launch(Dispatchers.IO) {
        val validStages = validStagesOrNull(inputStages)
        if (validStages == null) {
            notify("占位组未转换：请至少填写一个有效阶段；次数需为正整数，重量需为有效数字")
            return@launch
        }
        try {
            val placeholder = dao.entries().firstOrNull { it.id == id }
                ?: error("占位组不存在或已被删除")
            require(placeholder.isPlaceholder) { "该组已不是占位组，请刷新后重试" }
            writeFormalEntry(
                placeholder.date,
                placeholder.actionId,
                type,
                validStages,
                editingId = id,
                requirePlaceholder = true,
                side = side,
                mode = mode
            )
        } catch (e: Exception) {
            notify("占位组转换失败，原占位组未改变：${e.message ?: "写入错误"}")
            return@launch
        }
        sessions.reconcileSessions()
        notify("占位组已转换为${type.label}正式组，并计入训练结果")
    }

    private fun validStagesOrNull(input: List<Pair<Int, Double>>): List<Pair<Int, Double>>? =
        input.takeIf { stages ->
            stages.isNotEmpty() && stages.all { (reps, weight) -> reps > 0 && weight.isFinite() }
        }

    private suspend fun writeFormalEntry(
        date: String,
        actionId: String,
        type: SetType,
        validStages: List<Pair<Int, Double>>,
        editingId: String?,
        requirePlaceholder: Boolean,
        side: String? = null,
        mode: String? = null
    ) {
        val now = System.currentTimeMillis()
        val isToday = date == today()
        db.withTransaction {
            val existingEntry = editingId?.let { id -> dao.entries().firstOrNull { it.id == id } }
            if (requirePlaceholder) {
                require(existingEntry?.isPlaceholder == true) { "占位组不存在或已改变" }
            } else {
                require(existingEntry?.isPlaceholder != true) { "占位组必须通过转换操作写入正式阶段" }
            }
            val storedDay = dao.days().firstOrNull { it.date == date }
            val day = storedDay ?: DayEntity(date)
            val snapshot = dao.dayTemplates().firstOrNull { it.date == date && !it.isAerobic }?.id
                ?: existingEntry?.templateId
            val entryId = existingEntry?.id ?: "u:${UUID.randomUUID()}"
            val position = existingEntry?.position
                ?: (dao.entries().filter { it.date == date && it.actionId == actionId }
                    .maxOfOrNull { it.position }?.plus(1) ?: 0)
            val oldFacts = if (isToday) sessions.databaseSessionFacts(day) else null
            dao.deleteStagesForEntry(entryId)
            dao.putEntry(
                EntryEntity(
                    entryId,
                    date,
                    snapshot,
                    actionId,
                    position,
                    type.name,
                    isPlaceholder = false,
                    createdAt = existingEntry?.createdAt?.takeIf { it > 0 } ?: now,
                    updatedAt = now,
                    side = TrainingRules.normalizeSide(side) ?: existingEntry?.side,
                    mode = normalizeEntryMode(mode) ?: existingEntry?.mode
                )
            )
            dao.putStages(
                validStages.mapIndexed { index, (reps, weight) ->
                    StageEntity("$entryId:${UUID.randomUUID()}:$index", entryId, index, reps, weight)
                }
            )
            if (oldFacts != null) {
                val wasCompleted = TrainingRules.resolveSession(
                    oldFacts,
                    now,
                    idleMinutes = sessions.configuredIdleMinutes()
                ).state == SessionState.COMPLETED && oldFacts.validSets > 0
                dao.putDay(
                    day.copy(
                        isRestDay = false,
                        color = if (day.isRestDay) "" else day.color,
                        restReason = "",
                        startedAt = day.startedAt ?: now,
                        lastActiveAt = now,
                        finishedAt = null,
                        reopenedAt = if (wasCompleted) now else day.reopenedAt
                    )
                )
            } else if (storedDay == null) {
                dao.putDay(day)
            }
        }
    }

    fun addPlaceholder(date: String, actionId: String) = scope.launch(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            db.withTransaction {
                require(dao.actions().any { it.id == actionId }) { "动作不存在或已不可用" }
                val snapshot = dao.dayTemplates().firstOrNull { it.date == date && !it.isAerobic }?.id
                val position = dao.entries()
                    .filter { it.date == date && it.actionId == actionId }
                    .maxOfOrNull { it.position }
                    ?.plus(1) ?: 0
                dao.putEntry(
                    EntryEntity(
                        id = "p:${UUID.randomUUID()}",
                        date = date,
                        templateId = snapshot,
                        actionId = actionId,
                        position = position,
                        type = SetType.NORMAL.name,
                        isPlaceholder = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (dao.days().none { it.date == date }) dao.putDay(DayEntity(date))
            }
            notify("占位组已添加，不计入有效组、容量、训练进度和活跃时间")
        } catch (e: Exception) {
            notify("占位组添加失败：${e.message ?: "写入错误"}")
        }
    }

    private suspend fun deleteEntryInternal(id: String): Boolean? {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val current = dao.entries().firstOrNull { it.id == id } ?: return@withTransaction null
            val wasPlaceholder = current.isPlaceholder
            val wasValid = !current.isPlaceholder && dao.stages().any { it.entryId == id }
            val day = dao.days().firstOrNull { it.date == current.date }
            val oldFacts = if (current.date == today() && wasValid && day != null) {
                sessions.databaseSessionFacts(day)
            } else {
                null
            }
            val wasCompleted = oldFacts?.let {
                TrainingRules.resolveSession(
                    it,
                    now,
                    idleMinutes = sessions.configuredIdleMinutes()
                ).state == SessionState.COMPLETED
            } == true
            dao.deleteStagesForEntry(id)
            dao.deleteEntry(id)
            if (day != null && !day.isRestDay && oldFacts != null) {
                val remaining = sessions.databaseSessionFacts(day).validSets
                dao.putDay(
                    if (remaining == 0) {
                        day.copy(startedAt = null, lastActiveAt = null, finishedAt = null, reopenedAt = null)
                    } else {
                        day.copy(
                            lastActiveAt = now,
                            finishedAt = null,
                            reopenedAt = if (wasCompleted) now else day.reopenedAt
                        )
                    }
                )
            }
            wasPlaceholder
        }
    }

    fun deleteEntry(id: String) = scope.launch(Dispatchers.IO) {
        val wasPlaceholder = try {
            deleteEntryInternal(id) ?: return@launch
        } catch (e: Exception) {
            notify("组记录删除失败：${e.message ?: "写入错误"}")
            return@launch
        }
        if (!wasPlaceholder) sessions.reconcileSessions()
        notify(if (wasPlaceholder) "占位组已删除，训练进度和其他结果未改变" else "组记录已删除")
    }

    fun saveDraft(
        date: String,
        templateId: String?,
        scroll: Int,
        weight: String,
        reps: String,
        actionId: String?
    ) = scope.launch(Dispatchers.IO) {
        dao.putDraft(
            TrainingDraftEntity(
                date,
                templateId,
                scroll,
                weight.take(12),
                reps.take(8),
                actionId,
                System.currentTimeMillis()
            )
        )
    }

    fun clearDraft(date: String) = scope.launch(Dispatchers.IO) { dao.deleteDraft(date) }

    private fun normalizeEntryMode(raw: String?): String? = raw?.trim()?.uppercase()?.takeIf { value ->
        runCatching { com.fitnote.app.domain.BodyweightMode.valueOf(value) }.isSuccess
    }
}
