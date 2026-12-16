package com.fitnote.app.trainingexport

import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.TrainingRules
import java.math.BigDecimal

data class TrainingCsvStage(
    val reps: Int,
    val weightKg: Double
)

data class TrainingCsvSet(
    val stages: List<TrainingCsvStage>
)

data class TrainingCsvAction(
    val name: String,
    val bodyweightMode: BodyweightMode,
    val unilateral: Boolean,
    val sets: List<TrainingCsvSet>
)

data class TrainingCsvTemplate(
    val name: String,
    val aerobic: Boolean = false,
    val aerobicCapacityKg: Double = 0.0,
    val actions: List<TrainingCsvAction> = emptyList()
)

data class TrainingCsvDay(
    val date: String,
    val templates: List<TrainingCsvTemplate>
)

data class TrainingCsvDocument(
    val text: String,
    val dataRows: Int
) {
    val hasData: Boolean get() = dataRows > 0

    fun encodedBytes(): ByteArray =
        UTF8_BOM + text.toByteArray(Charsets.UTF_8)

    private companion object {
        val UTF8_BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    }
}

/**
 * Renders the original FitNote training CSV columns from native facts.
 * The text itself has no BOM; [TrainingCsvDocument.encodedBytes] adds the UTF-8 BOM used by the
 * original spreadsheet export.
 */
object TrainingCsvExporter {
    const val HEADER = "日期,模板,动作,组数,总容量(kg),总次数"

    fun export(days: List<TrainingCsvDay>): TrainingCsvDocument {
        val lines = mutableListOf(HEADER)
        for (day in days.sortedBy { it.date }) {
            for (template in day.templates) {
                if (template.aerobic) {
                    lines += listOf(
                        day.date,
                        template.name,
                        "（有氧）",
                        "-",
                        formatNumber(template.aerobicCapacityKg.takeIf { it.isFinite() } ?: 0.0),
                        "-"
                    ).joinToString(",") { escape(it) }
                    continue
                }
                for (action in template.actions) {
                    val sets = action.sets.mapNotNull { set ->
                        set.stages
                            .filter { it.reps > 0 && it.weightKg.isFinite() }
                            .takeIf { it.isNotEmpty() }
                    }
                    if (sets.isEmpty()) continue
                    val capacity = sets.sumOf { set ->
                        set.sumOf { stage ->
                            TrainingRules.stageTotal(
                                stage.reps,
                                stage.weightKg,
                                action.bodyweightMode,
                                action.unilateral
                            )
                        }
                    }
                    // The original spreadsheet export omits zero/negative-capacity strength rows.
                    if (!capacity.isFinite() || capacity <= 0.0) continue
                    val totalReps = sets.sumOf { set -> set.sumOf { it.reps.toLong() } }
                    lines += listOf(
                        day.date,
                        template.name,
                        action.name,
                        sets.size.toString(),
                        formatNumber(capacity),
                        totalReps.toString()
                    ).joinToString(",") { escape(it) }
                }
            }
        }
        return TrainingCsvDocument(
            text = lines.joinToString("\n"),
            dataRows = lines.size - 1
        )
    }

    internal fun escape(value: String): String {
        val requiresQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (requiresQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    internal fun formatNumber(value: Double): String {
        val rounded = TrainingRules.roundWeight(value)
        return BigDecimal.valueOf(rounded).stripTrailingZeros().toPlainString()
    }
}
