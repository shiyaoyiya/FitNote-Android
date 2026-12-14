package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrainingInputSuggestionRulesTest {
    private val external = HistoricalTrainingSet(
        entryId = "e1",
        date = "2026-12-14",
        type = SetType.NORMAL,
        stages = listOf(Stage("s1", 0, 8, 50.0)),
        comparableAmount = 400.0,
        unit = ComparisonUnit.LOAD_KG
    )

    @Test
    fun nextUnsavedSetUsesTheMatchingPreviousOrdinal() {
        val suggestion = TrainingInputSuggestionRules.forNextSet(
            latestSets = listOf(external),
            savedSetCount = 0,
            mode = BodyweightMode.EXTERNAL
        )

        assertEquals("8", suggestion!!.repsText)
        assertEquals("50", suggestion.weightText)
        assertEquals("上次：8×50kg，点击填入", suggestion.label)
        assertNull(
            TrainingInputSuggestionRules.forNextSet(
                latestSets = listOf(external),
                savedSetCount = 1,
                mode = BodyweightMode.EXTERNAL
            )
        )
    }

    @Test
    fun compositeAndBodyweightSuggestionsDescribeTheActualStoredStages() {
        val composite = external.copy(
            type = SetType.DROP,
            stages = listOf(
                Stage("s1", 0, 8, 50.0),
                Stage("s2", 1, 6, 40.0)
            )
        )
        val bodyweight = external.copy(
            stages = listOf(Stage("s1", 0, 12, 0.0))
        )

        assertEquals(
            "上次：8×50kg+6×40kg，点击填入",
            TrainingInputSuggestionRules.forNextSet(listOf(composite), 0, BodyweightMode.EXTERNAL)!!.label
        )
        val assisted = TrainingInputSuggestionRules.forNextSet(
            listOf(external.copy(stages = listOf(Stage("s1", 0, 8, 15.0)))),
            0,
            BodyweightMode.ASSISTED
        )!!
        assertEquals("上次：8×15kg(-)，点击填入", assisted.label)
        val bw = TrainingInputSuggestionRules.forNextSet(listOf(bodyweight), 0, BodyweightMode.BODYWEIGHT)!!
        assertEquals("上次：12次，点击填入", bw.label)
        assertEquals("", bw.weightText)
    }

    @Test
    fun malformedOrMissingHistoryNeverOffersAnEmptySuggestion() {
        val invalid = external.copy(stages = listOf(Stage("s1", 0, 0, 50.0)))

        assertNull(TrainingInputSuggestionRules.forNextSet(listOf(invalid), 0, BodyweightMode.EXTERNAL))
        assertNull(TrainingInputSuggestionRules.forNextSet(emptyList(), 0, BodyweightMode.EXTERNAL))
    }
}
