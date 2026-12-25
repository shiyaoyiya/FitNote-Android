package com.fitnote.app.backup

import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.BackupRecordEntity
import com.fitnote.app.data.TrainingPreferencesEntity

class BackupGateway(private val db: AppDatabase) {
    private val dao = db.dao()

    fun preview(text: String): ParsedBackup = BackupFormat.parse(text)

    suspend fun restore(parsed: ParsedBackup, overwrite: Boolean) =
        restoreWithFaultInjection(parsed, overwrite) {}

    internal suspend fun restoreWithFaultInjection(parsed: ParsedBackup, overwrite: Boolean, beforeCommit: suspend () -> Unit) {
        // Incremental files are patches, never snapshots. Even when a caller
        // chooses the overwrite action, their dates must merge with the dates
        // outside the document and replace only the dates they contain.
        val replaceAll = overwrite && parsed.summary.isFull
        db.withTransaction {
            val existingPreferences = dao.preferences()
            if (replaceAll) {
                dao.clearStages(); dao.clearEntries(); dao.clearDayActions(); dao.clearDayTemplates(); dao.clearDays()
                dao.clearTemplateActions(); dao.clearTemplates(); dao.clearActions()
                dao.clearActionSubcategories(); dao.clearActionCategories(); dao.clearSubcategories(); dao.clearCategories()
                dao.clearPlanSlots(); dao.clearPlans(); dao.clearPreferences(); dao.clearStatBaselines(); dao.clearStatConfig()
                dao.clearAnniversaries(); dao.clearWeights(); dao.clearProfile(); dao.clearDrafts()
            } else {
                parsed.days.forEach { day ->
                    dao.deleteStagesForDay(day.date)
                    dao.deleteEntriesForDay(day.date)
                    dao.deleteDayActionsForDay(day.date)
                    dao.deleteDayTemplatesForDay(day.date)
                    dao.deleteDay(day.date)
                }
            }
            parsed.actions.forEach { incoming ->
                val existing = dao.actions().firstOrNull { it.id == incoming.id }
                if (existing == null || replaceAll || incoming.archived || existing.archived) dao.putAction(incoming)
            }
            parsed.templates.forEach { incoming ->
                val existing = dao.templates().firstOrNull { it.id == incoming.id }
                if (existing == null || replaceAll || existing.deletedAt == null) {
                    dao.putTemplate(if (existing != null && !replaceAll) incoming.copy(deletedAt = existing.deletedAt) else incoming)
                    val incomingLinks = parsed.templateActions.filter { it.templateId == incoming.id }
                    // 合并导入时也刷新已有模板的动作列表；旧备份用“按日期合并”即可修正
                    // 模板动作，同时保留备份之外日期的新记录。
                    if (replaceAll || existing == null || incomingLinks.isNotEmpty()) {
                        dao.deleteTemplateActions(incoming.id)
                        dao.putTemplateActions(incomingLinks)
                    }
                }
            }
            val incomingPreferences = parsed.preferences ?: if (replaceAll) TrainingPreferencesEntity() else null
            incomingPreferences?.let { incoming ->
                dao.putPreferences(
                    incoming.copy(
                        defaultRestSeconds = existingPreferences?.defaultRestSeconds ?: incoming.defaultRestSeconds,
                        glassAutoDegrade = existingPreferences?.glassAutoDegrade ?: incoming.glassAutoDegrade,
                        partBaselines = existingPreferences?.partBaselines ?: incoming.partBaselines,
                        // 主题属于当前设备的外观偏好，不随备份恢复覆盖，避免恢复旧备份后突然变回深色。
                        themeMode = existingPreferences?.themeMode ?: "light"
                    )
                )
            }
            if (replaceAll) {
                dao.putCategories(parsed.categories)
                dao.putSubcategories(parsed.subcategories)
                dao.putActionCategories(parsed.actionCategories)
                dao.putActionSubcategories(parsed.actionSubcategories)
            } else {
                val categoryIds = dao.categories().mapTo(mutableSetOf()) { it.id }
                parsed.categories.filter { it.id !in categoryIds }.forEach { dao.putCategories(listOf(it)); categoryIds += it.id }
                val subcategoryIds = dao.subcategories().mapTo(mutableSetOf()) { it.categoryId to it.id }
                parsed.subcategories.filter { (it.categoryId to it.id) !in subcategoryIds }.forEach {
                    dao.putSubcategories(listOf(it)); subcategoryIds += it.categoryId to it.id
                }
                val categoryRefs = dao.actionCategories().mapTo(mutableSetOf()) { it.actionId to it.categoryId }
                parsed.actionCategories.filter { (it.actionId to it.categoryId) !in categoryRefs }.forEach {
                    dao.putActionCategories(listOf(it)); categoryRefs += it.actionId to it.categoryId
                }
                val subcategoryRefs = dao.actionSubcategories().mapTo(mutableSetOf()) {
                    Triple(it.actionId, it.categoryId, it.subcategoryId)
                }
                parsed.actionSubcategories.filter {
                    Triple(it.actionId, it.categoryId, it.subcategoryId) !in subcategoryRefs
                }.forEach {
                    dao.putActionSubcategories(listOf(it)); subcategoryRefs += Triple(it.actionId, it.categoryId, it.subcategoryId)
                }
            }
            if (replaceAll || parsed.preferences != null) {
                dao.clearPlanSlots(); dao.clearPlans()
                parsed.plan?.let { dao.putPlan(it) }
                dao.putPlanSlots(parsed.planSlots)
            }
            if (replaceAll || parsed.statConfig != null) {
                dao.clearStatBaselines(); dao.clearStatConfig()
                parsed.statConfig?.let { dao.putStatConfig(it) }
                dao.putStatBaselines(parsed.statBaselines)
            }
            dao.putDays(parsed.days)
            dao.putDayTemplates(parsed.dayTemplates)
            dao.putDayActions(parsed.dayActions)
            dao.putEntries(parsed.entries)
            dao.putStages(parsed.stages)
            parsed.profile?.let { dao.putProfile(it) }
            if (parsed.weights.isNotEmpty()) dao.putWeights(parsed.weights)
            if (parsed.anniversaries.isNotEmpty()) dao.putAnniversaries(parsed.anniversaries)
            beforeCommit()
        }
    }

    suspend fun export(backupType: String = "full"): String = db.withTransaction {
        BackupFormat.export(
            dao.actions(), dao.templates(), dao.templateActions(), dao.days(), dao.dayTemplates(),
            dao.dayActions(), dao.entries(), dao.stages(), dao.profile(), dao.weights(), dao.anniversaries(), backupType,
            preferences = dao.preferences() ?: TrainingPreferencesEntity(),
            categories = dao.categories(), subcategories = dao.subcategories(),
            actionCategories = dao.actionCategories(), actionSubcategories = dao.actionSubcategories(),
            plan = dao.plan(), planSlots = dao.planSlots(),
            statConfig = dao.statConfig(), statBaselines = dao.statBaselines()
        )
    }

    suspend fun saveAutoBackup(sessionKey: String, directory: java.io.File, maxFiles: Int = 7): BackupRecordEntity {
        return try {
            directory.mkdirs()
            val now = System.currentTimeMillis()
            val file = java.io.File(directory, "fitnote-auto-${sessionKey.hashCode().toUInt()}-$now.json")
            val temp = java.io.File(file.parentFile, file.name + ".tmp")
            temp.writeText(export())
            if (!temp.renameTo(file)) { temp.copyTo(file, overwrite = true); temp.delete() }
            val record = BackupRecordEntity(sessionKey, now, file.absolutePath, true)
            dao.putBackupRecord(record)
            directory.listFiles { f -> f.isFile && f.name.startsWith("fitnote-auto-") && f.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() }?.drop(maxFiles)?.forEach { it.delete() }
            record
        } catch (e: Exception) {
            BackupRecordEntity(sessionKey, System.currentTimeMillis(), "", false, e.message ?: "写入失败").also { dao.putBackupRecord(it) }
        }
    }
}
