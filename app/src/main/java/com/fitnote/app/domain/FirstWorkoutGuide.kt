package com.fitnote.app.domain

import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.time.ZoneId

/**
 * 第一次训练新手指引弹窗的显示条件判断。
 *
 * 只要历史里出现过任意一天已完成的训练（手动结束、练满计划目标组、或静默/跨天自动完成），
 * 就视为已经有一条完整训练记录，弹窗不再出现；休息日与只有占位组的日期不算。
 */
object FirstWorkoutGuide {
    fun hasCompletedWorkout(
        days: List<DayEntity>,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        dayActions: List<DayActionEntity>,
        idleMinutes: Int,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault()
    ): Boolean {
        val stageEntryIds = stages.mapTo(HashSet()) { it.entryId }
        val validEntries = entries.filter { !it.isPlaceholder && it.id in stageEntryIds }
        if (validEntries.isEmpty()) return false
        val validByDate = validEntries.groupBy { it.date }
        val dayByDate = days.associateBy { it.date }
        val plannedByDate = dayActions.filter { it.included }.groupBy { it.date }
        for ((date, dayEntries) in validByDate) {
            val day = dayByDate[date] ?: continue
            if (day.isRestDay) continue
            val setsByAction = dayEntries.groupBy { it.actionId }
                .mapValues { (_, list) -> TrainingRules.recordedSetCount(list.map { it.side }) }
            val planned = plannedByDate[date].orEmpty()
            val unfinished = planned.count { (setsByAction[it.actionId] ?: 0) < it.targetSets }
            val facts = SessionFacts(
                date = date,
                isRestDay = false,
                plannedSets = planned.sumOf { it.targetSets },
                validSets = setsByAction.values.sum(),
                startedAt = day.startedAt,
                lastActiveAt = day.lastActiveAt,
                finishedAt = day.finishedAt,
                reopenedAt = day.reopenedAt,
                unfinishedPlannedActions = unfinished
            )
            val resolution = TrainingRules.resolveSession(
                facts = facts,
                now = now,
                zone = zone,
                idleMinutes = idleMinutes,
                restTimerActive = false
            )
            if (resolution.state == SessionState.COMPLETED) return true
        }
        return false
    }
}