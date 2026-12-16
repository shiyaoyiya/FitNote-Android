package com.fitnote.app.data

import androidx.room.withTransaction

data class ActionHistoryCommandResult(val ok: Boolean, val message: String)

class ActionHistoryService(private val db: AppDatabase) {
    suspend fun renameAction(actionId: String, requestedName: String): ActionHistoryCommandResult {
        val name = requestedName.trim()
        if (name.isEmpty()) return ActionHistoryCommandResult(false, "动作名称不能为空")
        var result = ActionHistoryCommandResult(false, "动作不存在")
        db.withTransaction {
            val current = db.dao().actions().firstOrNull { it.id == actionId }
            if (current == null) return@withTransaction
            if (current.name == name) {
                result = ActionHistoryCommandResult(true, "动作名称未改变")
                return@withTransaction
            }
            db.dao().putAction(current.copy(name = name))
            result = ActionHistoryCommandResult(true, "动作已重命名为 $name，历史保持不变")
        }
        return result
    }
}
