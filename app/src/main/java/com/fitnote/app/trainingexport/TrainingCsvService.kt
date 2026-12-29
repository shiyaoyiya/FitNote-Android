package com.fitnote.app.trainingexport

import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.resolvedRecordMode
import java.time.LocalDate

class TrainingCsvService(private val db: AppDatabase) {
    suspend fun exportRecent(
        today: LocalDate = LocalDate.now(),
        windowDays: Long = ORIGINAL_WINDOW_DAYS
    ): TrainingCsvDocument {
        require(windowDays >= 0) { "导出天数不能小于零" }
        val dao = db.dao()
        val templates = dao.dayTemplates()
        val cutoff = today.minusDays(windowDays)
        val dates = templates.asSequence()
            .mapNotNull { snapshot ->
                runCatching { LocalDate.parse(snapshot.date) }.getOrNull()
            }
            .filter { !it.isBefore(cutoff) && !it.isAfter(today) }
            .distinct()
            .sorted()
            .map(LocalDate::toString)
            .toList()
        if (dates.isEmpty()) return TrainingCsvExporter.export(emptyList())

        val actions = dao.actions().associateBy { it.id }
        val entries = dao.entries()
        val stagesByEntry = dao.stages().groupBy { it.entryId }
        val dayActions = dao.dayActions()

        val days = dates.map { date ->
            val snapshots = templates
                .filter { it.date == date }
                .sortedWith(compareBy<com.fitnote.app.data.DayTemplateEntity> { it.position }.thenBy { it.id })
            val fallbackStrengthTemplateId = snapshots.firstOrNull { !it.isAerobic }?.id
            val exportedTemplates = snapshots.map { snapshot ->
                if (snapshot.isAerobic) {
                    TrainingCsvTemplate(
                        name = snapshot.name.ifBlank { "未命名有氧" },
                        aerobic = true,
                        aerobicCapacityKg = snapshot.aerobicMinutes ?: 0.0
                    )
                } else {
                    val templateEntries = entries.filter { entry ->
                        entry.date == date && !entry.isPlaceholder &&
                            (
                                entry.templateId == snapshot.id ||
                                    entry.templateId == null && snapshot.id == fallbackStrengthTemplateId
                                )
                    }
                    val actionPositions = dayActions
                        .filter { it.date == date && it.templateId == snapshot.id }
                        .groupBy { it.actionId }
                        .mapValues { (_, links) -> links.minOf { it.position } }
                    val grouped = templateEntries.groupBy { it.actionId }
                    val orderedGroups = grouped.entries.sortedWith(
                        compareBy<Map.Entry<String, List<EntryEntity>>> {
                            actionPositions[it.key] ?: Int.MAX_VALUE
                        }.thenBy { group ->
                            group.value.minOf { it.position }
                        }.thenBy { it.key }
                    )
                    TrainingCsvTemplate(
                        name = snapshot.name.ifBlank { "未命名模板" },
                        actions = orderedGroups.map { (actionId, actionEntries) ->
                            val action = actions[actionId]
                            TrainingCsvAction(
                                name = action?.name?.takeIf { it.isNotBlank() } ?: "未知动作",
                                bodyweightMode = action?.bodyweightMode
                                    ?.let { raw ->
                                        runCatching { BodyweightMode.valueOf(raw) }
                                            .getOrDefault(BodyweightMode.EXTERNAL)
                                    }
                                    ?: BodyweightMode.EXTERNAL,
                                unilateral = action.resolvedRecordMode().doublesWholeEntryVolume,
                                sets = actionEntries
                                    .sortedWith(
                                        compareBy<EntryEntity> { it.position }
                                            .thenBy { it.createdAt }
                                            .thenBy { it.id }
                                    )
                                    .map { entry ->
                                        val actionMode = action?.bodyweightMode
                                            ?.let { raw ->
                                                runCatching { BodyweightMode.valueOf(raw) }
                                                    .getOrDefault(BodyweightMode.EXTERNAL)
                                            }
                                            ?: BodyweightMode.EXTERNAL
                                        TrainingCsvSet(
                                            stages = stagesByEntry[entry.id].orEmpty()
                                                .sortedWith(
                                                    compareBy<StageEntity> { it.position }
                                                        .thenBy { it.id }
                                                )
                                                .map { stage ->
                                                    TrainingCsvStage(stage.reps, stage.weightKg)
                                                },
                                            side = com.fitnote.app.domain.TrainingRules.normalizeSide(entry.side),
                                            mode = com.fitnote.app.domain.TrainingRules.entryMode(entry.mode, actionMode.name)
                                        )
                                    }
                            )
                        }
                    )
                }
            }
            TrainingCsvDay(date, exportedTemplates)
        }
        return TrainingCsvExporter.export(days)
    }

    private companion object {
        const val ORIGINAL_WINDOW_DAYS = 90L
    }
}
