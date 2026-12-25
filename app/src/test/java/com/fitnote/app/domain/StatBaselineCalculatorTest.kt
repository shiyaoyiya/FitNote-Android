package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatBaselineCalculatorTest {
    private val defaultConfig = StatBaselineRules.defaultConfig(adaptive = false)

    @Test
    fun `fixed weekly range includes both boundaries and reports only original status words`() {
        assertEquals(
            StatTrainingStatus.NORMAL,
            StatBaselineRules.evaluate(
                "chest", StatWindowTotals(sets = 20, days = 1), defaultConfig
            ).status
        )
        assertEquals(
            StatTrainingStatus.LOW,
            StatBaselineRules.evaluate(
                "chest", StatWindowTotals(sets = 19, days = 1), defaultConfig
            ).status
        )
        assertEquals(
            StatTrainingStatus.NORMAL,
            StatBaselineRules.evaluate(
                "chest", StatWindowTotals(sets = 40, days = 2), defaultConfig
            ).status
        )
        assertEquals(
            StatTrainingStatus.HIGH,
            StatBaselineRules.evaluate(
                "chest", StatWindowTotals(sets = 41, days = 2), defaultConfig
            ).status
        )
        assertEquals(
            StatTrainingStatus.UNKNOWN,
            StatBaselineRules.evaluate(
                "not-an-original-part", StatWindowTotals(sets = 20, days = 1), defaultConfig
            ).status
        )
    }

    @Test
    fun `missing configuration and no recent training day stay unknown`() {
        val unconfigured = StatBaselineRules.evaluate(
            "chest", StatWindowTotals(sets = 20, days = 1), null
        )
        assertEquals(StatTrainingStatus.UNKNOWN, unconfigured.status)
        assertEquals("未知", unconfigured.status.label)

        val noData = StatBaselineRules.evaluate(
            "chest", StatWindowTotals(sets = 0, days = 0), defaultConfig
        )
        assertEquals(StatTrainingStatus.UNKNOWN, noData.status)
        assertEquals("暂无近期训练", noData.reason)
        assertNull(noData.metricValue)
    }

    @Test
    fun `adaptive range uses prior 56 days and falls back to fixed range with fewer than two days`() {
        val adaptive = defaultConfig.copy(adaptive = true)
        val normalAtUpperBoundary = StatBaselineRules.evaluate(
            "chest",
            StatWindowTotals(sets = 13, days = 2),
            adaptive,
            adaptiveHistory = StatWindowTotals(sets = 10, days = 2)
        )
        assertEquals(StatTrainingStatus.NORMAL, normalAtUpperBoundary.status)
        assertEquals(StatRangeMode.ADAPTIVE_PER_TRAINING_DAY, normalAtUpperBoundary.rangeMode)
        assertEquals(6.5, normalAtUpperBoundary.metricValue!!, 0.0001)
        assertEquals(6.5, normalAtUpperBoundary.rangeHigh!!, 0.0001)

        val high = StatBaselineRules.evaluate(
            "chest",
            StatWindowTotals(sets = 14, days = 2),
            adaptive,
            adaptiveHistory = StatWindowTotals(sets = 10, days = 2)
        )
        assertEquals(StatTrainingStatus.HIGH, high.status)

        val tooLittleHistory = StatBaselineRules.evaluate(
            "chest",
            StatWindowTotals(sets = 20, days = 1),
            adaptive,
            adaptiveHistory = StatWindowTotals(sets = 9, days = 1)
        )
        assertEquals(StatTrainingStatus.NORMAL, tooLittleHistory.status)
        assertEquals(StatRangeMode.FIXED_WEEKLY, tooLittleHistory.rangeMode)
        assertTrue(tooLittleHistory.reason.orEmpty().contains("回退固定基线"))
    }

    @Test
    fun `input validation rejects silent zero coercion negatives and reversed ranges`() {
        val invalidCases = listOf(
            mapOf("chest" to StatBaselineInput("abc", "20")),
            mapOf("chest" to StatBaselineInput("-1", "20")),
            mapOf("chest" to StatBaselineInput("NaN", "20")),
            mapOf("chest" to StatBaselineInput("21", "20"))
        )
        invalidCases.forEach { inputs ->
            val all = defaultInputs() + inputs
            assertTrue(StatBaselineRules.validateInputs(false, all) is StatBaselineValidation.Invalid)
        }

        val valid = StatBaselineRules.validateInputs(
            true,
            defaultInputs() + mapOf("front_delt" to StatBaselineInput("1.5", "6.4"))
        )
        assertTrue(valid is StatBaselineValidation.Valid)
        val config = (valid as StatBaselineValidation.Valid).config
        assertEquals(StatBaselineRange(2.0, 6.0), config.ranges.getValue("front_delt"))
        assertTrue(config.adaptive)
    }

    @Test
    fun `calculator uses only effective sets and merges original subcategories`() {
        val anchor = LocalDate.of(2026, 12, 14)
        val actions = listOf(
            ActionEntity("chest", "卧推", categories = "chest", subcategories = "chest:upper_chest"),
            ActionEntity("back-merged", "引体", categories = "back", subcategories = "back:lats"),
            ActionEntity("back-other", "耸肩", categories = "back", subcategories = "back:upper_traps"),
            ActionEntity("legs-merged", "深蹲", categories = "legs", subcategories = "legs:quads"),
            ActionEntity("glutes", "臀推", categories = "legs", subcategories = "legs:glutes"),
            ActionEntity("shoulder", "推举", categories = "shoulders", subcategories = "shoulders:front_delt"),
            ActionEntity("abs", "卷腹", categories = "abs", subcategories = "abs:abs"),
            ActionEntity("tri-long", "臂屈伸", categories = "arms", subcategories = "arms:triceps"),
            ActionEntity("tri-lat", "下压", categories = "arms", subcategories = "arms:triceps")
        )
        val entries = mutableListOf<EntryEntity>()
        val stages = mutableListOf<StageEntity>()
        fun add(id: String, action: String, date: LocalDate, placeholder: Boolean = false) {
            entries += EntryEntity(id, date.toString(), actionId = action, position = 0, type = "NORMAL", isPlaceholder = placeholder)
            stages += StageEntity("stage-$id", id, 0, 8, 50.0)
        }
        add("c1", "chest", anchor)
        add("c2", "chest", anchor)
        add("b1", "back-merged", anchor.minusDays(1))
        add("b2", "back-other", anchor.minusDays(2))
        add("l1", "legs-merged", anchor.minusDays(3))
        add("g1", "glutes", anchor.minusDays(4))
        add("s1", "shoulder", anchor.minusDays(5))
        add("a1", "abs", anchor.minusDays(8))
        add("t1", "tri-long", anchor.minusDays(9))
        add("t2", "tri-lat", anchor.minusDays(10))
        add("placeholder", "chest", anchor.minusDays(6), placeholder = true)
        val rest = anchor.minusDays(7)
        val categories = listOf(
            CategoryEntity("chest", "胸部", true, 0),
            CategoryEntity("back", "背部", true, 1),
            CategoryEntity("shoulders", "肩部", true, 2),
            CategoryEntity("legs", "腿部", true, 3),
            CategoryEntity("arms", "手臂", true, 4),
            CategoryEntity("abs", "腹部", true, 5)
        )
        val subcategories = listOf(
            SubcategoryEntity("chest", "upper_chest", "上胸", 0),
            SubcategoryEntity("back", "lats", "背阔", 0),
            SubcategoryEntity("back", "upper_traps", "上斜方", 1),
            SubcategoryEntity("shoulders", "front_delt", "前束", 0),
            SubcategoryEntity("legs", "quads", "股四头", 0),
            SubcategoryEntity("legs", "glutes", "臀部", 1),
            SubcategoryEntity("arms", "triceps", "三头", 0),
            SubcategoryEntity("abs", "abs", "腹部", 0)
        )
        val byAction = actions.associate { action ->
            action.id to com.fitnote.app.data.ActionCategoryEntity(action.id, action.categories)
        }.values.toList()
        val bySub = actions.map { action ->
            val parts = action.subcategories.split(':')
            ActionSubcategoryEntity(action.id, parts[0], parts[1])
        }
        val result = StatBaselineCalculator.calculate(
            entries, stages, actions, categories, subcategories, byAction, bySub,
            days = listOf(DayEntity(rest.toString(), isRestDay = true)),
            dayTemplates = emptyList(),
            config = defaultConfig,
            referenceDate = anchor
        ).associateBy { it.partId }

        assertEquals(StatWindowTotals(2, 1), result.getValue("chest").window)
        assertEquals(StatWindowTotals(1, 1), result.getValue("back").window)
        assertEquals(StatWindowTotals(1, 1), result.getValue("legs").window)
        assertEquals(StatWindowTotals(1, 1), result.getValue("glutes").window)
        assertEquals(StatWindowTotals(1, 1), result.getValue("front_delt").window)
        assertEquals(StatWindowTotals(0, 0), result.getValue("biceps").window)
        assertEquals(StatWindowTotals(1, 1), result.getValue("abs").window)
        assertEquals(StatWindowTotals(2, 2), result.getValue("triceps").window)
        // 腹部默认固定区间 6~18 组/周
        assertEquals(StatBaselineRange(6.0, 18.0), StatBaselineRules.partsById.getValue("abs").defaultRange)
    }

    private fun defaultInputs(): Map<String, StatBaselineInput> =
        StatBaselineRules.parts.associate {
            it.id to StatBaselineInput(it.defaultRange.low.toInt().toString(), it.defaultRange.high.toInt().toString())
        }
}
