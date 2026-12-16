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

    fun resolveSession(
        facts: SessionFacts,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        idleMinutes: Int = DEFAULT_IDLE_MINUTES
    ): SessionResolution {
        if (facts.isRestDay) return SessionResolution(SessionState.REST)
        if (facts.validSets == 0) return SessionResolution(SessionState.TODO)
        val active = facts.lastActiveAt
        if (active == null) return SessionResolution(SessionState.COMPLETED, facts.startedAt ?: facts.finishedAt)
        val currentDate = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val sessionDate = runCatching { LocalDate.parse(facts.date) }.getOrNull()
        val activeDate = java.time.Instant.ofEpochMilli(active).atZone(zone).toLocalDate()
        val reopened = facts.reopenedAt != null && facts.reopenedAt >= active
        val targetReached = facts.plannedSets > 0 && facts.validSets >= facts.plannedSets
        if (facts.finishedAt != null && active <= facts.finishedAt) {
            return SessionResolution(SessionState.COMPLETED, facts.finishedAt)
        }
        if (!reopened && targetReached) {
            return SessionResolution(SessionState.COMPLETED, active, shouldPersistCompletion = facts.finishedAt == null)
        }
        val crossedDay = (sessionDate != null && sessionDate != currentDate) || activeDate != currentDate
        val idleTimeoutMs = normalizeIdleMinutes(idleMinutes) * 60_000L
        if (crossedDay || now - active >= idleTimeoutMs) {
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
