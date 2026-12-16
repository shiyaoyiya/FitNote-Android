package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.withTransaction
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceGlobalStrengthTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun recordsShowIndependentAchievementsOpenTheirDaysAndRecalculateAfterRenamesAndEdits() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val actionId = "a:global-strength-device"
        val action = ActionEntity(actionId, "力量设备卧推", bodyweightMode = "EXTERNAL")
        val heavyEntry = EntryEntity(
            "strength-heavy", "2026-12-01", templateId = "strength-template-heavy",
            actionId = actionId, position = 0, type = "NORMAL"
        )
        val highRepEntry = EntryEntity(
            "strength-high-reps", "2026-12-03", templateId = "strength-template-high",
            actionId = actionId, position = 0, type = "NORMAL"
        )

        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.putAction(action)
                dao.putEntries(listOf(heavyEntry, highRepEntry))
                dao.putStages(
                    listOf(
                        StageEntity("strength-heavy-stage", heavyEntry.id, 0, reps = 1, weightKg = 100.0),
                        StageEntity("strength-high-reps-stage", highRepEntry.id, 0, reps = 15, weightKg = 80.0)
                    )
                )
                dao.putDayTemplates(
                    listOf(
                        DayTemplateEntity("strength-template-heavy", heavyEntry.date, "力量验收日 A", "#336699"),
                        DayTemplateEntity("strength-template-high", highRepEntry.date, "力量验收日 B", "#663399")
                    )
                )
            }
        }
        compose.onNode(hasText("统计") and hasClickAction()).performClick()
        compose.onNodeWithText("力量与 PR").performClick()
        waitForTag("strength-record-$actionId")

        compose.onNodeWithTag("strength-action-name-$actionId").assertTextEquals("力量设备卧推")
        compose.onNodeWithTag("strength-one-rm-source-$actionId")
            .assertTextEquals("估算依据 80 kg × 15 次 · 2026-12-03")
        compose.onNodeWithTag("strength-best-weight-$actionId")
            .assertTextEquals("历史最佳重量 100 kg × 1 次")
        compose.onNodeWithTag("strength-best-weight-date-$actionId")
            .assertTextEquals("最佳重量日期 2026-12-01")

        compose.onNodeWithTag("strength-open-one-rm-$actionId").performClick()
        waitForText("力量验收日 B")
        Espresso.pressBack()
        waitForText("力量与 PR")
        compose.onNodeWithText("力量与 PR").performClick()
        waitForTag("strength-open-best-weight-$actionId")
        compose.onNodeWithTag("strength-open-best-weight-$actionId").performClick()
        waitForText("力量验收日 A")
        Espresso.pressBack()
        waitForText("力量与 PR")
        compose.onNodeWithText("力量与 PR").performClick()
        waitForTag("strength-record-$actionId")

        runBlocking {
            dao.putAction(action.copy(name = "力量设备改名卧推", deletedAt = 99L))
        }
        waitForText("strength-action-name-$actionId", "力量设备改名卧推")
        compose.onNodeWithTag("strength-one-rm-source-$actionId")
            .assertTextEquals("估算依据 80 kg × 15 次 · 2026-12-03")

        runBlocking {
            dao.putStages(
                listOf(StageEntity("strength-high-reps-stage", highRepEntry.id, 0, reps = 15, weightKg = 60.0))
            )
        }
        waitForText("strength-one-rm-source-$actionId", "估算依据 100 kg × 1 次 · 2026-12-01")

        runBlocking {
            db.withTransaction {
                listOf(heavyEntry, highRepEntry).forEach { entry ->
                    dao.deleteStagesForEntry(entry.id)
                    dao.deleteEntry(entry.id)
                }
            }
        }
        waitForTag("strength-empty")
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess) return
            check(System.currentTimeMillis() < deadline) { "等待节点 $tag 超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForText(tag: String, expected: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            val matches = runCatching {
                compose.onNodeWithTag(tag).assertTextEquals(expected)
                true
            }.getOrDefault(false)
            if (matches) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 更新为 $expected 超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForText(text: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onNodeWithText(text).fetchSemanticsNode() }.isSuccess) return
            check(System.currentTimeMillis() < deadline) { "等待文本 $text 超时" }
            Thread.sleep(80)
        }
    }
}
