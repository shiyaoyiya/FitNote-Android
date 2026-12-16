package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnnualOverviewCalculatorTest {
    @Test
    fun `a year counts real strength and aerobic days once while keeping rest and empty days separate`() {
        val strengthTemplate = DayTemplateEntity(
            id = "strength-template",
            date = "2026-01-05",
            name = "上肢力量",
            color = "#123456"
        )
        val aerobicTemplate = DayTemplateEntity(
            id = "aerobic-template",
            date = "2026-01-06",
            name = "户外跑",
            color = "#01847f",
            isAerobic = true,
            aerobicMinutes = 30.0
        )
        val mixedStrength = strengthTemplate.copy(
            id = "mixed-strength",
            date = "2026-01-08",
            name = "下肢力量",
            color = "#234567",
            position = 0
        )
        val mixedAerobic = aerobicTemplate.copy(
            id = "mixed-aerobic",
            date = "2026-01-08",
            name = "划船",
            color = "#345678",
            position = 1
        )
        val overview = AnnualOverviewCalculator.calculate(
            year = 2026,
            days = listOf(
                DayEntity("2026-01-05"),
                DayEntity("2026-01-06"),
                DayEntity("2026-01-07", isRestDay = true, color = "#abcdef", restReason = "恢复"),
                DayEntity("2026-01-08"),
                DayEntity("2026-01-09")
            ),
            dayTemplates = listOf(
                strengthTemplate,
                aerobicTemplate,
                mixedStrength,
                mixedAerobic,
                DayTemplateEntity("other-year", "2025-01-05", "去年", "#000001")
            ),
            entries = listOf(
                entry("strength", "2026-01-05", "squat", "strength-template"),
                entry("placeholder", "2026-01-05", "squat", "strength-template", placeholder = true),
                entry("mixed-strength-entry", "2026-01-08", "squat", "mixed-strength"),
                entry("rest-entry", "2026-01-07", "squat", null),
                entry("invalid", "2026-01-09", "squat", null)
            ),
            stages = listOf(
                StageEntity("s1", "strength", 0, reps = 5, weightKg = 100.0),
                StageEntity("s2", "placeholder", 0, reps = 5, weightKg = 100.0),
                StageEntity("s3", "mixed-strength-entry", 0, reps = 8, weightKg = 50.0),
                StageEntity("s4", "rest-entry", 0, reps = 5, weightKg = 80.0),
                StageEntity("s5", "invalid", 0, reps = 0, weightKg = 80.0)
            ),
            actions = listOf(
                ActionEntity("squat", "深蹲"),
                ActionEntity("run", "跑步")
            )
        )

        assertEquals(12, overview.months.size)
        assertEquals(2, overview.strengthDays)
        assertEquals(2, overview.aerobicDays)
        assertEquals(1, overview.daysWithBoth)
        assertEquals(3, overview.totalTrainingDays)
        assertEquals(1, overview.restDays)
        assertEquals(AnnualDayKind.STRENGTH, overview.day(LocalDate.parse("2026-01-05"))?.kind)
        assertEquals("#123456", overview.day(LocalDate.parse("2026-01-05"))?.colorHex)
        assertEquals(AnnualDayKind.AEROBIC, overview.day(LocalDate.parse("2026-01-06"))?.kind)
        assertEquals(AnnualDayKind.REST, overview.day(LocalDate.parse("2026-01-07"))?.kind)
        assertEquals("#abcdef", overview.day(LocalDate.parse("2026-01-07"))?.colorHex)
        assertEquals(AnnualDayKind.STRENGTH_AND_AEROBIC, overview.day(LocalDate.parse("2026-01-08"))?.kind)
        assertEquals("#234567", overview.day(LocalDate.parse("2026-01-08"))?.colorHex)
        assertEquals("#345678", overview.day(LocalDate.parse("2026-01-08"))?.secondaryColorHex)
        assertEquals(AnnualDayKind.EMPTY, overview.day(LocalDate.parse("2026-01-09"))?.kind)
        assertNull(overview.day(LocalDate.of(2025, 1, 5)))
        assertTrue(overview.day(LocalDate.parse("2026-01-08"))!!.countsAsTraining)
        assertFalse(overview.day(LocalDate.parse("2026-01-07"))!!.countsAsTraining)
        assertFalse(overview.day(LocalDate.parse("2026-01-09"))!!.countsAsTraining)
    }

    @Test
    fun `mini calendars use Sunday first fixed week cells and retain leap day`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 2024,
            days = emptyList(),
            dayTemplates = emptyList(),
            entries = emptyList(),
            stages = emptyList(),
            actions = emptyList()
        )

        assertEquals(12, overview.months.size)
        assertEquals((1..12).toList(), overview.months.map { it.month })
        assertTrue(overview.months.all { it.cells.size in 28..42 && it.cells.size % 7 == 0 })
        val january = overview.months.first()
        assertNull(january.cells.first())
        assertEquals(LocalDate.of(2024, 1, 1), january.cells[1]?.date)
        val february = overview.months[1]
        assertEquals(LocalDate.of(2024, 2, 29), february.cells.filterNotNull().last().date)
        assertNull(february.cells.last())
    }

    @Test
    fun `an empty historical year does not invent training or rest facts`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 1999,
            days = listOf(DayEntity("2026-01-01")),
            dayTemplates = listOf(DayTemplateEntity("future", "2026-01-01", "训练", "#112233")),
            entries = listOf(entry("outside", "2026-01-01", "squat", null)),
            stages = listOf(StageEntity("outside-stage", "outside", 0, reps = 5, weightKg = 20.0)),
            actions = listOf(ActionEntity("squat", "深蹲"))
        )

        assertEquals(0, overview.totalTrainingDays)
        assertEquals(0, overview.strengthDays)
        assertEquals(0, overview.aerobicDays)
        assertEquals(0, overview.restDays)
        assertTrue(
            overview.months.flatMap { it.cells }.filterNotNull()
                .all { it.kind == AnnualDayKind.EMPTY }
        )
    }

    private fun entry(
        id: String,
        date: String,
        actionId: String,
        templateId: String?,
        placeholder: Boolean = false
    ) = EntryEntity(
        id = id,
        date = date,
        templateId = templateId,
        actionId = actionId,
        position = 0,
        type = SetType.NORMAL.name,
        isPlaceholder = placeholder
    )
}
