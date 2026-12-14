package com.fitnote.app.backup

import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.BackupRecordEntity

class BackupGateway(private val db: AppDatabase) {
    private val dao = db.dao()

    fun preview(text: String): ParsedBackup = BackupFormat.parse(text)

    suspend fun restore(parsed: ParsedBackup, overwrite: Boolean) {
        db.withTransaction {
            if (overwrite) {
                dao.clearStages(); dao.clearEntries(); dao.clearDayActions(); dao.clearDayTemplates(); dao.clearDays()
                dao.clearTemplateActions(); dao.clearTemplates(); dao.clearActions()
                dao.clearPlanSlots(); dao.clearPlans(); dao.clearAnniversaries(); dao.clearWeights(); dao.clearProfile(); dao.clearDrafts()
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
                if (existing == null || overwrite || incoming.archived || existing.archived) dao.putAction(incoming)
            }
            parsed.templates.forEach { incoming ->
                val existing = dao.templates().firstOrNull { it.id == incoming.id }
                if (existing == null || overwrite || existing.deletedAt == null) {
                    dao.putTemplate(if (existing != null && !overwrite) incoming.copy(deletedAt = existing.deletedAt) else incoming)
                    if (overwrite || existing == null) {
                        dao.deleteTemplateActions(incoming.id)
                        dao.putTemplateActions(parsed.templateActions.filter { it.templateId == incoming.id })
                    }
                }
            }
            dao.putDays(parsed.days)
            dao.putDayTemplates(parsed.dayTemplates)
            dao.putDayActions(parsed.dayActions)
            dao.putEntries(parsed.entries)
            dao.putStages(parsed.stages)
            parsed.profile?.let { dao.putProfile(it) }
            if (parsed.weights.isNotEmpty()) dao.putWeights(parsed.weights)
            if (parsed.anniversaries.isNotEmpty()) dao.putAnniversaries(parsed.anniversaries)
        }
    }

    suspend fun export(backupType: String = "full"): String = db.withTransaction {
        BackupFormat.export(
            dao.actions(), dao.templates(), dao.templateActions(), dao.days(), dao.dayTemplates(),
            dao.dayActions(), dao.entries(), dao.stages(), dao.profile(), dao.weights(), dao.anniversaries(), backupType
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
