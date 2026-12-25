package com.fitnote.app.domain

import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class FirstWorkoutGuideTest {
    private val zone = ZoneOffset.UTC
    private val today = "2026-12-24"
    private val now = Instant.parse("2026-12-24T10:00:00Z").toEpochMilli()

    private fun entry(id: String, date: String = today, actionId: String = "a1") = EntryEntity(
        id = id,
        date = date,
        actionId = actionId,
        position = 0,
        type = SetType.NORMAL.name,
        isPlaceholder = false
    )

    private fun stage(entryId: String) = StageEntity(
        id = "$entryId:0",
        entryId = entryId,
        position = 0,
        reps = 10,
        weightKg = 60.0
    )

    @Test
    fun noDataOrOnlyPlaceholdersDoesNotCountAsCompleted() {
        assertFalse(FirstWorkoutGuide.hasCompletedWorkout(emptyList(), emptyList(), emptyList(), emptyList(), 15, now, zone))

        val placeholder = entry("p:1").copy(isPlaceholder = true)
        assertFalse(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(DayEntity(today, startedAt = now - 60_000, lastActiveAt = now - 60_000)),
                entries = listOf(placeholder),
                stages = listOf(stage(placeholder.id)),
                dayActions = emptyList(),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )
    }

    @Test
    fun activeWorkoutWithoutCompletedRecordStillShowsGuide() {
        val active = entry("e1")
        assertFalse(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(
                    DayEntity(
                        today,
                        startedAt = now - 5 * 60_000,
                        lastActiveAt = now - 60_000
                    )
                ),
                entries = listOf(active),
                stages = listOf(stage(active.id)),
                dayActions = listOf(
                    DayActionEntity(date = today, templateId = "t1", actionId = "a1", position = 0, targetSets = 3)
                ),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )
    }

    @Test
    fun planReachedAllTargetsCountsAsCompletedEvenBeforeFinishedAtPersisted() {
        val done = entry("e1")
        assertTrue(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(
                    DayEntity(
                        today,
                        startedAt = now - 30 * 60_000,
                        lastActiveAt = now - 60_000
                    )
                ),
                entries = listOf(done),
                stages = listOf(stage(done.id)),
                dayActions = listOf(
                    DayActionEntity(date = today, templateId = "t1", actionId = "a1", position = 0, targetSets = 1)
                ),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )
    }

    @Test
    fun manuallyFinishedDayCountsAsCompleted() {
        val done = entry("e1")
        assertTrue(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(
                    DayEntity(
                        today,
                        startedAt = now - 30 * 60_000,
                        lastActiveAt = now - 10 * 60_000,
                        finishedAt = now - 5 * 60_000
                    )
                ),
                entries = listOf(done),
                stages = listOf(stage(done.id)),
                dayActions = listOf(
                    DayActionEntity(date = today, templateId = "t1", actionId = "a1", position = 0, targetSets = 3)
                ),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )
    }

    @Test
    fun freeWorkoutIdleTimeoutAndPreviousDaysCountAsCompleted() {
        val free = entry("e1")
        assertTrue(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(
                    DayEntity(
                        today,
                        startedAt = now - 40 * 60_000,
                        lastActiveAt = now - 20 * 60_000
                    )
                ),
                entries = listOf(free),
                stages = listOf(stage(free.id)),
                dayActions = emptyList(),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )

        val yesterday = "2026-12-23"
        val oldEntry = entry("e2", date = yesterday)
        assertTrue(
            FirstWorkoutGuide.hasCompletedWorkout(
                days = listOf(
                    DayEntity(
                        yesterday,
                        startedAt = now - 24 * 3600_000L - 30 * 60_000,
                        lastActiveAt = now - 24 * 3600_000L
                    )
                ),
                entries = listOf(oldEntry),
                stages = listOf(stage(oldEntry.id)),
                dayActions = emptyList(),
                idleMinutes = 15,
                now = now,
                zone = zone
            )
        )
    }
}