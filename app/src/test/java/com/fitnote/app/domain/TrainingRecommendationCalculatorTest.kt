package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingRecommendationCalculatorTest {
    private val reference = LocalDate.of(2026, 12, 15)
    private val categories = listOf(
        CategoryEntity("chest", "胸部", true, 0),
        CategoryEntity("back", "背部", true, 1),
        CategoryEntity("shoulders", "肩部", true, 2),
        CategoryEntity("arms", "手臂", true, 3),
        CategoryEntity("legs", "腿部", true, 4),
        CategoryEntity("abs", "腹部", true, 5)
    )
    private val subcategories = listOf(
        SubcategoryEntity("chest", "upper_chest", "上胸", 0),
        SubcategoryEntity("back", "lats", "背阔", 0),
        SubcategoryEntity("shoulders", "side_delt", "中束", 0),
        SubcategoryEntity("arms", "biceps", "二头", 0),
        SubcategoryEntity("legs", "quads", "股四头", 0),
        SubcategoryEntity("abs", "abs", "腹部", 0)
    )

    @Test
    fun `original 28 day pattern scoring reason and ordering use saved strength facts`() {
        val actions = listOf(
            action("chest-action", "杠铃卧推", "chest"),
            action("back-action", "引体向上", "back"),
            action("shoulder-action", "哑铃推举", "shoulders"),
            action("arm-action", "哑铃弯举", "arms"),
            action("leg-action", "杠铃深蹲", "legs"),
            action("abs-action", "卷腹", "abs"),
            action("deleted-shoulder", "已删除推举", "shoulders").copy(deletedAt = 1),
            action("deleted-arm", "已删除弯举", "arms").copy(deletedAt = 1)
        )
        val dated = listOf(
            Triple("c-today", reference, "chest-action"),
            Triple("c-edge", reference.minusDays(28), "chest-action"),
            Triple("b-recent", reference.minusDays(5), "back-action"),
            Triple("l-too-old", reference.minusDays(29), "leg-action")
        )
        val entries = dated.map { (id, date, actionId) ->
            EntryEntity(id, date.toString(), actionId = actionId, position = 0, type = "NORMAL")
        } + EntryEntity("c-duplicate-set", reference.toString(), actionId = "chest-action", position = 1, type = "NORMAL")
        val stages = entries.map { StageEntity(it.id + "-stage", it.id, 0, 5, 10.0) }
        val templates = listOf(
            TemplateEntity("deleted-high", "已删除高分模板", "", position = 0, deletedAt = 1),
            TemplateEntity("empty", "空模板", "", position = 1),
            TemplateEntity("unavailable", "含删除动作模板", "", position = 2),
            TemplateEntity("legs", "腿部恢复", "", position = 3),
            TemplateEntity("cover", "肩臂补全", "", position = 4),
            TemplateEntity("zeros", "零目标组", "", position = 5)
        )
        val links = listOf(
            TemplateActionEntity("deleted-high", "shoulder-action", 0, 1),
            TemplateActionEntity("deleted-high", "arm-action", 1, 1),
            TemplateActionEntity("deleted-high", "leg-action", 2, 1),
            TemplateActionEntity("deleted-high", "abs-action", 3, 1),
            TemplateActionEntity("unavailable", "deleted-shoulder", 0, 1),
            TemplateActionEntity("unavailable", "deleted-arm", 1, 1),
            TemplateActionEntity("legs", "leg-action", 0, 1),
            TemplateActionEntity("cover", "shoulder-action", 0, 1),
            TemplateActionEntity("cover", "arm-action", 1, 1),
            TemplateActionEntity("zeros", "leg-action", 0, 0)
        )

        val result = calculate(actions, entries, stages, templates, links)

        assertEquals(listOf("chest" to 2, "back" to 1), result.trainedParts.map { it.partId to it.occurrences })
        assertEquals(
            listOf("shoulders", "arms", "legs", "abs"),
            result.missedParts.map { it.partId }
        )
        assertEquals("肩臂补全", result.conclusion)
        assertEquals("cover", result.recommendedTemplateId)
        assertEquals("最近28天未训练：肩部、手臂、腿部、腹部", result.reason)
        assertEquals(listOf("chest", "back", "shoulders", "arms", "legs", "abs"), result.categoryCounts.keys.toList())
        assertEquals(listOf(2, 1, 0, 0, 0, 0), result.categoryCounts.values.toList())
    }

    @Test
    fun `updated deleted invalid and rest day facts recompute the template recommendation`() {
        val actions = listOf(
            action("press", "杠铃卧推", "chest"),
            action("fly", "哑铃飞鸟", "chest"),
            action("raise", "侧平举", "shoulders")
        )
        val templates = listOf(
            TemplateEntity("shoulders", "肩部日", "", position = 0),
            TemplateEntity("chest", "胸部日", "", position = 1)
        )
        val links = listOf(
            TemplateActionEntity("shoulders", "raise", 0, 3),
            TemplateActionEntity("chest", "press", 0, 3),
            TemplateActionEntity("chest", "fly", 1, 3)
        )
        val entry = EntryEntity("press-set", reference.toString(), actionId = "press", position = 0, type = "NORMAL")
        var stages = listOf(StageEntity("press-stage", entry.id, 0, 5, 10.0))

        val initial = calculate(actions, listOf(entry), stages, templates, links)
        assertEquals("肩部日", initial.conclusion)
        assertEquals(50.0, initial.volume.currentSevenDaysKg, 0.0)

        stages = listOf(stages.single().copy(reps = 8))
        val edited = calculate(actions, listOf(entry), stages, templates, links)
        assertEquals("肩部日", edited.conclusion)
        assertEquals(80.0, edited.volume.currentSevenDaysKg, 0.0)
        assertEquals(listOf("chest" to 1), edited.trainedParts.map { it.partId to it.occurrences })

        val invalidReps = calculate(actions, listOf(entry), stages.map { it.copy(reps = 0) }, templates, links)
        assertEquals("胸部日", invalidReps.conclusion)
        assertEquals(0.0, invalidReps.volume.currentSevenDaysKg, 0.0)
        assertTrue(invalidReps.actionBalance.isEmpty())

        val rest = listOf(DayEntity(reference.toString(), isRestDay = true))
        val onRestDay = calculate(actions, listOf(entry), stages, templates, links, days = rest)
        assertEquals("胸部日", onRestDay.conclusion)
        assertTrue(onRestDay.trainedParts.isEmpty())
    }

    @Test
    fun `stable category identity wins and legacy names otherwise use original keyword order`() {
        val actions = listOf(
            action("renamed", "深蹲改名样本", "chest"),
            ActionEntity("legacy-legs", "哑铃深蹲"),
            ActionEntity("legacy-abs", "平板支撑"),
            ActionEntity("unknown", "无关键字动作")
        )
        val entries = listOf("renamed", "legacy-legs", "legacy-abs", "unknown").mapIndexed { index, actionId ->
            EntryEntity("e$index", reference.toString(), actionId = actionId, position = index, type = "NORMAL")
        }
        val stages = entries.map { StageEntity(it.id + "-s", it.id, 0, 5, 10.0) }

        val result = calculate(actions, entries, stages, emptyList(), emptyList())

        assertEquals(1, result.categoryCounts.getValue("chest"))
        assertEquals(1, result.categoryCounts.getValue("legs"))
        assertEquals(2, result.categoryCounts.getValue("abs"))
        assertEquals(listOf("abs", "chest", "legs"), result.trainedParts.map { it.partId })
        assertEquals("暂无推荐", result.conclusion)
        assertNull(result.recommendedTemplateId)
        assertEquals("最近28天未训练：背部、肩部、手臂", result.reason)
    }

    @Test
    fun `rolling volume action balance only counts kg capacity from external and weighted added load`() {
        val actions = listOf(
            action("chest", "卧推", "chest"),
            action("back", "引体向上", "back"),
            action("shoulders", "推举", "shoulders"),
            action("assisted", "辅助引体", "back").copy(bodyweightMode = "ASSISTED")
        )
        val samples = listOf(
            Triple("today", reference, "chest" to 50.0),
            Triple("six-days-ago", reference.minusDays(6), "chest" to 100.0),
            Triple("seven-days-ago", reference.minusDays(7), "back" to 50.0),
            Triple("thirteen-days-ago", reference.minusDays(13), "shoulders" to 25.0),
            Triple("assisted", reference.minusDays(4), "assisted" to -50.0),
            Triple("outside", reference.minusDays(29), "chest" to 900.0)
        )
        val entries = samples.map { (id, date, pair) ->
            EntryEntity(id, date.toString(), actionId = pair.first, position = 0, type = "NORMAL")
        }
        val stages = samples.map { (id, _, pair) ->
            val weight = kotlin.math.abs(pair.second) / 5.0
            StageEntity(id + "-stage", id, 0, 5, weight)
        }

        val result = calculate(actions, entries, stages, emptyList(), emptyList())

        assertEquals(150.0, result.volume.currentSevenDaysKg, 0.0)
        assertEquals(75.0, result.volume.previousSevenDaysKg, 0.0)
        assertEquals(100.0, result.volume.changePercent!!, 0.05)
        assertEquals(TrainingVolumeDirection.INCREASED, result.volume.direction)
        // 辅助组不计入 kg 容量，因此不进入容量平衡列表。
        assertEquals(listOf("chest", "back", "shoulders"), result.actionBalance.map { it.actionId })
        assertEquals(listOf(150.0, 50.0, 25.0), result.actionBalance.map { it.absoluteVolumeKg })
        assertEquals(listOf(66.67, 22.22, 11.11), result.actionBalance.map { it.sharePercent })
        assertEquals(150.0, result.actionBalance.single { it.actionId == "chest" }.signedVolumeKg, 0.0)
    }

    @Test
    fun `part status factors come from the same baseline calculator and do not require a session`() {
        val act = action("upper", "上斜卧推", "chest", "chest:upper_chest")
        val entry = EntryEntity("set", reference.toString(), actionId = act.id, position = 0, type = "NORMAL")
        val stage = StageEntity("stage", entry.id, 0, 5, 10.0)
        val config = StatBaselineConfig(
            adaptive = false,
            ranges = mapOf("chest" to StatBaselineRange(1.0, 3.0))
        )

        val result = calculate(
            listOf(act), listOf(entry), listOf(stage), emptyList(), emptyList(),
            actionCategories = listOf(ActionCategoryEntity("upper", "chest")),
            actionSubcategories = listOf(ActionSubcategoryEntity("upper", "chest", "upper_chest")),
            config = config
        )

        assertEquals(StatTrainingStatus.LOW, result.partStatuses.single { it.partId == "chest" }.status)
        assertEquals(StatTrainingStatus.UNKNOWN, result.partStatuses.single { it.partId == "biceps" }.status)
        assertEquals(1, result.partStatuses.single { it.partId == "chest" }.window.sets)
    }

    private fun calculate(
        actions: List<ActionEntity>,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        templates: List<TemplateEntity>,
        links: List<TemplateActionEntity>,
        days: List<DayEntity> = emptyList(),
        actionCategories: List<ActionCategoryEntity> = emptyList(),
        actionSubcategories: List<ActionSubcategoryEntity> = emptyList(),
        config: StatBaselineConfig? = null
    ) = TrainingRecommendationCalculator.calculate(
        entries = entries,
        stages = stages,
        actions = actions,
        templates = templates,
        templateActions = links,
        categories = categories,
        subcategories = subcategories,
        actionCategories = actionCategories,
        actionSubcategories = actionSubcategories,
        days = days,
        dayTemplates = emptyList(),
        baselineConfig = config,
        referenceDate = reference
    )

    private fun action(
        id: String,
        name: String,
        category: String,
        subcategory: String = "$category:test"
    ) = ActionEntity(
        id = id,
        name = name,
        categories = category,
        subcategories = subcategory
    )
}
