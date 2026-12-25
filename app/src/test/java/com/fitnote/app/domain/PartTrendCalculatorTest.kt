package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PartTrendCalculatorTest {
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
        SubcategoryEntity("abs", "abs", "腹部", 0),
        SubcategoryEntity("c:test", "sub:first", "自定义一", 0),
        SubcategoryEntity("c:test", "sub:second", "自定义二", 1)
    )

    private fun action(
        id: String,
        categories: String,
        subcategories: String = ""
    ) = ActionEntity(id, id, categories = categories, subcategories = subcategories)

    private fun entry(
        id: String,
        date: String,
        actionId: String,
        placeholder: Boolean = false
    ) = EntryEntity(id, date, actionId = actionId, position = 0, type = "NORMAL", isPlaceholder = placeholder)

    private fun calculated(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        target: String = PartTrendCalculator.ORIGINAL_CHEST,
        period: SummaryPeriod = SummaryPeriod.MONTH,
        year: Int = 2026,
        month: Int = 12,
        window: PartTrendWindow = PartTrendWindow.FOURTEEN,
        referenceDate: LocalDate? = LocalDate.of(2026, 12, 10),
        days: List<DayEntity> = emptyList()
    ) = PartTrendCalculator.calculate(
        entries, stages, actions, categories, subcategories,
        emptyList(), emptyList(), days, emptyList(),
        target, period, year, month, window, referenceDate
    )

    @Test
    fun `catalog exposes the original twelve parts in order plus custom parts and subparts`() {
        val catalog = PartTrendCalculator.catalog(categories, subcategories)

        assertEquals(
            listOf("胸部", "上斜方", "竖脊肌", "背部", "前束", "中束", "后束", "二头", "三头", "腿部", "小腿", "臀部", "腹部", "自定义部位"),
            catalog.map { it.name }
        )
        assertEquals(PartTrendCalculator.ORIGINAL_CHEST, catalog.first().id)
        assertEquals(listOf("上胸", "中下胸"), catalog.first().options.drop(1).map { it.name })
        val custom = catalog.last()
        assertEquals(listOf("自定义部位（全部）", "自定义一", "自定义二"), custom.options.map { it.name })
    }

    @Test
    fun `multi category actions count once per category and only use the first selected subcategory`() {
        val actions = listOf(
            action(
                "multi",
                "chest|back|c:test",
                "chest:upper_chest|chest:mid_lower_chest|back:lats|c:test:sub:first|c:test:sub:second"
            )
        )
        val entries = listOf(entry("one", "2026-12-01", "multi"))
        val stages = listOf(StageEntity("one:0", "one", 0, 10, 20.0))

        val chest = calculated(entries, stages, actions)
        val upper = calculated(entries, stages, actions, PartTrendCalculator.sub("chest", "upper_chest"))
        val mid = calculated(entries, stages, actions, PartTrendCalculator.sub("chest", "mid_lower_chest"))
        val back = calculated(entries, stages, actions, PartTrendCalculator.ORIGINAL_BACK)
        val lats = calculated(entries, stages, actions, PartTrendCalculator.sub("back", "lats"))
        val custom = calculated(entries, stages, actions, PartTrendCalculator.part("c:test"))
        val first = calculated(entries, stages, actions, PartTrendCalculator.sub("c:test", "sub:first"))
        val second = calculated(entries, stages, actions, PartTrendCalculator.sub("c:test", "sub:second"))

        listOf(chest, upper).forEach {
            assertEquals(1, it.totals.effectiveSets)
            assertEquals(200.0, it.totals.volumeKg, 0.0)
            assertEquals(1, it.totals.trainingDays)
        }
        listOf(chest, upper, back, lats, custom, first).forEach {
            assertEquals(1, it.buckets.single().effectiveSets)
            assertEquals(200.0, it.buckets.single().volumeKg, 0.0)
        }
        listOf(mid, second).forEach {
            assertEquals(emptyList<PartTrendBucket>(), it.buckets)
            assertEquals(0, it.totals.effectiveSets)
        }
        listOf(back, lats, custom, first).forEach {
            assertEquals(0, it.totals.effectiveSets)
            assertEquals(0.0, it.totals.volumeKg, 0.0)
        }
    }

    @Test
    fun `an action without a chosen child falls back to the first child of that category`() {
        val actions = listOf(action("fallback", "chest|shoulders"))
        val entries = listOf(entry("one", "2026-12-01", "fallback"))
        val stages = listOf(StageEntity("one:0", "one", 0, 5, 10.0))

        val upper = calculated(entries, stages, actions, PartTrendCalculator.sub("chest", "upper_chest"))
        val chest = calculated(entries, stages, actions)

        assertEquals(1, upper.totals.effectiveSets)
        assertEquals(1, chest.totals.effectiveSets)
        assertEquals(50.0, chest.totals.volumeKg, 0.0)
    }

    @Test
    fun `month trends use training days while year trends use months and preserve the selected target`() {
        val actions = listOf(
            action("upper", "chest", "chest:upper_chest"),
            action("middle", "chest", "chest:mid_lower_chest")
        )
        val entries = listOf(
            entry("a", "2026-12-01", "upper"),
            entry("b", "2026-12-02", "middle"),
            entry("c", "2026-12-07", "upper")
        )
        val stages = listOf(
            StageEntity("a0", "a", 0, 10, 50.0),
            StageEntity("b0", "b", 0, 5, 20.0),
            StageEntity("c0", "c", 0, 10, 30.0)
        )

        val month = calculated(entries, stages, actions)
        val year = calculated(entries, stages, actions, period = SummaryPeriod.YEAR, month = 12)

        assertEquals(listOf("12/1", "12/2", "12/7"), month.buckets.map { it.label })
        assertEquals(listOf(1, 1, 1), month.buckets.map { it.effectiveSets })
        assertEquals(listOf(500.0, 100.0, 300.0), month.buckets.map { it.volumeKg })
        assertEquals(listOf("12月"), year.buckets.map { it.label })
        assertEquals(3, year.buckets.single().effectiveSets)
        assertEquals(900.0, year.buckets.single().volumeKg, 0.0)
    }

    @Test
    fun `seven fourteen and thirty day windows anchor on the latest fact and convert sets per week`() {
        val action = action("chest", "chest", "chest:mid_lower_chest")
        val sample = listOf(
            Triple("d10", "2026-12-10", 50.0),
            Triple("d4", "2026-12-04", 40.0),
            Triple("d3", "2026-12-03", 30.0),
            Triple("n27", "2026-11-27", 20.0),
            Triple("n11", "2026-11-11", 10.0),
            Triple("n10", "2026-11-10", 99.0)
        )
        val entries = sample.map { entry(it.first, it.second, "chest") }
        val stages = sample.map { StageEntity(it.first + "0", it.first, 0, 10, it.third) }

        val seven = calculated(entries, stages, listOf(action), window = PartTrendWindow.SEVEN)
        val fourteen = calculated(entries, stages, listOf(action), window = PartTrendWindow.FOURTEEN)
        val thirty = calculated(entries, stages, listOf(action), window = PartTrendWindow.THIRTY)

        assertEquals(Triple(2, 2, 900.0), Triple(seven.totals.effectiveSets, seven.totals.averageWeeklySets, seven.totals.volumeKg))
        assertEquals(Triple(4, 2, 1400.0), Triple(fourteen.totals.effectiveSets, fourteen.totals.averageWeeklySets, fourteen.totals.volumeKg))
        assertEquals(Triple(5, 1, 1500.0), Triple(thirty.totals.effectiveSets, thirty.totals.averageWeeklySets, thirty.totals.volumeKg))
    }

    @Test
    fun `rest placeholder and invalid facts are excluded while edits and deletions recalculate`() {
        val action = action("chest", "chest", "chest:upper_chest")
        val valid = entry("valid", "2026-12-10", "chest")
        val placeholder = entry("skip", "2026-12-09", "chest", placeholder = true)
        val rest = entry("rest", "2026-12-08", "chest")
        val actions = listOf(action)
        val entries = listOf(valid, placeholder, rest)
        val stages = listOf(
            StageEntity("v", "valid", 0, 10, 10.0),
            StageEntity("p", "skip", 0, 10, 100.0),
            StageEntity("r", "rest", 0, 10, 1000.0),
            StageEntity("z", "valid", 1, 0, 50.0)
        )
        val days = listOf(DayEntity("2026-12-08", isRestDay = true))

        val before = calculated(entries, stages, actions, days = days)
        val edited = calculated(entries, stages.map { if (it.id == "v") it.copy(reps = 12) else it }, actions, days = days)
        val deleted = calculated(entries.drop(1), stages.filterNot { it.entryId == "valid" }, actions, days = days)

        assertEquals(1, before.totals.effectiveSets)
        assertEquals(100.0, before.totals.volumeKg, 0.0)
        assertEquals(120.0, edited.totals.volumeKg, 0.0)
        assertEquals(0, deleted.totals.effectiveSets)
        assertEquals(0.0, deleted.totals.volumeKg, 0.0)
    }

    @Test
    fun `category relations are used when action columns are empty and custom identifiers with colons round trip`() {
        val action = ActionEntity("custom", "自定义动作")
        val entries = listOf(entry("custom-entry", "2026-12-10", "custom"))
        val stages = listOf(StageEntity("custom-stage", "custom-entry", 0, 8, 25.0))

        val result = PartTrendCalculator.calculate(
            entries, stages, listOf(action), categories, subcategories,
            listOf(ActionCategoryEntity("custom", "c:test")),
            listOf(ActionSubcategoryEntity("custom", "c:test", "sub:second")),
            emptyList(), emptyList(), PartTrendCalculator.sub("c:test", "sub:second"),
            SummaryPeriod.MONTH, 2026, 12, PartTrendWindow.SEVEN, LocalDate.of(2026, 12, 10)
        )

        assertEquals(1, result.totals.effectiveSets)
        assertEquals(200.0, result.totals.volumeKg, 0.0)
        assertEquals(PartTrendCalculator.sub("c:test", "sub:second"), result.selectedId)
    }

    @Test
    fun `original trend and recent-window grouping keep their distinct fixed rules`() {
        val actions = listOf(
            action("upper-traps", "back", "back:upper_traps"),
            action("lats", "back", "back:lats"),
            action("calves", "legs", "legs:calves"),
            action("quads", "legs", "legs:quads"),
            action(
                "multi",
                "chest|arms",
                "chest:upper_chest|arms:triceps"
            )
        )
        val entries = listOf(
            entry("traps", "2026-12-10", "upper-traps"),
            entry("lats", "2026-12-10", "lats"),
            entry("calves", "2026-12-10", "calves"),
            entry("quads", "2026-12-10", "quads"),
            entry("multi", "2026-12-10", "multi")
        )
        val stages = entries.map { StageEntity(it.id + ":0", it.id, 0, 10, 10.0) }

        val back = calculated(
            entries, stages, actions,
            target = PartTrendCalculator.ORIGINAL_BACK
        )
        val legs = calculated(
            entries,
            stages,
            actions,
            target = PartTrendCalculator.ORIGINAL_LEGS
        )
        val triceps = calculated(
            entries, stages, actions,
            target = PartTrendCalculator.sub("arms", "triceps")
        )

        assertEquals(2, back.buckets.single().effectiveSets)
        assertEquals(1, back.totals.effectiveSets)
        assertEquals(100.0, back.totals.volumeKg, 0.0)

        assertEquals(2, legs.buckets.single().effectiveSets)
        assertEquals(1, legs.totals.effectiveSets)
        assertEquals(100.0, legs.totals.volumeKg, 0.0)

        assertEquals(1, triceps.buckets.single().effectiveSets)
        assertEquals(0, triceps.totals.effectiveSets)
        assertEquals(0.0, triceps.totals.volumeKg, 0.0)
    }
}
