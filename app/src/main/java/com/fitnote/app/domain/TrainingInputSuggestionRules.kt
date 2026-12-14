package com.fitnote.app.domain

import kotlin.math.abs

data class TrainingInputSuggestion(
    val repsText: String,
    val weightText: String,
    val label: String
)

/**
 * Chooses the previous session's set matching the next unsaved ordinal for the
 * optional input bubble. Placeholder and malformed facts have already been excluded
 * by [TrainingCardComparisonRules].
 */
object TrainingInputSuggestionRules {
    fun forNextSet(
        latestSets: List<HistoricalTrainingSet>,
        savedSetCount: Int,
        mode: BodyweightMode
    ): TrainingInputSuggestion? {
        if (savedSetCount < 0) return null
        val set = latestSets.getOrNull(savedSetCount) ?: return null
        val stages = set.stages.filter { it.position >= 0 && it.reps > 0 && it.weightKg.isFinite() }
        if (stages.isEmpty()) return null
        val first = stages.minWith(compareBy<Stage> { it.position }.thenBy { it.id })
        val label = "上次：" + stages.sortedWith(compareBy<Stage> { it.position }.thenBy { it.id }).joinToString("+") { stage ->
            val value = formatInputNumber(abs(stage.weightKg))
            when (mode) {
                BodyweightMode.BODYWEIGHT -> "${stage.reps}次"
                BodyweightMode.ASSISTED -> "${stage.reps}×${value}kg(-)"
                BodyweightMode.WEIGHTED -> "${stage.reps}×${value}kg(+)"
                BodyweightMode.EXTERNAL -> if (stage.weightKg > 0.0) "${stage.reps}×${value}kg" else "${stage.reps}次"
            }
        } + "，点击填入"
        return TrainingInputSuggestion(
            repsText = first.reps.toString(),
            weightText = when (mode) {
                BodyweightMode.BODYWEIGHT -> ""
                else -> formatInputNumber(abs(first.weightKg))
            },
            label = label
        )
    }

    private fun formatInputNumber(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(java.util.Locale.US, value).trimEnd('0').trimEnd('.')
}
