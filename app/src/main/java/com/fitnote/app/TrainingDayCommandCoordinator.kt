package com.fitnote.app

import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionChangeResult
import com.fitnote.app.data.DayActionService
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTypeResult
import com.fitnote.app.data.DayTypeService
import com.fitnote.app.data.EntryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owns day action ordering and rest/aerobic classification commands. */
internal class TrainingDayCommandCoordinator(
    db: AppDatabase,
    private val scope: CoroutineScope,
    private val days: StateFlow<List<DayEntity>>,
    private val entries: StateFlow<List<EntryEntity>>,
    private val reconcileSessions: suspend () -> Unit,
    private val notify: (String) -> Unit
) {
    private val db = db
    private val dao = db.dao()
    private val dayTypes = DayTypeService(db)
    private val dayActions = DayActionService(db)

    fun addDayAction(
        date: String,
        actionId: String,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = scope.launch {
        val result = withContext(Dispatchers.IO) { dayActions.add(date, actionId) }
        when (result) {
            DayActionChangeResult.Applied -> {
                reconcileSessions()
                notify("已加入当天动作，模板和其他日期不变")
            }
            DayActionChangeResult.AlreadyPresent -> notify("该动作已在当天训练中")
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun removeDayAction(
        date: String,
        actionId: String,
        confirmed: Boolean = false,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = scope.launch {
        val result = withContext(Dispatchers.IO) { dayActions.remove(date, actionId, confirmed) }
        when (result) {
            DayActionChangeResult.Applied -> {
                reconcileSessions()
                notify("已从当天移除，已记录的组仍保留在历史和统计中")
            }
            DayActionChangeResult.AlreadyPresent -> Unit
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun reorderDayActions(
        date: String,
        orderedActionIds: List<String>,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = scope.launch {
        val result = withContext(Dispatchers.IO) { dayActions.reorder(date, orderedActionIds) }
        when (result) {
            DayActionChangeResult.Applied -> reconcileSessions()
            DayActionChangeResult.AlreadyPresent -> Unit
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun setRestDay(date: String, rest: Boolean) = scope.launch(Dispatchers.IO) {
        val existing = days.value.firstOrNull { it.date == date }
        if (!rest && entries.value.any { it.date == date && !it.isPlaceholder }) {
            notify("已有训练记录，不能设为休息日")
            return@launch
        }
        dao.putDay(
            (existing ?: DayEntity(date)).copy(
                isRestDay = rest,
                color = existing?.color.orEmpty()
            )
        )
    }

    fun saveRestDay(
        date: String,
        reason: String,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = command(onResult, "已保存休息日") { dayTypes.saveRest(date, reason, color) }

    fun saveAerobicDay(
        date: String,
        name: String,
        minutes: Double,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = command(onResult, "已保存有氧记录") { dayTypes.saveAerobic(date, name, minutes, color) }

    fun clearDayType(date: String, onResult: (DayTypeResult) -> Unit = {}) =
        command(onResult, "已清除日期类型") { dayTypes.clearType(date) }

    /** 删除某一天的训练记录：模板快照、动作安排、录入的组与草稿一并清除，日期恢复为空白。 */
    fun clearDayTraining(date: String, onResult: (Boolean) -> Unit = {}) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                db.withTransaction {
                    dao.deleteStagesForDay(date)
                    dao.deleteEntriesForDay(date)
                    dao.deleteDayActionsForDay(date)
                    dao.deleteDayTemplatesForDay(date)
                    dao.deleteDay(date)
                    dao.deleteDraft(date)
                }
            }
        }
        result.fold(
            onSuccess = {
                reconcileSessions()
                notify("已删除 $date 的训练记录")
                onResult(true)
            },
            onFailure = { error ->
                notify("删除当天训练记录失败：${error.message ?: "未知错误"}")
                onResult(false)
            }
        )
    }

    private fun command(
        onResult: (DayTypeResult) -> Unit,
        successMessage: String,
        action: suspend () -> DayTypeResult
    ) = scope.launch {
        val result = withContext(Dispatchers.IO) { action() }
        when (result) {
            is DayTypeResult.Saved -> notify(
                if (result.aerobic == null && result.day == null) "已清除日期类型" else successMessage
            )
            is DayTypeResult.Rejected -> notify(result.message)
        }
        onResult(result)
    }
}
