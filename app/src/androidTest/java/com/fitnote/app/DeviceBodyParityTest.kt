package com.fitnote.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.WeightRecordEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceBodyParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val today: LocalDate = LocalDate.now()

    @Before
    fun clearAndOpenProfile() {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking {
            db.withTransaction {
                dao.clearProfile()
                dao.clearWeights()
            }
        }
        settle()
        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        settle()
    }

    @Test
    fun profileRecalculatesLiveValidatesAndPersistsOriginalInputs() {
        compose.onNodeWithTag("body-birth").performScrollTo().performTextInput("1990-01")
        compose.onNodeWithTag("body-height").performScrollTo().performTextInput("175")
        compose.onNodeWithTag("body-weight").performScrollTo().performTextInput("70")
        compose.onNodeWithTag("body-factor-option-1.725").performScrollTo().performClick()
        settle()

        compose.onNodeWithTag("body-metrics")
            .assertTextContains("BMR 1618.8 kcal/天 · TDEE 2792 kcal/天")
        compose.onNodeWithTag("body-factor-option-1.725").assertIsDisplayed()
            .assertTextContains("高强度 · 1.725", substring = true)

        compose.onNodeWithTag("body-factor").performScrollTo().performTextClearance()
        compose.onNodeWithTag("body-factor").performTextInput("2.0")
        settle()
        compose.onNodeWithTag("body-factor-custom").performScrollTo()
            .assertTextEquals("自定义活动系数 2，允许范围为 1.0-2.5。")
        compose.onNodeWithTag("body-metrics")
            .assertTextEquals("BMR 1618.8 kcal/天 · TDEE 3238 kcal/天")

        compose.onNodeWithTag("body-save-profile").performScrollTo().performClick()
        waitFor { runBlocking { dao.profile()?.activityFactor == 2.0 } }
        assertEquals("male", runBlocking { dao.profile()?.gender })
        assertEquals("1990-01", runBlocking { dao.profile()?.birthYearMonth })
        assertEquals(175.0, runBlocking { dao.profile()?.heightCm ?: 0.0 }, 0.0)
        assertEquals(70.0, runBlocking { dao.profile()?.weightKg ?: 0.0 }, 0.0)
        assertEquals(70.0, runBlocking { dao.weights().single().weightKg }, 0.0)

        val stored = runBlocking { dao.profile() }
        compose.onNodeWithTag("body-profile-toggle").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("body-weight").performScrollTo().performTextReplacement("5")
        compose.onNodeWithTag("body-save-profile").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("body-profile-error").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("body-profile-error").assertTextContains("体重需在 20-300 kg 之间")
        assertEquals(stored, runBlocking { dao.profile() })
    }

    @Test
    fun weightRangeCrosshairAndTwoWeekSummaryUseRealRecords() {
        val records = listOf(
            weight(0, 70.0),
            weight(6, 72.0),
            weight(7, 74.0),
            weight(13, 76.0)
        )
        seed(records)
        reopenProfile()

        compose.onNodeWithTag("body-seven-day-average").performScrollTo()
            .assertTextEquals("71.00 kg · 样本不足（2 天）")
        compose.onNodeWithTag("body-seven-day-change")
            .assertTextEquals("-4.00 kg")

        val left = with(compose.density) { 22.dp.toPx() }
        val right = with(compose.density) { 22.dp.toPx() }
        compose.onNodeWithTag("body-weight-chart").performScrollTo().performTouchInput {
            down(Offset(left, center.y))
            up()
        }
        settle()
        compose.onNodeWithTag("body-weight-readout").assertTextEquals(
            "${today.minusDays(13)} · 76 kg"
        )

        compose.onNodeWithTag("body-weight-chart").performTouchInput {
            down(Offset(width - right, center.y))
            up()
        }
        settle()
        compose.onNodeWithTag("body-weight-readout").assertTextEquals(
            "$today · 70 kg"
        )
    }

    @Test
    fun narrowRangeShowsExplicitEmptyStateAndSameDayWeightOverwrites() {
        seed(listOf(weight(200, 68.0)))
        reopenProfile()

        compose.onNodeWithTag("body-weight-range-ONE_MONTH").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("body-weight-empty").performScrollTo()
            .assertTextEquals("1月范围内暂无记录")

        compose.onNodeWithTag("body-weight-value").performScrollTo().performTextInput("69.5")
        compose.onNodeWithTag("body-record-weight").performClick()
        waitFor { runBlocking { dao.weights().singleOrNull { it.date == today.toString() }?.weightKg == 69.5 } }

        compose.onNodeWithTag("body-weight-value").performScrollTo().performTextInput("69")
        compose.onNodeWithTag("body-record-weight").performClick()
        waitFor { runBlocking { dao.weights().singleOrNull { it.date == today.toString() }?.weightKg == 69.0 } }
        assertEquals(1, runBlocking { dao.weights().count { it.date == today.toString() } })
    }

    private fun reopenProfile() {
        settle()
        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        settle()
    }

    private fun seed(records: List<WeightRecordEntity>) = runBlocking {
        db.withTransaction {
            dao.clearWeights()
            dao.putWeights(records)
        }
    }

    private fun weight(daysAgo: Long, value: Double) =
        WeightRecordEntity(today.minusDays(daysAgo).toString(), value, 1)

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待真机身体数据状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
