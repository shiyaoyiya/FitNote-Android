package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity

data class StrengthLift(
    val weightKg: Double,
    val reps: Int,
    val date: String,
    val estimatedOneRmKg: Double
)

data class GlobalStrengthRecord(
    val actionId: String,
    val actionName: String,
    val bestEstimatedOneRm: StrengthLift,
    val bestWeight: StrengthLift
)

object GlobalStrengthCalculator {
    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity> = emptyList(),
        dayTemplates: List<DayTemplateEntity> = emptyList()
    ): List<GlobalStrengthRecord> {
        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        val entriesById = entries.associateBy { it.id }
        val stagesByEntry = stages.groupBy { it.entryId }
        val actionsById = actions.associateBy { it.id }

        val candidates = facts.asSequence().flatMap { fact ->
            val entry = entriesById[fact.entryId] ?: return@flatMap emptySequence()
            stagesByEntry[entry.id].orEmpty().asSequence().mapNotNull { stage ->
                if (stage.reps <= 0 || stage.weightKg <= 0.0 || !stage.weightKg.isFinite()) {
                    return@mapNotNull null
                }
                val oneRm = TrainingRules.estimatedOneRm(stage.weightKg, stage.reps)
                if (!oneRm.isFinite()) return@mapNotNull null
                StrengthCandidate(
                    actionId = entry.actionId,
                    date = fact.date.toString(),
                    entryId = entry.id,
                    position = stage.position,
                    stageId = stage.id,
                    weightKg = stage.weightKg,
                    reps = stage.reps,
                    estimatedOneRmKg = oneRm
                )
            }
        }.toList()

        return candidates.groupBy { it.actionId }.map { (actionId, actionCandidates) ->
            val action = actionsById[actionId]
            val estimated = actionCandidates.sortedWith(
                compareByDescending<StrengthCandidate> { it.estimatedOneRmKg }
                    .thenByDescending { it.weightKg }
                    .thenBy { it.date }
                    .thenByDescending { it.reps }
                    .thenBy { it.entryId }
                    .thenBy { it.position }
                    .thenBy { it.stageId }
            ).first()
            val heaviest = actionCandidates.sortedWith(
                compareByDescending<StrengthCandidate> { it.weightKg }
                    .thenByDescending { it.reps }
                    .thenBy { it.date }
                    .thenBy { it.entryId }
                    .thenBy { it.position }
                    .thenBy { it.stageId }
            ).first()
            GlobalStrengthRecord(
                actionId = actionId,
                actionName = action?.name?.takeIf { it.isNotBlank() } ?: "归档动作",
                bestEstimatedOneRm = estimated.toLift(),
                bestWeight = heaviest.toLift()
            )
        }.sortedWith(
            compareByDescending<GlobalStrengthRecord> { it.bestEstimatedOneRm.estimatedOneRmKg }
                .thenBy { it.actionName }
                .thenBy { it.actionId }
        )
    }

    private data class StrengthCandidate(
        val actionId: String,
        val date: String,
        val entryId: String,
        val position: Int,
        val stageId: String,
        val weightKg: Double,
        val reps: Int,
        val estimatedOneRmKg: Double
    ) {
        fun toLift(): StrengthLift = StrengthLift(
            weightKg = weightKg,
            reps = reps,
            date = date,
            estimatedOneRmKg = estimatedOneRmKg
        )
    }
}
