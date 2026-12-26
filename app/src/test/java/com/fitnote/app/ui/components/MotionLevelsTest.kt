package com.fitnote.app.ui.components

import kotlin.math.PI
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * #56 动效档位统一：8 档弹簧的换算口径（response/damping → stiffness / 阻尼比 / 阈值）
 * 与「所有档位都走同一张表」的守卫。
 */
class MotionLevelsTest {

    @Test
    fun levelsAreExactlyTheEightUnifiedTiers() {
        assertEquals(
            listOf("Page", "Present", "Control", "Settle", "QuickSettle", "Bounce", "PressDown", "PressRelease"),
            Motion.levels.map { it.name }
        )
    }

    @Test
    fun stiffnessIsDerivedFromResponsePeriod() {
        Motion.levels.forEach { level ->
            val expected = (2.0 * PI / level.responseSeconds).let { (it * it).toFloat() }
            assertEquals("${level.name} stiffness", expected, level.stiffness, 1e-2f)
        }
    }

    @Test
    fun eachLevelMatchesTheDocumentedResponseAndDamping() {
        // 参考库 mochi-compose 的口径：response（秒）+ damping（阻尼比）。
        fun check(level: MotionSpringLevel, response: Float, damping: Float) {
            assertEquals(level.name + " response", response, level.responseSeconds, 1e-6f)
            assertEquals(level.name + " damping", damping, level.dampingRatio, 1e-6f)
            assertEquals(level.name + " threshold", 0.0005f, level.visibilityThreshold, 1e-9f)
        }
        check(Motion.Page, 0.42f, 1f)
        check(Motion.Present, 0.42f, 0.86f)
        check(Motion.Control, 0.34f, 0.86f)
        check(Motion.Settle, 0.28f, 1f)
        check(Motion.QuickSettle, 0.16f, 1f)
        check(Motion.Bounce, 0.34f, 0.55f)
        check(Motion.PressDown, 0.22f, 0.62f)
        check(Motion.PressRelease, 0.38f, 0.62f)
    }

    @Test
    fun pressDownIsFasterThanPressReleaseAndBounceOvershootsMoreThanSettle() {
        assertTrue(Motion.PressDown.stiffness > Motion.PressRelease.stiffness)
        assertTrue(Motion.QuickSettle.stiffness > Motion.Settle.stiffness)
        assertTrue(Motion.Bounce.dampingRatio < Motion.Settle.dampingRatio)
    }

    @Test
    fun documentedStiffnessValuesMatchComposeSpringScale() {
        // 与参考换算一致：Page ≈ 223.9、Present ≈ 223.9、Control ≈ 341.5、Settle ≈ 503.4、
        // QuickSettle ≈ 1542.1、Bounce ≈ 341.5、PressDown ≈ 815.7、PressRelease ≈ 273.3。
        assertEquals(2.0 * PI / 0.42 * (2.0 * PI / 0.42), Motion.Page.stiffness.toDouble(), 0.1)
        assertEquals(503.4f, Motion.Settle.stiffness, 0.2f)
        assertEquals(1542.1f, Motion.QuickSettle.stiffness, 0.5f)
        assertEquals(815.7f, Motion.PressDown.stiffness, 0.3f)
        assertEquals(273.3f, Motion.PressRelease.stiffness, 0.2f)
    }

    @Test
    fun overshootPercentMatchesFormulaForEachLevel() {
        fun overshoot(level: MotionSpringLevel): Float {
            val z = level.dampingRatio
            if (z >= 1f) return 0f
            return kotlin.math.exp((-z * PI) / sqrt(1f - z * z)).toFloat()
        }
        assertEquals(0f, overshoot(Motion.Settle), 1e-6f)
        assertEquals(0.084f, overshoot(Motion.PressRelease), 0.002f)
        assertEquals(0.126f, overshoot(Motion.Bounce), 0.002f)
    }

    @Test
    fun legacySpringHelpersAliasTheUnifiedLevels() {
        // 旧调用点（springBouncy / springSnappy / springSharedElement）不删除，统一落到新档位。
        val bouncy = Motion.springBouncy()
        val snappy = Motion.springSnappy()
        val shared = Motion.springSharedElement()
        assertEquals(Motion.Bounce.stiffness, bouncy.stiffness, 1e-3f)
        assertEquals(Motion.Bounce.dampingRatio, bouncy.dampingRatio, 1e-6f)
        assertEquals(Motion.QuickSettle.stiffness, snappy.stiffness, 1e-3f)
        assertEquals(Motion.Settle.stiffness, shared.stiffness, 1e-3f)
    }
}