package com.fitnote.app.ui.components

import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DampedSpringTest {
    private val defaultSpec = DampedSpringSpec(durationSeconds = 0.5f, bounce = 0.16f)

    @Test
    fun durationAndBounceMapToOmegaAndZeta() {
        assertEquals(2.0 * PI / 0.5, defaultSpec.omega.toDouble(), 1e-3)
        assertEquals(0.84f, defaultSpec.zeta, 1e-6f)
        assertEquals(defaultSpec.omega * defaultSpec.omega, defaultSpec.stiffness, 1e-3f)
    }

    @Test
    fun peakOvershootPerVelocityMatchesClosedForm() {
        // ω≈12.566、ζ=0.84 时，从静止以单位速度出发的峰值越界约为 0.0327。
        assertEquals(0.0327f, defaultSpec.peakOvershootPerVelocity(), 2e-4f)
    }

    @Test
    fun integrationPeakMatchesAnalyticOvershoot() {
        val launchVelocity = 2000f
        val expectedPeak = launchVelocity * defaultSpec.peakOvershootPerVelocity()
        var position = 0f
        var velocity = launchVelocity
        var maxPosition = 0f
        repeat(120) {
            val step = integrateDampedSpring(position, velocity, 0f, 1f / 120f, defaultSpec)
            position = step.position
            velocity = step.velocity
            if (position > maxPosition) maxPosition = position
        }
        assertEquals(expectedPeak, maxPosition, expectedPeak * 0.03f)
        // 1 秒后（感知时长 0.5s 的两倍）应基本停稳。
        assertTrue("1s 后位置应收敛，实际 $position", abs(position) < 0.05f)
        assertTrue("1s 后速度应收敛，实际 $velocity", abs(velocity) < 1f)
    }

    @Test
    fun largeDeltaTimeIsSubSteppedAndStable() {
        // 0.2s 的单帧被拆成子步后结果仍有限、量级合理，不会因显式欧拉步长过大而发散。
        val step = integrateDampedSpring(0f, 3000f, 0f, 0.2f, defaultSpec)
        assertTrue(step.position.isFinite() && step.velocity.isFinite())
        assertTrue("0.2s 后位置不应发散，实际 ${step.position}", abs(step.position) < 200f)
        assertTrue("0.2s 后速度不应发散，实际 ${step.velocity}", abs(step.velocity) < 3000f)
    }

    @Test
    fun criticallyDampedSpringDoesNotOscillate() {
        val critical = DampedSpringSpec(durationSeconds = 0.5f, bounce = 0f)
        var position = 0f
        var velocity = 1000f
        var minPosition = 0f
        repeat(240) {
            val step = integrateDampedSpring(position, velocity, 0f, 1f / 240f, critical)
            position = step.position
            velocity = step.velocity
            if (position < minPosition) minPosition = position
        }
        assertTrue("临界阻尼不应反向越过目标，实际最小位置 $minPosition", minPosition > -0.1f)
        assertTrue("2s 后应回到目标附近，实际 $position", abs(position) < 1f)
    }
}