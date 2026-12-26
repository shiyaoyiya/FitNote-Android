package com.fitnote.app.ui.components

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import kotlin.math.abs

/** 越界上限：32dp（与设计定稿一致），峰值越界不会超过这个距离。 */
internal val DefaultMaxOverscrollPx: Dp = 32.dp

/** 拖到边界继续拖时的阻力系数：初始位移 ≈ 手指位移 × 0.65，随后指数饱和逼近上限。 */
internal const val DEFAULT_RUBBER_BAND = 0.65f

/**
 * 竖向列表专用的越界回弹（替代系统 stretch）：
 *
 * - 拖到边界后继续拖（#62）：产生带阻力的位移——指数饱和、初始阻力约 0.65，峰值不超过上限（32dp）；
 * - 反手拖动：越界位移 1:1 收回，吃完后剩余 delta 无缝交还给列表正常滚动；
 * - 松手：按阻尼弹簧弹回边界；
 * - 甩动滑行：先交给列表原生 decay 滑行；只有撞到内容边界、decay 返回剩余速度时，才以该速度启动
 *   阻尼弹簧，让内容越出边界 32dp 再拉回（保留「甩到边撞出再回弹」两段式）；
 * - 越界期间继续往外拖仍按阻力增长到上限，往外甩带着速度回边界；
 * - 内嵌滚动隔离：子列表在边界产生的越界位移会把剩余手指位移消费掉，不再透传给外层整页滚动；
 * - 回弹被按下打断：冻结在当前位置（速度清零），手指朝内容方向拖时先 1:1 抵消越界偏移，
 *   归零后无缝接回正常滚动；偏移还没归零就松手时按原逻辑把速度交回列表或继续弹回。
 *
 * 符号约定：`applyToScroll` 的 `delta` 和 `applyToFling` 的 `velocity` 都是**手指方向**（向下为正），
 * 而本效果的 `overscrollPx` 是**滚动位移方向**（正值 = 向列表末尾越界 = 内容上移），两者差一个负号。
 *
 * 弹簧参数用 duration / bounce（默认 0.5s / 0.16 ⇒ ω ≈ 12.566、ζ = 0.84），积分用半隐式欧拉 + 子步。
 * 只作用于纵向滚动：x 轴 delta 原样透传，位移也只做竖向平移。
 */
@Stable
class SpringOverscrollEffect internal constructor(
    private val scope: CoroutineScope,
    private val maxOverscrollPx: Float,
    durationSeconds: Float,
    bounce: Float,
) : OverscrollEffect {

    private val spec = DampedSpringSpec(durationSeconds, bounce)
    private val maxLaunchVelocityPxPerSec: Float =
        if (maxOverscrollPx <= 0f) 0f
        else maxOverscrollPx / spec.peakOvershootPerVelocity().coerceAtLeast(1e-5f)

    /** 有符号越界位移（滚动方向，px）：正值表示向列表末尾越界（内容上移），负值表示向开头越界（内容下移）。 */
    private var overscrollPx by mutableFloatStateOf(0f)
    private var springVelocity = 0f
    private var springJob: Job? = null

    /** 松手后正在"收回越界并把速度交还列表"的协程；回弹途中再次按下时取消它。 */
    private var handoffJob: Job? = null

    internal val visualOffsetPx: Float
        get() = overscrollPx

    override val isInProgress: Boolean
        get() = overscrollPx != 0f || springJob?.isActive == true || handoffJob?.isActive == true

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        val current = overscrollPx
        if (current == 0f) {
            // 先让列表自己滚：拖到边界时列表消费不完的剩余手指位移（只有用户拖动，不含甩动 decay）
            // 进入阻力越界；这部分位移被本效果消费掉，因此内嵌小列表滚到头时不会再拽动外层页面。
            val consumed = performScroll(delta)
            val leftoverY = delta.y - consumed.y
            if (source == NestedScrollSource.UserInput && abs(leftoverY) > 0.5f) {
                val next = rubberBandStep(
                    currentOffset = 0f,
                    delta = -leftoverY, // 手指方向 → 滚动位移方向
                    maxOverscrollPx = maxOverscrollPx,
                )
                if (next != 0f) {
                    springVelocity = 0f
                    overscrollPx = next
                    return Offset(consumed.x, delta.y)
                }
            }
            return consumed
        }
        // 越界位移还没归零（拖动中 / 回弹被按下冻结）：反手 1:1 收回，往外拖按阻力继续增长到上限。
        val scrollDelta = -delta.y
        val resolution = resolveOverscrollDrag(current, scrollDelta, maxOverscrollPx)
        overscrollPx = resolution.nextOffset
        springVelocity = 0f
        val listDelta = if (resolution.listScrollDelta == 0f) {
            Offset.Zero
        } else {
            performScroll(Offset(delta.x, -resolution.listScrollDelta))
        }
        // 返回值同样是手指方向：抵消越界所消费的手指位移 = -consumedByOffsetScroll。
        return Offset(listDelta.x, listDelta.y - resolution.consumedByOffsetScroll)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        if (overscrollPx == 0f) {
            val consumed = performFling(velocity)
            val leftoverY = velocity.y - consumed.y
            if (abs(leftoverY) > FLING_LEFTOVER_THRESHOLD_PX_PER_SEC) {
                // 撞到边界：手指向下甩（leftoverY > 0）撞到开头边界，应产生负向越界（内容下移）。
                launchSpring(-leftoverY)
            }
            return
        }
        // 松手时越界偏移还没归零（回弹途中被按下、拖了一下或甩了一下）。
        springJob?.cancel()
        val scrollVelocity = -velocity.y // 正值 = 朝列表末尾（内容上移），与 overscrollPx 同号约定
        val isTowardContent = overscrollPx * scrollVelocity < 0f
        if (isTowardContent && abs(scrollVelocity) > FLING_LEFTOVER_THRESHOLD_PX_PER_SEC) {
            // 手指朝内容方向挥：先把剩下的越界收回边界，再把穿过边界时的速度交回列表继续滑行，
            // 否则会拿手指速度反向再弹一次、列表还滑不动。
            val job = coroutineContext[Job]
            handoffJob = job
            val handedVelocity = try {
                unwindOverscrollTowardBoundary(scrollVelocity)
            } catch (cancelled: CancellationException) {
                return
            } finally {
                if (handoffJob === job) handoffJob = null
            }
            if (abs(handedVelocity) > FLING_LEFTOVER_THRESHOLD_PX_PER_SEC) {
                // performFling 的 velocity 是手指方向：朝列表末尾滚 = 手指向上 = 负值。
                performFling(Velocity(x = velocity.x, y = -handedVelocity))
            }
        } else {
            // 往外甩 / 原地松手：让同一颗弹簧带着当前偏移和手指速度回边界。
            performFling(Velocity.Zero)
            launchSpring(scrollVelocity)
        }
    }

    /** 回弹途中手指按下：取消弹簧/交还流程并冻结在当前偏移，速度清零。 */
    internal fun onPointerPressed() {
        if (springJob?.isActive == true) {
            springJob?.cancel()
        }
        if (handoffJob?.isActive == true) {
            handoffJob?.cancel()
        }
        springVelocity = 0f
    }

    /** 抬手：如果这次只是点按/长按、没有触发拖动 fling，就从冻结位置用 0 速度继续回弹；拖动松手由 applyToFling 接管。 */
    internal fun onPointerReleased() {
        if (overscrollPx != 0f) {
            launchSpring(0f)
        }
    }

    /** 从当前位置带初速度朝 0 积分回弹；速度被消耗完就停稳。 */
    private fun launchSpring(initialVelocityPxPerSec: Float) {
        springJob?.cancel()
        val startPosition = overscrollPx
        val startVelocity = initialVelocityPxPerSec.coerceIn(-maxLaunchVelocityPxPerSec, maxLaunchVelocityPxPerSec)
        if (startPosition == 0f && abs(startVelocity) < FLING_LEFTOVER_THRESHOLD_PX_PER_SEC) {
            springVelocity = 0f
            return
        }
        springVelocity = startVelocity
        springJob = scope.launch {
            var lastFrameNanos = withFrameNanos { it }
            while (isActive) {
                val nowNanos = withFrameNanos { it }
                val dtSeconds = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_SECONDS)
                lastFrameNanos = nowNanos
                if (dtSeconds <= 0f) continue

                val next = integrateDampedSpring(
                    position = overscrollPx,
                    velocity = springVelocity,
                    target = 0f,
                    dtSeconds = dtSeconds,
                    spec = spec,
                )
                var nextPosition = next.position
                var nextVelocity = next.velocity
                // 兜底夹紧：正常入口已按峰值封顶；只有"打断后带着速度再甩出去"等边界情况可能超限。
                if (nextPosition > maxOverscrollPx) {
                    nextPosition = maxOverscrollPx
                    if (nextVelocity > 0f) nextVelocity = 0f
                } else if (nextPosition < -maxOverscrollPx) {
                    nextPosition = -maxOverscrollPx
                    if (nextVelocity < 0f) nextVelocity = 0f
                }
                overscrollPx = nextPosition
                springVelocity = nextVelocity

                if (abs(nextPosition) < STOP_POSITION_PX && abs(nextVelocity) < STOP_VELOCITY_PX_PER_SEC) {
                    overscrollPx = 0f
                    springVelocity = 0f
                    break
                }
            }
        }
    }

    /**
     * 朝内容方向松手时使用：从当前越界位置带手指速度积分，穿过 0 的那一刻把残留速度返回给调用方
     * （用于交给列表继续 fling）；如果提前停稳则返回 0。整个积分跑在调用方协程里，按下时会随
     * [handoffJob] 一起取消。
     */
    private suspend fun unwindOverscrollTowardBoundary(initialVelocityPxPerSec: Float): Float {
        val startPosition = overscrollPx
        if (startPosition == 0f) return 0f
        springVelocity = initialVelocityPxPerSec
        var lastFrameNanos = withFrameNanos { it }
        while (coroutineContext.isActive) {
            val nowNanos = withFrameNanos { it }
            val dtSeconds = ((nowNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, MAX_FRAME_SECONDS)
            lastFrameNanos = nowNanos
            if (dtSeconds <= 0f) continue

            val previous = overscrollPx
            val next = integrateDampedSpring(
                position = previous,
                velocity = springVelocity,
                target = 0f,
                dtSeconds = dtSeconds,
                spec = spec,
            )
            val crossedBoundary = (previous < 0f && next.position >= 0f) || (previous > 0f && next.position <= 0f)
            if (crossedBoundary) {
                overscrollPx = 0f
                val handedVelocity = next.velocity
                springVelocity = 0f
                return handedVelocity
            }
            overscrollPx = next.position
            springVelocity = next.velocity
            if (abs(next.position) < STOP_POSITION_PX && abs(next.velocity) < STOP_VELOCITY_PX_PER_SEC) {
                overscrollPx = 0f
                springVelocity = 0f
                return 0f
            }
        }
        return 0f
    }

    override val node: DelegatableNode = SpringOverscrollNode(this)

    private companion object {
        const val FLING_LEFTOVER_THRESHOLD_PX_PER_SEC = 30f
        const val MAX_FRAME_SECONDS = 0.05f
        const val STOP_POSITION_PX = 0.5f
        const val STOP_VELOCITY_PX_PER_SEC = 12f
    }
}

/** [resolveOverscrollDrag] 的结果；两个消费量都在滚动位移方向（正值 = 向列表末尾）。 */
internal data class OverscrollDragResolution(
    val nextOffset: Float,
    val consumedByOffsetScroll: Float,
    val listScrollDelta: Float,
)

/**
 * 阻力越界一步：把一次「往外拖」的滚动位移 [delta]（正值 = 朝列表末尾 = 内容上移）
 * 叠加到当前越界位移上。位移按指数饱和逼近 [maxOverscrollPx]：
 *   new = max - (max - |current|) × e^(−rubberBand × |delta| / max)
 * 初始阻力 ≈ [rubberBand]（0.65），拖得越多阻力越大，永远不超过上限。
 * 反手（delta 与 current 反号）不在这里处理，由 [resolveOverscrollDrag] 做 1:1 抵消。
 */
internal fun rubberBandStep(
    currentOffset: Float,
    delta: Float,
    maxOverscrollPx: Float,
    rubberBand: Float = DEFAULT_RUBBER_BAND,
): Float {
    if (maxOverscrollPx <= 0f || delta == 0f) {
        return if (maxOverscrollPx <= 0f) 0f else currentOffset.coerceIn(-maxOverscrollPx, maxOverscrollPx)
    }
    if (currentOffset != 0f && currentOffset * delta < 0f) return currentOffset
    val sign = if (delta > 0f) 1f else -1f
    val magnitude = abs(currentOffset).coerceAtMost(maxOverscrollPx)
    val headroom = (maxOverscrollPx - magnitude).coerceAtLeast(0f)
    val scaled = rubberBand * abs(delta) / maxOverscrollPx
    val increment = headroom * (1f - kotlin.math.exp(-scaled))
    return ((magnitude + increment).coerceAtMost(maxOverscrollPx) * sign)
}

/**
 * 在越界偏移还没归零时，把一次拖动 delta（滚动位移方向）分配给"抵消越界"和"正常滚动列表"。
 * - 朝内容方向拖（与当前偏移反号）：1:1 抵消，越界归零后剩余 delta 无缝交还列表；
 * - 往外拖（与当前偏移同号）：按 [rubberBandStep] 的阻力继续增长，最多到 [maxOverscrollPx]。
 */
internal fun resolveOverscrollDrag(
    currentOffset: Float,
    scrollDelta: Float,
    maxOverscrollPx: Float,
    rubberBand: Float = DEFAULT_RUBBER_BAND,
): OverscrollDragResolution {
    if (currentOffset == 0f) {
        return OverscrollDragResolution(nextOffset = 0f, consumedByOffsetScroll = 0f, listScrollDelta = scrollDelta)
    }
    return if (currentOffset * scrollDelta < 0f) {
        val updated = currentOffset + scrollDelta
        if (updated * currentOffset <= 0f) {
            // 本次 delta 把越界偏移吃完，剩下的 delta 无缝交还给列表滚动。
            val consumed = -currentOffset
            OverscrollDragResolution(nextOffset = 0f, consumedByOffsetScroll = consumed, listScrollDelta = scrollDelta - consumed)
        } else {
            OverscrollDragResolution(nextOffset = updated, consumedByOffsetScroll = scrollDelta, listScrollDelta = 0f)
        }
    } else {
        // 越界期间继续往外拖：按阻力继续增长到上限，手指位移全部记为已消费。
        val next = if (scrollDelta == 0f) currentOffset else rubberBandStep(currentOffset, scrollDelta, maxOverscrollPx, rubberBand)
        OverscrollDragResolution(nextOffset = next, consumedByOffsetScroll = scrollDelta, listScrollDelta = 0f)
    }
}

private class SpringOverscrollNode(
    private val effect: SpringOverscrollEffect,
) : DelegatingNode(), DrawModifierNode {

    // 只用来感知按下/抬手：不消费事件，点击、长按、拖动都照常传给列表和卡片。
    private val pointerInputNode = SuspendingPointerInputModifierNode {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            effect.onPointerPressed()
            var stillPressed = true
            while (stillPressed) {
                val event = awaitPointerEvent()
                stillPressed = event.changes.any { it.pressed }
            }
            effect.onPointerReleased()
        }
    }

    init {
        delegate(pointerInputNode)
    }

    override fun ContentDrawScope.draw() {
        val offsetPx = effect.visualOffsetPx
        if (offsetPx != 0f) {
            // 越界方向与内容滚动方向相反：正偏移 = 向列表末尾越界 = 内容上移。
            val contentDrawScope = this
            translate(top = -offsetPx) {
                contentDrawScope.drawContent()
            }
        } else {
            drawContent()
        }
    }
}

/**
 * 创建并记住竖向列表用的弹簧越界效果。传给 `LazyColumn(overscrollEffect = ...)` 后系统 stretch 会被替换，
 * 不需要额外关闭。
 */
@Composable
fun rememberSpringVerticalOverscrollEffect(
    maxOverscroll: Dp = DefaultMaxOverscrollPx,
    durationSeconds: Float = DampedSpringSpec.DEFAULT_DURATION_SECONDS,
    bounce: Float = DampedSpringSpec.DEFAULT_BOUNCE,
): SpringOverscrollEffect {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val densityValue = density.density
    return remember(scope, densityValue, maxOverscroll, durationSeconds, bounce) {
        SpringOverscrollEffect(
            scope = scope,
            maxOverscrollPx = with(density) { maxOverscroll.toPx() },
            durationSeconds = durationSeconds,
            bounce = bounce,
        )
    }
}