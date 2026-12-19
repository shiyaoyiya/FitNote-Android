package com.fitnote.app.domain

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

object TrainingRules {
    const val DEFAULT_IDLE_MINUTES = 15
    const val IDLE_TIMEOUT_MS = DEFAULT_IDLE_MINUTES * 60 * 1000L
    val ALLOWED_IDLE_MINUTES = listOf(15, 30, 60, 90, 120)

    fun normalizeIdleMinutes(minutes: Int): Int =
        minutes.takeIf { it in ALLOWED_IDLE_MINUTES } ?: DEFAULT_IDLE_MINUTES

    fun stageTotal(reps: Int, weightKg: Double, mode: BodyweightMode, unilateral: Boolean): Double {
        if (reps <= 0) return 0.0
        val raw = when (mode) {
            BodyweightMode.ASSISTED -> -weightKg
            else -> weightKg
        } * reps
        return raw * if (unilateral) 2 else 1
    }

    fun entryTotal(entry: Entry, mode: BodyweightMode, unilateral: Boolean): Double {
        if (entry.isPlaceholder) return 0.0
        return entry.stages.sumOf { stageTotal(it.reps, it.weightKg, mode, unilateral) }
    }

    fun estimatedOneRm(weightKg: Double, reps: Int): Double =
        if (weightKg <= 0 || reps <= 0) 0.0 else weightKg * (1.0 + reps / 30.0)

    fun roundWeight(value: Double): Double = (value * 100).roundToLong() / 100.0

    /**
     * Infers the set type from stage weights relative to the first stage:
     * lighter only → drop, heavier only → increasing, all equal → rest-pause, mixed → compound.
     * A single-stage set stays a normal set.
     */
    @JvmName("classifySetTypeFromWeights")
    fun classifySetType(stageWeights: List<Double>): SetType {
        if (stageWeights.size <= 1) return SetType.NORMAL
        val first = stageWeights.first()
        val eps = 0.000_001
        val rest = stageWeights.drop(1)
        val hasLighter = rest.any { it < first - eps }
        val hasHeavier = rest.any { it > first + eps }
        return when {
            hasLighter && hasHeavier -> SetType.COMPOUND
            hasLighter -> SetType.DROP
            hasHeavier -> SetType.INCREASING
            else -> SetType.REST_PAUSE
        }
    }

    fun classifySetType(stages: List<Stage>): SetType = classifySetType(stages.map { it.weightKg })

    fun resolveSession(
        facts: SessionFacts,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        idleMinutes: Int = DEFAULT_IDLE_MINUTES,
        restTimerActive: Boolean = false
    ): SessionResolution {
        if (facts.isRestDay) return SessionResolution(SessionState.REST)
        if (facts.validSets == 0) return SessionResolution(SessionState.TODO)
        val active = facts.lastActiveAt
        if (active == null) return SessionResolution(SessionState.COMPLETED, facts.startedAt ?: facts.finishedAt)
        val currentDate = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val sessionDate = runCatching { LocalDate.parse(facts.date) }.getOrNull()
        val activeDate = java.time.Instant.ofEpochMilli(active).atZone(zone).toLocalDate()
        val reopened = facts.reopenedAt != null && facts.reopenedAt >= active
        // 完成 = 计划内每个动作都练满目标组数；只按总组数累计会把“一个动作刷了很多组、
        // 其它动作还没动”误判为已完成。
        val planUnfinished = facts.plannedSets > 0 &&
            (facts.validSets < facts.plannedSets || facts.unfinishedPlannedActions > 0)
        val targetReached = facts.plannedSets > 0 && !planUnfinished
        if (facts.finishedAt != null && active <= facts.finishedAt) {
            return SessionResolution(SessionState.COMPLETED, facts.finishedAt)
        }
        if (!reopened && targetReached) {
            return SessionResolution(SessionState.COMPLETED, active, shouldPersistCompletion = facts.finishedAt == null)
        }
        val isTodaySession = facts.date == currentDate.toString()
        // 后台组间休息还在计时：说明训练仍在进行，绝不因为“静默”把今天判成已完成。
        if (restTimerActive && isTodaySession) return SessionResolution(SessionState.ACTIVE)
        val crossedDay = (sessionDate != null && sessionDate != currentDate) || activeDate != currentDate
        val idleTimeoutMs = normalizeIdleMinutes(idleMinutes) * 60_000L
        if (crossedDay) {
            return SessionResolution(SessionState.COMPLETED, active, shouldPersistCompletion = facts.finishedAt == null)
        }
        // 计划还有动作没练完时，静默再久也保持“训练中”，只能由用户手动结束。
        if (!planUnfinished && now - active >= idleTimeoutMs) {
            return SessionResolution(SessionState.COMPLETED, active, shouldPersistCompletion = facts.finishedAt == null)
        }
        return SessionResolution(SessionState.ACTIVE)
    }

    fun bmr(profile: BodyProfile): Double = bmr(profile, LocalDate.now())

    fun bmr(profile: BodyProfile, today: LocalDate): Double =
        BodyProfileRules.bmr(profile, today) ?: 0.0

    fun tdee(profile: BodyProfile): Double = tdee(profile, LocalDate.now())

    fun tdee(profile: BodyProfile, today: LocalDate): Double =
        BodyProfileRules.tdee(profile, today) ?: 0.0
}
