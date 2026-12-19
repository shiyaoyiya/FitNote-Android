package com.fitnote.app.domain

import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate

sealed interface PlanDayResolution {
    data class Training(
        val templateId: String,
        val templateName: String,
        val dayIndex: Int
    ) : PlanDayResolution

    data class Rest(val dayIndex: Int) : PlanDayResolution
    data class Unavailable(val dayIndex: Int?, val reason: String) : PlanDayResolution
    data object Disabled : PlanDayResolution
}

/**
 * Resolves the original split-plan contract against local template snapshots.
 *
 * Weekly plans use Monday=0 through Sunday=6. Cycle plans look at the nearest matching
 * non-rest snapshot in the previous fourteen days; when that nearest matching training
 * is already a full cycle (or more) ago, or no match exists, the cycle restarts from
 * day 1 (index 0) instead of carrying the stale legacy startOffset. Native stable template
 * ids are authoritative so a soft-deleted or missing template can never become executable.
 */
object TrainingPlanRules {
    const val LOOKBACK_DAYS = 14

    fun normalizeMode(mode: String): String =
        if (mode.trim().lowercase() in setOf("week", "weekly")) "weekly" else "cycle"

    fun planLength(mode: String, cycleLength: Int): Int =
        if (normalizeMode(mode) == "weekly") 7 else cycleLength.coerceIn(1, MAX_CYCLE_DAYS)

    fun resolveDay(
        plan: PlanEntity?,
        slots: List<PlanSlotEntity>,
        templates: List<TemplateEntity>,
        dayTemplates: List<DayTemplateEntity>,
        days: List<DayEntity>,
        date: LocalDate
    ): PlanDayResolution {
        if (plan == null || !plan.enabled) return PlanDayResolution.Disabled
        val mode = normalizeMode(plan.mode)
        val activeById = templates.asMap()
        val relevantSlots = slots.asSequence()
            .filter { normalizeMode(it.mode) == mode }
            .associateBy { it.dayIndex }

        if (mode == "weekly") {
            val index = date.dayOfWeek.value - 1
            return resolveSlot(index, relevantSlots[index], activeById)
        }

        if (plan.cycleLength !in 1..MAX_CYCLE_DAYS) {
            return PlanDayResolution.Unavailable(null, "循环长度无效")
        }
        val length = plan.cycleLength
        val nameToIndex = linkedMapOf<String, Int>()
        repeat(length) { index ->
            val slot = relevantSlots[index] ?: return@repeat
            if (!slot.enabled) return@repeat
            val template = slot.templateId?.let(activeById::get) ?: return@repeat
            // The original plan stored names. Keep its last-write-wins behavior for duplicate
            // names, while accepting both the slot name and the current stable-id name.
            if (slot.templateName.isNotBlank()) nameToIndex[slot.templateName] = index
            nameToIndex[template.name] = index
        }
        val restDates = days.asSequence().filter { it.isRestDay }.map { it.date }.toSet()
        val snapshotsByDate = dayTemplates.asSequence()
            .filter { !it.isAerobic }
            .groupBy { it.date }
        for (daysAgo in 1..LOOKBACK_DAYS) {
            val historicalDate = date.minusDays(daysAgo.toLong())
            if (historicalDate.toString() in restDates) continue
            val match = snapshotsByDate[historicalDate.toString()].orEmpty()
                .sortedWith(compareBy<DayTemplateEntity> { it.position }.thenBy { it.id })
                .firstNotNullOfOrNull { snapshot -> nameToIndex[snapshot.name] }
                ?: continue
            // 距离上一次计划内训练已经超过（或等于）一个完整循环：视作停练后重新开始，
            // 直接从循环第 1 天（索引 0）开始，而不是继续按日历日往前跳。
            if (daysAgo >= length) {
                return resolveSlot(0, relevantSlots[0], activeById)
            }
            val currentIndex = Math.floorMod(match + daysAgo, length)
            return resolveSlot(currentIndex, relevantSlots[currentIndex], activeById)
        }
        // 最近一个循环内没有任何计划内训练记录：从循环第 1 天重新开始。
        return resolveSlot(0, relevantSlots[0], activeById)
    }

    private fun resolveSlot(
        index: Int,
        slot: PlanSlotEntity?,
        activeById: Map<String, TemplateEntity>
    ): PlanDayResolution {
        if (slot == null || !slot.enabled) return PlanDayResolution.Rest(index)
        val template = slot.templateId?.let(activeById::get)
            ?: return PlanDayResolution.Unavailable(
                index,
                slot.templateName.ifBlank { "模板已缺失或删除" }
            )
        return PlanDayResolution.Training(template.id, template.name, index)
    }

    private fun List<TemplateEntity>.asMap(): Map<String, TemplateEntity> =
        asSequence().filter { it.deletedAt == null }.associateBy { it.id }

    /** Defensive persistence bound; the original editor keeps adding days without a product limit. */
    const val MAX_CYCLE_DAYS = 366
}
