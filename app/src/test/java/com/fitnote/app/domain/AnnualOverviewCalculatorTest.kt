package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateEntity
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
            ),
            today = LocalDate.of(2025, 12, 31)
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
        // 整个 2026 年都还没到来：没有已过去的天数/月份，出勤率和月均留空
        assertNull(overview.attendanceRate)
        assertNull(overview.monthlyAverageTrainingDays)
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
    fun `an empty historical year counts all its days as rest without inventing training facts`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 1999,
            days = listOf(DayEntity("2026-01-01")),
            dayTemplates = listOf(DayTemplateEntity("future", "2026-01-01", "训练", "#112233")),
            entries = listOf(entry("outside", "2026-01-01", "squat", null)),
            stages = listOf(StageEntity("outside-stage", "outside", 0, reps = 5, weightKg = 20.0)),
            actions = listOf(ActionEntity("squat", "深蹲")),
            today = LocalDate.of(2026, 12, 31)
        )

        assertEquals(0, overview.totalTrainingDays)
        assertEquals(0, overview.strengthDays)
        assertEquals(0, overview.aerobicDays)
        assertEquals(365, overview.restDays)
        assertTrue(
            overview.months.flatMap { it.cells }.filterNotNull()
                .all { it.kind == AnnualDayKind.REST }
        )
        assertFalse(overview.day(LocalDate.of(1999, 6, 1))!!.countsAsTraining)
    }

    @Test
    fun `blank days up to today count as rest while future blank days stay empty`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 2026,
            days = listOf(
                DayEntity("2026-03-01"),
                DayEntity("2026-03-03", isRestDay = true, color = "#abcdef"),
                DayEntity("2026-03-06", isRestDay = true)
            ),
            dayTemplates = listOf(
                DayTemplateEntity("aer", "2026-03-04", "户外跑", "#01847f", isAerobic = true, aerobicMinutes = 30.0)
            ),
            entries = listOf(
                entry("e1", "2026-03-02", "squat", null)
            ),
            stages = listOf(StageEntity("s1", "e1", 0, reps = 5, weightKg = 60.0)),
            actions = listOf(ActionEntity("squat", "深蹲")),
            today = LocalDate.of(2026, 3, 5)
        )

        // 3-01、3-02（训练）、3-03（自定义休息）、3-04（有氧）、3-05（今天，空白算休息）
        assertEquals(AnnualDayKind.REST, overview.day(LocalDate.parse("2026-03-01"))?.kind)
        assertEquals(AnnualDayKind.STRENGTH, overview.day(LocalDate.parse("2026-03-02"))?.kind)
        assertEquals(AnnualDayKind.REST, overview.day(LocalDate.parse("2026-03-03"))?.kind)
        assertEquals("#abcdef", overview.day(LocalDate.parse("2026-03-03"))?.colorHex)
        assertEquals(AnnualDayKind.AEROBIC, overview.day(LocalDate.parse("2026-03-04"))?.kind)
        assertEquals(AnnualDayKind.REST, overview.day(LocalDate.parse("2026-03-05"))?.kind)
        assertEquals(AnnualDayKind.EMPTY, overview.day(LocalDate.parse("2026-03-07"))?.kind)
        // 3-06 是未来的自定义休息日，仍然算休息日
        assertEquals(AnnualDayKind.REST, overview.day(LocalDate.parse("2026-03-06"))?.kind)
        // 1~2 月（31+28）全空白 + 3 月 01、03（自定义）、05、06（自定义）
        assertEquals(63, overview.restDays)
        // 截至 3-05 已过去 64 天、3 个月；训练 2 天
        assertEquals(2f / 64f, overview.attendanceRate!!, 0.0001f)
        assertEquals(2f / 3f, overview.monthlyAverageTrainingDays!!, 0.0001f)
    }

    @Test
    fun `days without saved template color fall back to library template color and defaults`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 2026,
            days = listOf(
                DayEntity("2026-02-01"),
                DayEntity("2026-02-02"),
                DayEntity("2026-02-05")
            ),
            dayTemplates = listOf(
                DayTemplateEntity("legacy-lib", "2026-02-01", "背+后束+三头", ""),
                DayTemplateEntity("legacy-default", "2026-02-02", "已删除模板", ""),
                DayTemplateEntity(
                    "legacy-aerobic", "2026-02-05", "户外跑", "",
                    isAerobic = true, aerobicMinutes = 30.0
                )
            ),
            entries = listOf(
                entry("e1", "2026-02-01", "row", "legacy-lib"),
                entry("e2", "2026-02-02", "row", "legacy-default")
            ),
            stages = listOf(
                StageEntity("s1", "e1", 0, reps = 8, weightKg = 50.0),
                StageEntity("s2", "e2", 0, reps = 8, weightKg = 50.0)
            ),
            actions = listOf(ActionEntity("row", "划船")),
            templates = listOf(
                TemplateEntity("t1", "背+后束+三头", "#eb261a"),
                TemplateEntity("t2", "胸+中束+二头", "#93d5dc")
            )
        )

        assertEquals("#eb261a", overview.day(LocalDate.parse("2026-02-01"))?.colorHex)
        assertEquals("#93d5dc", overview.day(LocalDate.parse("2026-02-02"))?.colorHex)
        assertEquals("#01847f", overview.day(LocalDate.parse("2026-02-05"))?.colorHex)
    }

    @Test
    fun `a saved day custom color wins over template snapshot color`() {
        val overview = AnnualOverviewCalculator.calculate(
            year = 2026,
            days = listOf(DayEntity("2026-02-03", color = "#445566")),
            dayTemplates = listOf(DayTemplateEntity("snap", "2026-02-03", "胸", "")),
            entries = listOf(entry("e3", "2026-02-03", "bench", "snap")),
            stages = listOf(StageEntity("s3", "e3", 0, reps = 8, weightKg = 60.0)),
            actions = listOf(ActionEntity("bench", "卧推")),
            templates = listOf(TemplateEntity("t", "胸", "#eb261a"))
        )

        assertEquals("#445566", overview.day(LocalDate.parse("2026-02-03"))?.colorHex)
    }

    @Test
    fun `optional real golden backup resolves every training day color`() {
        val path = System.getenv("FITNOTE_REAL_BACKUP") ?: return
        val parsed = com.fitnote.app.backup.BackupFormat.parse(java.io.File(path).readText())
        val overview = AnnualOverviewCalculator.calculate(
            year = 2026,
            days = parsed.days,
            dayTemplates = parsed.dayTemplates,
            entries = parsed.entries,
            stages = parsed.stages,
            actions = parsed.actions,
            templates = parsed.templates
        )
        val trainingDays = overview.months.flatMap { it.cells }.filterNotNull().filter { it.countsAsTraining }
        assertTrue(trainingDays.isNotEmpty())
        assertTrue(trainingDays.all { it.colorHex.isNotBlank() })
        assertEquals("#eb261a", overview.day(LocalDate.parse("2026-06-13"))?.colorHex)
        assertEquals("#93d5dc", overview.day(LocalDate.parse("2026-06-14"))?.colorHex)
        assertEquals("#8076a3", overview.day(LocalDate.parse("2026-08-05"))?.colorHex)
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
