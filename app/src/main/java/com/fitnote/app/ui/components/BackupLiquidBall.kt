package com.fitnote.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow as TextShadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 备份页的液态玻璃球。
 *
 * 球体折射仍交给 backdrop 的 lens；球里面是一套 64 列弹簧高度场水面：
 * 注水时按进水速度注入湍流和气泡，进度突跳 / 点击 / 失败排水都会真实晃荡并衰减。
 * 不注满（液面最高停在 93% 处），且无论真实进度多快，注水演出至少 1.5 秒。
 * 失败时水变红并排空，球底留一层红色残液。
 */

private const val WAVE_COLUMNS = 64
private const val MIN_FILL_SECONDS = 1.5f     // 演出下限：进度瞬间到 100% 也至少注满 1.5 秒
private const val RESIDUAL_LEVEL = 0.14f      // 失败后残留的红色液面
private const val FULL_LEVEL_Y = 1.93f        // 液面 y = -1 + 1.93 * level，满水停在 0.93，球顶留一口气
private const val TURBULENCE = 1.6f
private const val DAMPING = 0.3f
private const val WAVE_SPEED = 0.9f
private const val WALL_THICKNESS = 0.02f
private const val TEXT_TITLE_Y = -0.112f      // 相对球半径、y 轴向上
private const val TEXT_SUBTITLE_Y = 0.187f
private val TWO_PI = (2.0 * PI).toFloat()
private val BALL_SIZE = 232.dp
private val BlueGlow = Color(0xFF2F7BFF)
private val TitleFontSize = 34.sp
private val SubtitleFontSize = 18.sp

/**
 * 水色与高光强度按主题分开：
 * 浅色页面底色接近纯白，沿用深色主题那套深蓝水色会显得发黑发沉；
 * 深色页面底色接近纯黑，原来的高光/流光/辉光会显得过亮。
 */
private class BallPalette(
    val waterTop: Color,
    val waterMid: Color,
    val waterDeep: Color,
    val failTop: Color,
    val failMid: Color,
    val failDeep: Color,
    val backWaveAlpha: Float,
    val sheenAlpha: Float,
    val fresnelAlpha: Float,
    val windowAlpha: Float,
    val specularAlpha: Float,
    val rimFlowMin: Float,
    val rimFlowMax: Float,
    val dispersionRed: Float,
    val dispersionGreen: Float,
    val dispersionBlue: Float,
    val innerLineAlpha: Float,
    val outerLineAlpha: Float,
    val underwaterShadowAlpha: Float
)

private val DarkBallPalette = BallPalette(
    waterTop = Color(0xFF5E9EF6),
    waterMid = Color(0xFF2064E8),
    waterDeep = Color(0xFF0B2A94),
    failTop = Color(0xFFFF8073),
    failMid = Color(0xFFE5333D),
    failDeep = Color(0xFF7F0D1A),
    backWaveAlpha = 0.46f,
    sheenAlpha = 0.15f,
    fresnelAlpha = 0.30f,
    windowAlpha = 0.19f,
    specularAlpha = 0.64f,
    rimFlowMin = 0.03f,
    rimFlowMax = 0.24f,
    dispersionRed = 0.18f,
    dispersionGreen = 0.09f,
    dispersionBlue = 0.18f,
    innerLineAlpha = 0.14f,
    outerLineAlpha = 0.28f,
    underwaterShadowAlpha = 0f
)

private val LightBallPalette = BallPalette(
    waterTop = Color(0xFFA6D3FF),
    waterMid = Color(0xFF6FB2FC),
    waterDeep = Color(0xFF4A8FEA),
    failTop = Color(0xFFFF9A8C),
    failMid = Color(0xFFF0605F),
    failDeep = Color(0xFFB3262E),
    backWaveAlpha = 0.42f,
    sheenAlpha = 0.42f,
    fresnelAlpha = 0.12f,
    windowAlpha = 0.34f,
    specularAlpha = 0.78f,
    rimFlowMin = 0.05f,
    rimFlowMax = 0.34f,
    dispersionRed = 0.14f,
    dispersionGreen = 0.08f,
    dispersionBlue = 0.14f,
    innerLineAlpha = 0.30f,
    outerLineAlpha = 0.50f,
    underwaterShadowAlpha = 0.45f
)

private class BackupBallSim {
    val d = FloatArray(WAVE_COLUMNS)
    private val velocity = FloatArray(WAVE_COLUMNS)
    private val accel = FloatArray(WAVE_COLUMNS)
    val bubbles = ArrayList<Bubble>()

    var time = 0f
    var display = 0f       // 演出进度 0..1，上升速度封顶 1/1.5 每秒
    var level = 0f         // 液面弹簧，跟随 display
    var fail = 0f          // 0 蓝 -> 1 红
    var glint = 0f         // 0 表示未在扫光，否则为 0..1 的扫光位置
    var initialized = false
    private var levelVelocity = 0f
    private var glintClock = 0f

    class Bubble(var x: Float, var y: Float, val r: Float, val vy: Float, val phase: Float)

    fun snap(progress: Float, failed: Boolean) {
        val value = if (failed) RESIDUAL_LEVEL else progress.coerceIn(0f, 1f)
        display = value
        level = value
        fail = if (failed) 1f else 0f
        levelVelocity = 0f
        d.fill(0f)
        velocity.fill(0f)
        accel.fill(0f)
        bubbles.clear()
        initialized = true
    }

    fun isGlinting(): Boolean = glint > 0f

    fun startGlint() {
        glintClock = 0.0001f
        glint = 0.0001f
    }

    fun splash(amount: Float) {
        for (i in 0 until WAVE_COLUMNS) {
            val x = -1f + 2f * i / (WAVE_COLUMNS - 1)
            velocity[i] -= amount * exp(-(x * x) / 0.06f)
        }
        repeat(5) { spawnBubble(low = true) }
    }

    fun burst() {
        for (i in 0 until WAVE_COLUMNS) velocity[i] += (Random.nextFloat() - 0.5f) * 1.4f
    }

    fun step(dt: Float, target: Float, failed: Boolean) {
        time += dt
        display = if (target > display) min(target, display + dt / MIN_FILL_SECONDS) else target

        val stiffness = 34f
        val dampingFactor = 2f * sqrt(stiffness) * 0.9f
        levelVelocity += ((display - level) * stiffness - levelVelocity * dampingFactor) * dt
        level = (level + levelVelocity * dt).coerceIn(0f, 1.02f)

        fail += ((if (failed) 1f else 0f) - fail) * min(1f, dt * 6f)

        if (glint > 0f) {
            glintClock += dt / 0.9f
            glint = if (glintClock >= 1f) 0f else glintClock
        }

        val subSteps = 4
        val h = min(dt, 0.05f) / subSteps
        repeat(subSteps) { stepFluid(h) }
        stepBubbles(dt)
    }

    private fun stepFluid(h: Float) {
        val dx = 2f / (WAVE_COLUMNS - 1)
        val k = WAVE_SPEED * WAVE_SPEED / (dx * dx)
        val g = 9f
        for (i in 1 until WAVE_COLUMNS - 1) {
            accel[i] = k * (d[i - 1] - 2f * d[i] + d[i + 1]) - g * d[i]
        }
        accel[0] = k * (d[1] - d[0]) - g * d[0]
        accel[WAVE_COLUMNS - 1] = k * (d[WAVE_COLUMNS - 2] - d[WAVE_COLUMNS - 1]) - g * d[WAVE_COLUMNS - 1]

        val inflow = (max(0f, levelVelocity) / 0.25f).coerceIn(0f, 1.5f)
        val turb = TURBULENCE * inflow
        val t = time
        for (i in 0 until WAVE_COLUMNS) {
            val x = -1f + 2f * i / (WAVE_COLUMNS - 1)
            // 环境微动：让静止的水面也有呼吸感
            var force = 0.05f * (0.6f * sin(2.6f * x + t * 1.3f) + 0.4f * sin(5.2f * x - t * 1.7f))
            if (turb > 0.01f) {
                force += turb * 0.58f * (
                    0.45f * sin(1.7f * x + t * 1.9f) +
                        0.50f * sin(3.1f * x + t * 2.9f) +
                        0.32f * sin(6.3f * x - t * 3.7f + 1.3f) +
                        0.22f * sin(9.4f * x + t * 5.1f + 2.1f) +
                        0.12f * sin(15f * x - t * 6.3f)
                    )
                force += turb * 0.35f * (Random.nextFloat() - 0.5f)
            }
            velocity[i] += (accel[i] + force) * h
        }

        val damp = exp(-DAMPING * h)
        for (i in 0 until WAVE_COLUMNS) {
            velocity[i] *= damp
            d[i] += velocity[i] * h
            if (d[i] > 0.09f) {
                d[i] = 0.09f
                if (velocity[i] > 0f) velocity[i] = 0f
            } else if (d[i] < -0.09f) {
                d[i] = -0.09f
                if (velocity[i] < 0f) velocity[i] = 0f
            }
        }
    }

    private fun spawnBubble(low: Boolean) {
        if (bubbles.size >= 16) return
        val y = if (low) -0.92f + Random.nextFloat() * 0.15f else -0.9f + Random.nextFloat() * 0.5f
        val maxX = sqrt(max(0f, 1f - y * y)) * 0.8f
        bubbles += Bubble(
            x = (Random.nextFloat() * 2f - 1f) * maxX,
            y = y,
            r = 0.012f + Random.nextFloat() * 0.022f,
            vy = 0.32f + Random.nextFloat() * 0.5f,
            phase = Random.nextFloat() * TWO_PI
        )
    }

    private fun stepBubbles(dt: Float) {
        val inflow = (max(0f, levelVelocity) / 0.25f).coerceIn(0f, 1.5f)
        val rate = 7f * TURBULENCE * inflow
        var budget = rate * dt + Random.nextFloat()
        while (budget >= 1f) {
            spawnBubble(low = false)
            budget -= 1f
        }
        val iterator = bubbles.iterator()
        while (iterator.hasNext()) {
            val b = iterator.next()
            b.y += b.vy * dt
            b.x += 0.06f * sin(b.phase + time * 5f) * dt
            val maxX = sqrt(max(0f, 1f - b.y * b.y)) * 0.82f
            b.x = b.x.coerceIn(-maxX, maxX)
            if (b.y > surfaceY(b.x) - b.r * 1.2f) {
                val index = ((b.x * 0.5f + 0.5f) * (WAVE_COLUMNS - 1)).roundToInt().coerceIn(0, WAVE_COLUMNS - 1)
                velocity[index] += 0.05f
                iterator.remove()
            }
        }
    }

    fun waveAt(x: Float): Float {
        val f = (x * 0.5f + 0.5f).coerceIn(0f, 1f) * (WAVE_COLUMNS - 1)
        val i = min(WAVE_COLUMNS - 2, f.toInt())
        val t = f - i
        val s = t * t * (3f - 2f * t)
        return d[i] * (1f - s) + d[i + 1] * s
    }

    fun levelY(): Float = -1f + FULL_LEVEL_Y * level

    fun surfaceY(x: Float): Float = levelY() + waveAt(x)

    /**
     * 是否还需要继续逐帧推进模拟：
     * 注水/排水、液面弹簧、红蓝切换、扫光、气泡或可见水面波动任一未静止就返回 true；
     * 全部稳定后返回 false —— 调用方据此停掉帧循环，不再请求帧、不再重绘（静置时页面 0 帧）。
     * 水面有约 0.005 的环境微动，阈值取在它之上，避免永远无法判定静止。
     */
    fun needsFrames(target: Float, failed: Boolean): Boolean {
        val failTarget = if (failed) 1f else 0f
        if (abs(display - target) > 1e-5f) return true
        if (abs(level - display) > 5e-4f || abs(levelVelocity) > 2e-3f) return true
        if (abs(fail - failTarget) > 2e-3f) return true
        if (glint > 0f || bubbles.isNotEmpty()) return true
        for (i in 0 until WAVE_COLUMNS) {
            if (abs(d[i]) > 0.012f || abs(velocity[i]) > 0.06f) return true
        }
        return false
    }
}

private data class BackupBallInput(val progress: Float, val filling: Boolean, val failed: Boolean)

@Composable
fun BackupLiquidBall(
    title: String,
    subtitle: String,
    progress: Float,
    filling: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    failed: Boolean = false,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val backdrop = LocalSurfaceBackdrop.current
    val visual = LocalVisualEffects.current
    val clampedProgress = progress.coerceIn(0f, 1f)

    val sim = remember { BackupBallSim() }
    if (!sim.initialized) sim.snap(clampedProgress, failed)

    val frameClock = remember { mutableLongStateOf(0L) }
    val progressNow by rememberUpdatedState(clampedProgress)
    val fillingNow by rememberUpdatedState(filling)
    val failedNow by rememberUpdatedState(failed)

    // 按需驱动：只有备份注水/排水、点击溅起、回弹、扫光或水面还在晃的时候才逐帧推进；
    // 全部稳定后挂起等待下一次状态变化，不再请求帧（静置时球体保留最后一帧，页面 0 帧、不耗电）。
    LaunchedEffect(sim) {
        var last = 0L
        var wasFilling = fillingNow
        var wasFailed = failedNow

        suspend fun stepFrame() {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                val failedValue = failedNow
                val target = if (failedValue) RESIDUAL_LEVEL else progressNow
                if (!wasFilling && fillingNow) sim.splash(0.45f)
                if (!wasFailed && failedValue) sim.burst()
                if (wasFilling && !fillingNow && !failedValue && target >= 0.999f) sim.startGlint()
                wasFilling = fillingNow
                wasFailed = failedValue
                if (dt > 0f) sim.step(dt, target, failedValue)
                frameClock.longValue = now
            }
        }

        while (true) {
            val target = if (failedNow) RESIDUAL_LEVEL else progressNow
            if (sim.needsFrames(target, failedNow)) {
                stepFrame()
                continue
            }
            // 已静止：清掉帧间隔基准，挂起等待输入变化（不请求帧）。
            last = 0L
            val idleInput = BackupBallInput(progressNow, fillingNow, failedNow)
            snapshotFlow { BackupBallInput(progressNow, fillingNow, failedNow) }
                .first { it != idleInput }
            // 输入刚变化：先推一帧处理边沿事件（溅起/爆开/扫光）并重绘画面。
            stepFrame()
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 520f, visibilityThreshold = 0.001f),
        label = "backupBallPress"
    )

    val textMeasurer = rememberTextMeasurer()
    val baseTextColor = if (dark) Color.White else colors.onSurface
    val titleStyle = TextStyle(
        color = baseTextColor,
        fontSize = TitleFontSize,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Default,
        textAlign = TextAlign.Center
    )
    val subtitleStyle = TextStyle(
        color = baseTextColor.copy(alpha = 0.86f),
        fontSize = SubtitleFontSize,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Default,
        textAlign = TextAlign.Center
    )
    val titleLayout = remember(title, baseTextColor, textMeasurer) {
        textMeasurer.measure(AnnotatedString(title), style = titleStyle, maxLines = 1)
    }
    val subtitleLayout = remember(subtitle, baseTextColor, textMeasurer) {
        textMeasurer.measure(AnnotatedString(subtitle), style = subtitleStyle, maxLines = 1)
    }

    val palette = if (dark) DarkBallPalette else LightBallPalette
    val shape = CircleShape
    val rimBrush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = if (dark) 0.62f else 0.95f),
            Color.White.copy(alpha = 0.16f),
            Color(0xFF9BD3FF).copy(alpha = 0.48f),
            Color.White.copy(alpha = 0.58f)
        )
    )
    val base = modifier
        .size(BALL_SIZE)
        .graphicsLayer {
            scaleX = pressScale
            scaleY = pressScale
        }
    val surfaceModifier = if (backdrop != null && !visual.useOpaqueFallback) {
        base.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(6.dp.toPx())
                lens(
                    refractionHeight = 28.dp.toPx(),
                    refractionAmount = 48.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true
                )
            },
            highlight = { fitGlassHighlight() },
            shadow = {
                Shadow(
                    radius = 22.dp,
                    offset = DpOffset(0.dp, 8.dp),
                    color = BlueGlow.copy(alpha = if (dark) 0.18f else 0.12f)
                )
            },
            innerShadow = {
                InnerShadow(
                    radius = 14.dp,
                    offset = DpOffset(0.dp, 2.dp),
                    color = Color.White.copy(alpha = if (dark) 0.15f else 0.66f)
                )
            },
            onDrawSurface = {
                drawRect(
                    if (dark) Color(0xFF0D1628).copy(alpha = 0.30f)
                    else Color.White.copy(alpha = 0.26f)
                )
            }
        )
    } else {
        base
            .shadow(
                20.dp,
                shape,
                clip = false,
                ambientColor = BlueGlow.copy(alpha = 0.26f),
                spotColor = BlueGlow.copy(alpha = 0.26f)
            )
            .clip(shape)
            .background(
                if (dark) Color(0xFF13213A).copy(alpha = 0.92f)
                else Color(0xFFF4F9FF).copy(alpha = 0.96f)
            )
            .border(1.5.dp, rimBrush, shape)
    }

    Box(
        surfaceModifier
            .clip(shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = "$title $subtitle" },
        contentAlignment = Alignment.Center
    ) {
        // 内部液面/文字与外部玻璃折射分开成独立图层：滚动或越界回弹时只有外层玻璃
        // backdrop 需要逐帧重算，液面路径和文字保持缓存，不随外层一起重录。
        Canvas(Modifier.matchParentSize().graphicsLayer()) {
            frameClock.longValue
            drawLiquidBall(sim, titleLayout, subtitleLayout, baseTextColor, palette)
        }
    }
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun buildWavePoints(
    sim: BackupBallSim,
    cx: Float,
    cy: Float,
    unit: Float,
    backWave: Boolean
): List<Offset> {
    val points = ArrayList<Offset>(WAVE_COLUMNS)
    for (i in 0 until WAVE_COLUMNS) {
        val x = -1f + 2f * i / (WAVE_COLUMNS - 1)
        val disp = if (backWave) {
            sim.waveAt((x + 0.12f).coerceIn(-1f, 1f)) * 0.72f - 0.035f
        } else {
            sim.waveAt(x)
        }
        points += Offset(cx + x * unit, cy - (sim.levelY() + disp) * unit)
    }
    return points
}

private fun buildWaterPath(
    sim: BackupBallSim,
    cx: Float,
    cy: Float,
    unit: Float,
    backWave: Boolean
): Path {
    val points = buildWavePoints(sim, cx, cy, unit, backWave)
    val path = Path()
    path.moveTo(cx - unit, cy + unit)
    path.lineTo(points[0].x, points[0].y)
    for (i in 1 until points.size - 1) {
        path.quadraticTo(
            points[i].x,
            points[i].y,
            (points[i].x + points[i + 1].x) / 2f,
            (points[i].y + points[i + 1].y) / 2f
        )
    }
    val last = points.last()
    path.lineTo(last.x, last.y)
    path.lineTo(cx + unit, cy + unit)
    path.close()
    return path
}

private fun DrawScope.drawLiquidBall(
    sim: BackupBallSim,
    titleLayout: TextLayoutResult,
    subtitleLayout: TextLayoutResult,
    baseTextColor: Color,
    palette: BallPalette
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val unit = min(width, height) / 2f       // 球半径（px）
    val cx = width / 2f
    val cy = height / 2f
    val center = Offset(cx, cy)
    val t = sim.time
    val f = sim.fail.coerceIn(0f, 1f)
    val surfacePx = cy - sim.levelY() * unit

    val circle = Path().apply { addOval(Rect(cx - unit, cy - unit, cx + unit, cy + unit)) }

    clipPath(circle) {
        // 水上文字：保持原色，水面升上来后会被水层盖住
        val titleCenterY = cy + TEXT_TITLE_Y * unit
        val subtitleCenterY = cy + TEXT_SUBTITLE_Y * unit
        val titleTopLeft = Offset(cx - titleLayout.size.width / 2f, titleCenterY - titleLayout.size.height / 2f)
        val subtitleTopLeft = Offset(cx - subtitleLayout.size.width / 2f, subtitleCenterY - subtitleLayout.size.height / 2f)
        drawText(titleLayout, color = baseTextColor, topLeft = titleTopLeft)
        drawText(subtitleLayout, color = baseTextColor.copy(alpha = 0.86f), topLeft = subtitleTopLeft)

        if (surfacePx < cy + unit - 1f) {
            val waterTop = lerp(palette.waterTop, palette.failTop, f)
            val waterMid = lerp(palette.waterMid, palette.failMid, f)
            val waterDeep = lerp(palette.waterDeep, palette.failDeep, f)

            // 后层波浪：给液面一点通透的厚度
            clipPath(buildWaterPath(sim, cx, cy, unit, backWave = true)) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to waterTop.copy(alpha = palette.backWaveAlpha),
                        1f to waterMid.copy(alpha = palette.backWaveAlpha),
                        startY = surfacePx,
                        endY = cy + unit
                    )
                )
            }

            // 主体水体
            clipPath(buildWaterPath(sim, cx, cy, unit, backWave = false)) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to waterTop.copy(alpha = 0.92f),
                        0.35f to waterMid.copy(alpha = 0.92f),
                        1f to waterDeep.copy(alpha = 0.94f),
                        startY = surfacePx,
                        endY = cy + unit
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = palette.sheenAlpha),
                        1f to Color.Transparent,
                        startY = surfacePx,
                        endY = surfacePx + (cy + unit - surfacePx) * 0.45f
                    )
                )

                // 水下文字：变白，并按水面斜率做折射剪切
                drawRefractedText(sim, cx, cy, unit, titleLayout, titleTopLeft, subtitleLayout, subtitleTopLeft, palette)

                // 气泡
                for (b in sim.bubbles) {
                    val bx = cx + b.x * unit
                    val by = cy - b.y * unit
                    val br = b.r * unit
                    drawCircle(Color.White.copy(alpha = 0.12f), radius = br, center = Offset(bx, by))
                    drawCircle(
                        color = Color.White.copy(alpha = 0.42f),
                        radius = br,
                        center = Offset(bx, by),
                        style = Stroke(width = max(1f, br * 0.22f))
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.70f),
                        radius = br * 0.30f,
                        center = Offset(bx - br * 0.32f, by - br * 0.36f)
                    )
                }
            }

            // 弯月面亮线
            val surfaceLine = Path()
            val points = buildWavePoints(sim, cx, cy, unit, backWave = false)
            surfaceLine.moveTo(points[0].x, points[0].y)
            for (i in 1 until points.size - 1) {
                surfaceLine.quadraticTo(
                    points[i].x,
                    points[i].y,
                    (points[i].x + points[i + 1].x) / 2f,
                    (points[i].y + points[i + 1].y) / 2f
                )
            }
            val last = points.last()
            surfaceLine.lineTo(last.x, last.y)
            drawPath(
                path = surfaceLine,
                color = Color(0xFFDCF0FF).copy(alpha = 0.82f),
                style = Stroke(width = 0.02f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 菲涅尔：边缘压暗
        drawRect(
            brush = Brush.radialGradient(
                0f to Color.Transparent,
                0.62f to Color.Transparent,
                1f to Color.Black.copy(alpha = palette.fresnelAlpha),
                center = center,
                radius = unit
            )
        )

        // 流动高光其一：窗形反光，缓慢游走
        val wx = cx + (-0.36f + 0.05f * sin(t * 0.5f)) * unit
        val wy = cy - (0.44f + 0.035f * cos(t * 0.4f)) * unit
        withTransform({
            translate(wx, wy)
            rotate(degrees = -31.5f, pivot = Offset.Zero)
            scale(scaleX = 1f, scaleY = 1f / 1.9f, pivot = Offset.Zero)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.White.copy(alpha = palette.windowAlpha),
                    0.22f to Color.White.copy(alpha = palette.windowAlpha),
                    1f to Color.Transparent,
                    center = Offset.Zero,
                    radius = 0.46f * unit
                ),
                radius = 0.46f * unit,
                center = Offset.Zero
            )
        }

        // 流动高光其二：镜面高光点
        val lx = -0.48f + 0.22f * sin(t * 0.6f)
        val ly = 0.62f + 0.16f * cos(t * 0.45f)
        val lz = 0.72f
        val hl = sqrt(lx * lx + ly * ly + (lz + 1f) * (lz + 1f))
        val sx = cx + (lx / hl) * unit
        val sy = cy - (ly / hl) * unit
        drawCircle(
            brush = Brush.radialGradient(
                0f to Color.White.copy(alpha = palette.specularAlpha),
                1f to Color.Transparent,
                center = Offset(sx, sy),
                radius = 0.16f * unit
            ),
            radius = 0.16f * unit,
            center = Offset(sx, sy)
        )

        // 流动高光其三：沿边缘流动的一圈光（单圈渐宽描边，避免多层细环叠出同心条纹）
        val sweep = Brush.sweepGradient(
            *Array(25) { i ->
                val a = i / 24f * TWO_PI
                val flow = 0.5f + 0.5f * cos(a + t * 0.7f)
                (i / 24f) to Color.White.copy(alpha = palette.rimFlowMin + palette.rimFlowMax * flow.pow(4))
            },
            center = center
        )
        drawCircle(
            brush = sweep,
            radius = unit * 0.935f,
            center = center,
            style = Stroke(width = 0.075f * unit)
        )

        // 壁厚：内壁线 + 三色色散细边
        val ri = 1f - WALL_THICKNESS
        val fringeWidth = max(1.5f, 0.010f * unit)
        drawCircle(
            color = Color(0xFFFF4D6A).copy(alpha = palette.dispersionRed),
            radius = unit * (ri - 0.012f),
            center = center,
            style = Stroke(fringeWidth)
        )
        drawCircle(
            color = Color(0xFF57E39B).copy(alpha = palette.dispersionGreen),
            radius = unit * (ri - 0.004f),
            center = center,
            style = Stroke(fringeWidth)
        )
        drawCircle(
            color = Color(0xFF4D8DFF).copy(alpha = palette.dispersionBlue),
            radius = unit * (ri + 0.004f),
            center = center,
            style = Stroke(fringeWidth)
        )
        drawCircle(
            color = Color.White.copy(alpha = palette.innerLineAlpha),
            radius = unit * ri,
            center = center,
            style = Stroke(max(1f, 0.012f * unit))
        )
        drawCircle(
            color = Color.White.copy(alpha = palette.outerLineAlpha),
            radius = unit * 0.989f,
            center = center,
            style = Stroke(max(1.5f, 0.022f * unit))
        )

        // 注满后扫过一道光
        if (sim.isGlinting()) {
            val pos = (-1.7f + 3.4f * sim.glint) * unit
            withTransform({ rotate(degrees = -36.87f, pivot = center) }) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        0f to Color.Transparent,
                        0.5f to Color.White.copy(alpha = 0.32f),
                        1f to Color.Transparent,
                        startX = cx + pos - 0.26f * unit,
                        endX = cx + pos + 0.26f * unit
                    ),
                    topLeft = Offset(cx + pos - 0.26f * unit, cy - 2f * unit),
                    size = Size(0.52f * unit, 4f * unit)
                )
            }
        }
    }
}

private fun DrawScope.drawRefractedText(
    sim: BackupBallSim,
    cx: Float,
    cy: Float,
    unit: Float,
    titleLayout: TextLayoutResult,
    titleTopLeft: Offset,
    subtitleLayout: TextLayoutResult,
    subtitleTopLeft: Offset,
    palette: BallPalette
) {
    val surfaceCenterY = sim.levelY() + sim.waveAt(0f)
    val slope = (sim.waveAt(0.03f) - sim.waveAt(-0.03f)) / 0.06f
    val depth = surfaceCenterY - TEXT_TITLE_Y
    val canvas = drawContext.canvas.nativeCanvas
    // 浅色主题的水更透亮，白字加一层深蓝柔影保证可读
    val textShadow = if (palette.underwaterShadowAlpha > 0f) {
        TextShadow(
            color = Color(0xFF0B2B6B).copy(alpha = palette.underwaterShadowAlpha),
            offset = Offset(0f, 0.014f * unit),
            blurRadius = 0.055f * unit
        )
    } else {
        null
    }
    if (depth > 0f) {
        val k = 0.03f + 0.13f * smoothStep(0f, 0.3f, depth)
        val dx = (slope * k).coerceIn(-0.06f, 0.06f) * unit
        val depthPx = max(depth * unit, 0.15f * unit)
        val shear = (dx / depthPx).coerceIn(-0.22f, 0.22f)
        val pivotY = cy - surfaceCenterY * unit
        val checkpoint = canvas.save()
        canvas.translate(cx, pivotY)
        canvas.skew(shear, 0f)
        canvas.translate(-cx, -pivotY)
        drawText(titleLayout, color = Color.White, topLeft = titleTopLeft, shadow = textShadow)
        drawText(subtitleLayout, color = Color.White.copy(alpha = 0.92f), topLeft = subtitleTopLeft, shadow = textShadow)
        canvas.restoreToCount(checkpoint)
    } else {
        drawText(titleLayout, color = Color.White, topLeft = titleTopLeft, shadow = textShadow)
        drawText(subtitleLayout, color = Color.White.copy(alpha = 0.92f), topLeft = subtitleTopLeft, shadow = textShadow)
    }
}