package com.fitnote.app.ui.components

import kotlin.math.E
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 阻尼弹簧参数（对外只暴露更容易理解的 duration / bounce）：
 * - duration：感知持续时间（秒），ω = 2π / duration，越小越紧致；
 * - bounce：弹性（建议 0～0.9），ζ = 1 - bounce；0 为临界阻尼，越大越过目标越多、振荡越久。
 *
 * 等价于运动方程 x'' + 2ζω·x' + ω²·(x - target) = 0（质量归一化为 1）。
 * 默认 duration = 0.5、bounce = 0.16 ⇒ ω ≈ 12.566、ζ = 0.84；与 Compose spring(stiffness, dampingRatio)
 * 对应时 stiffness = ω² ≈ 157.9、dampingRatio = ζ = 0.84。
 */
internal data class DampedSpringSpec(
    val durationSeconds: Float = DEFAULT_DURATION_SECONDS,
    val bounce: Float = DEFAULT_BOUNCE,
) {
    init {
        require(durationSeconds > 0f) { "durationSeconds 必须大于 0" }
        require(bounce >= 0f && bounce < 1f) { "bounce 必须在 [0, 1) 内" }
    }

    val omega: Float = (2.0 * PI / durationSeconds).toFloat()
    val zeta: Float = 1f - bounce
    val stiffness: Float = omega * omega
    val dampingCoefficient: Float = 2f * zeta * omega

    companion object {
        const val DEFAULT_DURATION_SECONDS = 0.5f
        const val DEFAULT_BOUNCE = 0.16f
    }
}

internal data class SpringStep(val position: Float, val velocity: Float)

/**
 * 从静止位置（target）以初速度 1 出发时，弹簧越过 target 的单边最大距离。
 * 用来把"最大越界 32dp"反推成"入口速度封顶"：vMax = maxOverscroll / peakOvershootPerVelocity。
 */
internal fun DampedSpringSpec.peakOvershootPerVelocity(): Float {
    val z = zeta.toDouble()
    val w = omega.toDouble()
    return when {
        z < 1.0 - 1e-4 -> {
            val wd = w * sqrt(1.0 - z * z)
            val tPeak = atan(wd / (z * w)) / wd
            (exp(-z * w * tPeak) * sin(wd * tPeak) / wd).toFloat()
        }
        z > 1.0 + 1e-4 -> {
            val lambda = w * sqrt(z * z - 1.0)
            val r1 = -z * w + lambda
            val r2 = -z * w - lambda
            val tPeak = ln(r2 / r1) / (r1 - r2)
            ((exp(r1 * tPeak) - exp(r2 * tPeak)) / (2.0 * lambda)).toFloat()
        }
        else -> (1.0 / (w * E)).toFloat()
    }
}

/**
 * 半隐式欧拉推进一帧：
 *   acceleration = -2ζω·v - ω²·(p - target)
 *   v += acceleration · h
 *   p += v · h
 * 先更新速度再用新速度更新位置（半隐式），帧时长较大时拆成不超过 [maxSubStepSeconds] 的子步，
 * 避免大 deltaTime 下发散或越界值抖动。
 */
internal fun integrateDampedSpring(
    position: Float,
    velocity: Float,
    target: Float,
    dtSeconds: Float,
    spec: DampedSpringSpec,
    maxSubStepSeconds: Float = MAX_SUB_STEP_SECONDS,
): SpringStep {
    var p = position
    var v = velocity
    var remaining = max(dtSeconds, 0f)
    val k = spec.stiffness
    val c = spec.dampingCoefficient
    val maxSubStep = maxSubStepSeconds.coerceAtLeast(1e-4f)
    while (remaining > 1e-6f) {
        val h = min(remaining, maxSubStep)
        val acceleration = -c * v - k * (p - target)
        v += acceleration * h
        p += v * h
        remaining -= h
    }
    return SpringStep(p, v)
}

// 半隐式欧拉是一阶方法：子步取 1ms 时，默认参数（ω≈12.57、ζ=0.84）积分峰值与解析解误差 < 2%，
// 撞边速度封顶后实际越界仍贴近 32dp 上限；每帧最多约 17 个子步，开销可忽略。
internal const val MAX_SUB_STEP_SECONDS = 1f / 1000f