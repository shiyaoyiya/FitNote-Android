package com.fitnote.app.trainingtext

import com.fitnote.app.domain.SetType
import java.math.BigDecimal
import kotlin.math.abs

internal data class ParsedTrainingAction(
    val sourceName: String,
    val line: Int,
    val sets: List<TrainingTextSet>
)

internal data class ParsedTrainingText(
    val actions: List<ParsedTrainingAction>,
    val issues: List<TrainingTextIssue>
)

/**
 * Parses the original day-copy/import grammar into the native set/stage meaning.
 * It deliberately returns groups and stages only; no second persisted import model exists.
 */
internal object TrainingTextParser {
    private val groupHeader = Regex("""^第\s*\d+\s*组(?:\s*\[(?:普通|递减|暂停|复合)\])?\s*[：:]""")
    private val isoDate = Regex("""^\d{4}-\d{2}-\d{2}(?:\s*[（(:：].*)?$""")
    private val chineseDate = Regex("""^\d{1,2}月\d{1,2}日.*$""")
    private val numberedAction = Regex("""^\d+\.\s*(.+)$""")
    private val colonAction = Regex("""^([^：:]+)[：:](.*)$""")
    private val actionWithData = Regex("""^(.+?)\s*(\d+(?:\.\d+)?\s*(?:kg|公斤|个|次|组|[×xX*✖]).*)$""")
    private val numberPrefix = Regex("""^\d""")
    private val chineseSetCount = mapOf(
        '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9, '十' to 10
    )

    fun parse(text: String): ParsedTrainingText {
        require(text.length <= MAX_TRAINING_TEXT_CHARS) {
            "训练文本超过 $MAX_TRAINING_TEXT_CHARS 字符限制"
        }
        val actions = mutableListOf<ParsedTrainingAction>()
        val issues = mutableListOf<TrainingTextIssue>()
        var currentName: String? = null
        var currentLine = 0
        val currentSets = mutableListOf<TrainingTextSet>()

        fun finishCurrent() {
            val name = currentName ?: return
            if (currentSets.isNotEmpty()) {
                actions += ParsedTrainingAction(name, currentLine, currentSets.toList())
            }
            currentSets.clear()
        }

        text.replace("\r\n", "\n").replace('\r', '\n')
            .split('\n')
            .forEachIndexed { index, raw ->
                val lineNumber = index + 1
                val line = raw.trim()
                if (line.isEmpty() || isoDate.matches(line) || chineseDate.matches(line)) return@forEachIndexed

                if (groupHeader.containsMatchIn(line)) {
                    val entries = parseEntries(line)
                    if (entries != null && currentName != null) {
                        currentSets += entries
                    } else {
                        issues += TrainingTextIssue(lineNumber, "无法识别这一组的次数或重量：$line")
                    }
                    return@forEachIndexed
                }

                val header = parseActionHeader(line)
                if (header != null) {
                    finishCurrent()
                    currentName = header.first
                    currentLine = lineNumber
                    if (header.second.isNotBlank()) {
                        val inline = parseEntries(header.second)
                        if (inline == null) {
                            issues += TrainingTextIssue(lineNumber, "无法识别动作“${header.first}”的组：${header.second}")
                        } else {
                            currentSets += inline
                        }
                    }
                    return@forEachIndexed
                }
                val entries = parseEntries(line)
                if (entries != null && currentName != null) {
                    currentSets += entries
                    return@forEachIndexed
                }
                issues += TrainingTextIssue(lineNumber, "无法识别这一行：$line")
            }
        finishCurrent()
        return ParsedTrainingText(actions, issues)
    }

    private fun parseActionHeader(line: String): Pair<String, String>? {
        numberedAction.matchEntire(line)?.let { match ->
            val content = match.groupValues[1].trim()
            if (content.isNotEmpty()) {
                colonAction.matchEntire(content)?.let { nested ->
                    val name = nested.groupValues[1].trim()
                    if (name.isNotEmpty()) return name to nested.groupValues[2].trim()
                }
                actionWithData.matchEntire(content)?.let { nested ->
                    val name = nested.groupValues[1].trim()
                    if (name.isNotEmpty()) return name to nested.groupValues[2].trim()
                }
                return content to ""
            }
        }
        colonAction.matchEntire(line)?.let { match ->
            val possibleName = match.groupValues[1].trim()
            val rest = match.groupValues[2].trim()
            if (possibleName.isNotEmpty() &&
                !Regex("""^第\d+组$""").matches(possibleName) &&
                !chineseDate.matches(possibleName) &&
                !isoDate.matches(possibleName)
            ) {
                return possibleName to rest
            }
        }
        actionWithData.matchEntire(line)?.let { match ->
            val name = match.groupValues[1].trim()
            val rest = match.groupValues[2].trim()
            if (name.isNotEmpty() && !name.all(Char::isDigit) &&
                !Regex("""^\d+\s*(?:组|次|个)""").matches(name)
            ) {
                return name to rest
            }
        }
        if (!numberPrefix.containsMatchIn(line) && '(' !in line && '（' !in line) {
            return line to ""
        }
        return null
    }

    private fun parseEntries(line: String): List<TrainingTextSet>? {
        parseNativeGroup(line)?.let { return it }

        val weightedRepsWithSets = Regex(
            """(\d+(?:\.\d+)?)\s*[×xX*✖]\uFE0F?\s*(\d+)\s*个?\s*(\d+|[一二两三四五六七八九十]+)\s*组"""
        ).find(line)
        if (weightedRepsWithSets != null) {
            val weight = positiveNumber(weightedRepsWithSets.groupValues[1]) ?: return null
            val reps = weightedRepsWithSets.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val rawSets = weightedRepsWithSets.groupValues[3]
            val sets = rawSets.toIntOrNull() ?: chineseSetCount[rawSets.singleOrNull()] ?: return null
            if (sets !in 1..100) return null
            return List(sets) { normalStage(reps, weight) }
        }

        val weightedReps = Regex(
            """(\d+(?:\.\d+)?)\s*[×xX*✖]\uFE0F?\s*(\d+)\s*个"""
        ).find(line)
        if (weightedReps != null) {
            val weight = positiveNumber(weightedReps.groupValues[1]) ?: return null
            val reps = weightedReps.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
            return listOf(normalStage(reps, weight))
        }

        val numberedGroup = Regex(
            """第\s*\d+\s*组\s*[：:]\s*(\d+)\s*次?\s*[×xX*✖]\s*(\d+(?:\.\d+)?)\s*(?:kg|公斤)?"""
        ).find(line)
        if (numberedGroup != null) {
            val reps = numberedGroup.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
            val weight = positiveNumber(numberedGroup.groupValues[2]) ?: return null
            return listOf(normalStage(reps, weight))
        }

        val grouped = Regex("""(\d+)\s*组\s*(\d+)\s*次\s*(\d+(?:\.\d+)?)\s*(?:kg|公斤)""")
            .findAll(line).mapNotNull { match ->
                val count = match.groupValues[1].toIntOrNull()?.takeIf { it in 1..100 }
                    ?: return@mapNotNull null
                val reps = match.groupValues[2].toIntOrNull()?.takeIf { it > 0 }
                    ?: return@mapNotNull null
                val weight = positiveNumber(match.groupValues[3]) ?: return@mapNotNull null
                List(count) { normalStage(reps, weight) }
            }.toList()
        if (grouped.isNotEmpty()) return grouped.flatten()

        val repsThenWeight = Regex(
            """(\d+)\s*次\s*(?:[×xX*✖]\uFE0F?\s*)?(\d+(?:\.\d+)?)\s*(?:kg|公斤)"""
        )
            .findAll(line).mapNotNull { match ->
                val reps = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                    ?: return@mapNotNull null
                val weight = positiveNumber(match.groupValues[2]) ?: return@mapNotNull null
                normalStage(reps, weight)
            }.toList()
        if (repsThenWeight.isNotEmpty()) return repsThenWeight

        val weights = Regex("""(\d+(?:\.\d+)?)\s*(?:kg|公斤)""").findAll(line).toList()
        if (weights.isNotEmpty()) {
            val result = mutableListOf<TrainingTextSet>()
            for (index in weights.indices) {
                val weightMatch = weights[index]
                val weight = positiveNumber(weightMatch.groupValues[1]) ?: return null
                val segmentEnd = weights.getOrNull(index + 1)?.range?.first ?: line.length
                val segment = line.substring(weightMatch.range.last + 1, segmentEnd).trim()
                result += parseAfterWeight(segment, weight) ?: return null
            }
            if (result.isNotEmpty()) return result
        }

        val weightThenReps = Regex("""(\d+)\s*[×xX*✖]\uFE0F?\s*(\d+(?:\.\d+)?)""")
            .findAll(line).mapNotNull { match ->
                val reps = match.groupValues[1].toIntOrNull()?.takeIf { it > 0 }
                    ?: return@mapNotNull null
                val weight = positiveNumber(match.groupValues[2]) ?: return@mapNotNull null
                normalStage(reps, weight)
            }.toList()
        if (weightThenReps.isNotEmpty()) return weightThenReps
        return null
    }

    private fun parseNativeGroup(line: String): List<TrainingTextSet>? {
        val header = Regex("""^第\s*\d+\s*组(?:\s*\[(普通|递减|递增|暂停|复合)\])?\s*[：:]\s*(.+)$""")
            .matchEntire(line) ?: return null
        val label = header.groupValues[1]
        val body = header.groupValues[2].trim()
        val hasExtendedSyntax = label.isNotEmpty() || '+' in body ||
            body.contains("次(-") || body.contains("次(+") || Regex("""^\d+\s*次$""").matches(body)
        if (!hasExtendedSyntax) return null
        val type = when (label) {
            "递减" -> SetType.DROP
            "递增" -> SetType.INCREASING
            "暂停" -> SetType.REST_PAUSE
            "复合" -> SetType.COMPOUND
            else -> SetType.NORMAL
        }
        val stages = body.split('+').map { parseStage(it.trim()) ?: return null }
        if (stages.isEmpty()) return null
        return listOf(TrainingTextSet(type, stages))
    }

    private fun parseStage(raw: String): TrainingTextStage? {
        val repsMatch = Regex("""^(\d+)\s*(?:次)?\s*(.*)$""").matchEntire(raw) ?: return null
        val reps = repsMatch.groupValues[1].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val rest = repsMatch.groupValues[2].trim()
        if (rest.isEmpty()) return TrainingTextStage(reps, 0.0)
        val weight = when {
            Regex("""^[×xX*✖]\uFE0F?\s*\d+(?:\.\d+)?\s*(?:kg|公斤)?$""").matches(rest) ->
                Regex("""\d+(?:\.\d+)?""").find(rest)?.value?.let(::positiveNumber)
            Regex("""^[（(]\s*[+-]?\s*\d+(?:\.\d+)?\s*(?:kg|公斤)?\s*[）)]$""").matches(rest) ->
                Regex("""\d+(?:\.\d+)?""").find(rest)?.value?.let(::positiveNumber)
            Regex("""^\d+(?:\.\d+)?\s*(?:kg|公斤)$""").matches(rest) ->
                Regex("""\d+(?:\.\d+)?""").find(rest)?.value?.let(::positiveNumber)
            else -> null
        } ?: return null
        return TrainingTextStage(reps, weight)
    }

    private fun parseAfterWeight(segment: String, weight: Double): List<TrainingTextSet>? {
        if (segment.isBlank()) return null
        val setsMatch = Regex("""(?:[×xX*✖]\uFE0F?\s*(\d+)\s*组?|([一二两三四五六七八九十]+)\s*组)""")
            .find(segment)
        val sets = when {
            setsMatch == null -> 1
            setsMatch.groupValues[1].isNotEmpty() -> setsMatch.groupValues[1].toIntOrNull() ?: return null
            else -> chineseSetCount[setsMatch.groupValues[2].singleOrNull()] ?: return null
        }
        if (sets !in 1..100) return null
        val repMatches = Regex("""(\d+)\s*个""").findAll(segment).toList()
        val reps = repMatches.map { it.groupValues[1].toIntOrNull() ?: return null }
        if (reps.isEmpty() || reps.any { it <= 0 }) return null
        return if (reps.size == 1) {
            List(sets) { normalStage(reps.single(), weight) }
        } else {
            reps.map { normalStage(it, weight) }
        }
    }

    private fun normalStage(reps: Int, weightKg: Double): TrainingTextSet =
        TrainingTextSet(SetType.NORMAL, listOf(TrainingTextStage(reps, weightKg)))

    private fun positiveNumber(raw: String): Double? =
        raw.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    fun formatNumber(value: Double): String =
        BigDecimal.valueOf(abs(value)).stripTrailingZeros().toPlainString()
}
