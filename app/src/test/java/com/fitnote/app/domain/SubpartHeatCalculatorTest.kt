package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SubpartHeatCalculatorTest {
    private val categories = listOf(
        CategoryEntity("chest", "胸部", true, 0),
        CategoryEntity("back", "背部", true, 1),
        CategoryEntity("shoulders", "肩部", true, 2),
        CategoryEntity("arms", "手臂", true, 3),
        CategoryEntity("legs", "腿部", true, 4),
        CategoryEntity("abs", "腹部", true, 5),
        CategoryEntity("c:test", "自定义部位", false, 6)
    )
    private val subcategories = listOf(
        SubcategoryEntity("chest", "upper_chest", "上胸", 0),
        SubcategoryEntity("chest", "mid_lower_chest", "中下胸", 1),
        SubcategoryEntity("back", "teres_major", "大圆", 0),
        SubcategoryEntity("back", "upper_traps", "上斜方", 1),
        SubcategoryEntity("back", "mid_lower_traps", "中下斜方", 2),
        SubcategoryEntity("back", "lats", "背阔", 3),
        SubcategoryEntity("back", "erector_spinae", "竖脊肌", 4),
        SubcategoryEntity("shoulders", "front_delt", "前束", 0),
        SubcategoryEntity("shoulders", "side_delt", "中束", 1),
        SubcategoryEntity("shoulders", "rear_delt", "后束", 2),
        SubcategoryEntity("arms", "biceps", "二头", 0),
        SubcategoryEntity("arms", "triceps", "三头", 1),
        SubcategoryEntity("legs", "quads", "股四头", 0),
        SubcategoryEntity("legs", "hamstrings", "腘绳", 1),
        SubcategoryEntity("legs", "calves", "小腿", 2),
        SubcategoryEntity("legs", "glutes", "臀部", 3),
        SubcategoryEntity("legs", "adductors", "内收肌", 4)
    )

    private fun action(
        id: String,
        categories: String,
        subcategories: String = ""
    ) = ActionEntity(id, id, categories = categories, subcategories = subcategories)

    private fun entry(
        id: String,
        date: String,
        actionId: String
    ) = EntryEntity(id, date, actionId = actionId, position = 0, type = "NORMAL", isPlaceholder = false)

    private fun calculated(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        actionCategories: List<ActionCategoryEntity> = emptyList(),
        actionSubcategories: List<ActionSubcategoryEntity> = emptyList()
    ) = SubpartHeatCalculator.calculate(
        entries, stages, actions, categories, subcategories,
        actionCategories, actionSubcategories, emptyList<DayEntity>(), emptyList()
    )

    @Test
    fun `multi subcategory action counts each selected builtin subpart once and ignores custom parts`() {
        val actions = listOf(
            action(
                "multi",
                "chest|back|c:test",
                "chest:upper_chest|chest:mid_lower_chest|back:lats|c:test:sub:first"
            )
        )
        val entries = listOf(entry("one", "2026-12-01", "multi"))
        val stages = listOf(StageEntity("one:0", "one", 0, 10, 20.0))

        val result = calculated(entries, stages, actions)

        assertEquals(1, result.setsFor("chest:upper_chest"))
        assertEquals(1, result.setsFor("chest:mid_lower_chest"))
        assertEquals(1, result.setsFor("back:lats"))
        assertEquals(0, result.setsFor("back:teres_major"))
        assertEquals(0, result.setsFor("back:mid_lower_traps"))
        assertFalse(result.setsBySubpart.keys.any { it.startsWith("c:test:") })
    }

    @Test
    fun `relations and legacy names select subparts before falling back to the first builtin child`() {
        val actions = listOf(
            action("rel", "back"),
            action("bare", "arms", "三头|二头"),
            action("none", "chest"),
            action("add", "legs", "内收肌")
        )
        val entries = listOf(
            entry("one", "2026-12-01", "rel"),
            entry("two", "2026-12-02", "bare"),
            entry("three", "2026-12-03", "none"),
            entry("four", "2026-12-04", "add")
        )
        val stages = entries.map { StageEntity("${it.id}:0", it.id, 0, 10, 20.0) }
        val relations = listOf(ActionSubcategoryEntity("rel", "back", "lats"))

        val result = calculated(entries, stages, actions, actionSubcategories = relations)

        assertEquals(1, result.setsFor("back:lats"))
        assertEquals(0, result.setsFor("back:teres_major"))
        assertEquals(1, result.setsFor("arms:triceps"))
        assertEquals(1, result.setsFor("arms:biceps"))
        assertEquals(1, result.setsFor("chest:upper_chest"))
        assertEquals(0, result.setsFor("chest:mid_lower_chest"))
        assertEquals(1, result.setsFor("legs:adductors"))
        assertEquals(SubpartHeatLevel.LIGHT, result.levelFor("legs:adductors"))
    }

    @Test
    fun `window is fourteen days anchored at the latest valid fact`() {
        val actions = listOf(action("chest", "chest", "chest:mid_lower_chest"))
        val entries = listOf(
            entry("old", "2026-11-26", "chest"),
            entry("edge", "2026-11-27", "chest"),
            entry("latest", "2026-12-10", "chest")
        )
        val stages = entries.map { StageEntity("${it.id}:0", it.id, 0, 10, 20.0) }

        val result = calculated(entries, stages, actions)

        assertEquals(2, result.setsFor("chest:mid_lower_chest"))
        assertEquals("2026-11-27", result.start.toString())
        assertEquals("2026-12-10", result.end.toString())
    }

    @Test
    fun `levels split zero, one to six, seven to fifteen and sixteen plus sets`() {
        assertEquals(SubpartHeatLevel.NONE, SubpartHeatRules.levelFor(0))
        assertEquals(SubpartHeatLevel.LIGHT, SubpartHeatRules.levelFor(1))
        assertEquals(SubpartHeatLevel.LIGHT, SubpartHeatRules.levelFor(6))
        assertEquals(SubpartHeatLevel.MODERATE, SubpartHeatRules.levelFor(7))
        assertEquals(SubpartHeatLevel.MODERATE, SubpartHeatRules.levelFor(15))
        assertEquals(SubpartHeatLevel.HIGH, SubpartHeatRules.levelFor(16))
    }
}