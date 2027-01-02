package com.fitnote.app.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.RuntimeShaderCache
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

/**
 * 元素组件（按键 / 弹窗 / 底栏 / 下拉菜单 / 更多菜单 / 输入框）的贴边高光与两侧窄线阴影统一配方。
 *
 * 参数来自 2027-01-02 真机「高光调试」页调定结果（v1.3.34）：
 * - 高光方向统一 90°：kyant 原版高光顺时针旋转到正上方，顶边与底边同时亮、左右两侧不亮；
 * - 覆盖范围由高光张角 spreadDeg 决定：按顶灯照物的几何法线夹角衰减，圆角处从直边到拐角自然渐弱；
 * - 两侧窄线阴影按组件独立强度/宽度，深色与浅色分别调参；
 * - 投影层次：未激活按键/触发胶囊/输入框不加大外投影，展开后的弹窗/面板只保留轻微投影。
 */
enum class FitGlassEdgeKind {
    Button,
    Dialog,
    BottomBar,
    Dropdown,
    MoreMenu,
    Input
}

internal data class FitGlassEdgeRecipe(
    val angleDeg: Float,
    val alpha: Float,
    val widthDp: Float,
    val blurDp: Float,
    val sideShadowAlpha: Float,
    val sideShadowWidthDp: Float,
    val spreadDeg: Float = 60f
) {
    fun toHighlight(): Highlight = Highlight(
        width = widthDp.dp,
        blurRadius = blurDp.dp,
        // kyant 的 HighlightStyle.color 会被 shader 强制改成不透明，真正控制整体亮度的是 Highlight.alpha。
        alpha = alpha.coerceIn(0f, 1f),
        style = FitGlassDirectionalHighlightStyle(
            angleDeg = angleDeg,
            spreadDeg = spreadDeg
        )
    )

    /** shader 内使用的高光张角余弦阈值：法线与顶灯夹角超过张角后高光衰减到 0。 */
    fun cutoffCos(): Float = cos(spreadDeg.coerceIn(0f, 90f) * (PI / 180f).toFloat())

    /** AGSL 描边高光带宽：用线宽 + 模糊折算成近似可见带宽，保持与 kyant 高光相同的软硬手感。 */
    fun shaderRimWidthPx(density: Float): Float =
        (widthDp + blurDp * 0.8f).coerceAtLeast(0.35f) * density
}

/** 2027-01-02 调定基线：每个组件深/浅两套独立参数，互不共用。 */
internal object FitGlassEdgeRecipes {
    private val LightButton = FitGlassEdgeRecipe(90f, 0.20f, 0.75f, 1.50f, 0.30f, 1.30f, 60f)
    private val LightDialog = FitGlassEdgeRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f, 60f)
    private val LightBottomBar = FitGlassEdgeRecipe(90f, 0.20f, 0.25f, 1.50f, 0.30f, 1.30f, 60f)
    private val LightDropdown = FitGlassEdgeRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f, 60f)
    private val LightMoreMenu = FitGlassEdgeRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f, 60f)
    private val LightInput = FitGlassEdgeRecipe(90f, 0.30f, 0.70f, 1.00f, 0.30f, 1.30f, 60f)

    private val DarkButton = FitGlassEdgeRecipe(90f, 0.20f, 0.70f, 0.74f, 0.35f, 1.35f, 90f)
    private val DarkDialog = FitGlassEdgeRecipe(90f, 0.30f, 0.70f, 1.00f, 0.30f, 1.50f, 60f)
    private val DarkBottomBar = FitGlassEdgeRecipe(90f, 0.20f, 0.75f, 1.00f, 0.40f, 1.50f, 50f)
    private val DarkDropdown = FitGlassEdgeRecipe(90f, 0.30f, 0.70f, 0.50f, 0.30f, 1.50f, 50f)
    private val DarkMoreMenu = FitGlassEdgeRecipe(90f, 0.30f, 0.75f, 0.50f, 0.30f, 1.50f, 60f)
    private val DarkInput = FitGlassEdgeRecipe(90f, 0.25f, 0.35f, 0.00f, 0.30f, 1.50f, 50f)

    fun of(kind: FitGlassEdgeKind, dark: Boolean): FitGlassEdgeRecipe = if (dark) {
        when (kind) {
            FitGlassEdgeKind.Button -> DarkButton
            FitGlassEdgeKind.Dialog -> DarkDialog
            FitGlassEdgeKind.BottomBar -> DarkBottomBar
            FitGlassEdgeKind.Dropdown -> DarkDropdown
            FitGlassEdgeKind.MoreMenu -> DarkMoreMenu
            FitGlassEdgeKind.Input -> DarkInput
        }
    } else {
        when (kind) {
            FitGlassEdgeKind.Button -> LightButton
            FitGlassEdgeKind.Dialog -> LightDialog
            FitGlassEdgeKind.BottomBar -> LightBottomBar
            FitGlassEdgeKind.Dropdown -> LightDropdown
            FitGlassEdgeKind.MoreMenu -> LightMoreMenu
            FitGlassEdgeKind.Input -> LightInput
        }
    }
}

/** 展开后的弹窗轻微投影（radius / offsetY / alphaDark / alphaLight）。 */
internal object FitGlassDialogShadow {
    const val RADIUS_DP = 9f
    const val OFFSET_Y_DP = 3f
    const val ALPHA_DARK = 0.22f
    const val ALPHA_LIGHT = 0.08f
}

/** 展开后的下拉菜单 / 更多菜单面板轻微投影。 */
internal object FitGlassPanelShadow {
    const val RADIUS_DP = 9f
    const val OFFSET_Y_DP = 3f
    const val ALPHA_DARK = 0.18f
    const val ALPHA_LIGHT = 0.06f
}

/**
 * 高光 shader：按“顶灯从上方照物体”的几何法线夹角衰减。
 * 顶/底边法线与灯同向（abs 保留上下双边），左右侧边为 0；圆角处法线沿弧连续旋转，从直边到拐角自然渐弱。
 */
private const val FIT_GLASS_DIRECTIONAL_SHADER = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;
uniform float cutoff;

float radiusAt(float2 c, float4 r) {
    if (c.x >= 0.0) {
        if (c.y <= 0.0) return r.y;
        else return r.z;
    } else {
        if (c.y <= 0.0) return r.x;
        else return r.w;
    }
}

float2 gradRounded(float2 coord, float2 halfSize, float radius) {
    float2 corner = abs(coord) - (halfSize - float2(radius));
    if (corner.x >= 0.0 || corner.y >= 0.0) {
        float2 m = max(corner, 0.0);
        float len = length(m);
        if (len < 0.0001) return float2(0.0, 1.0);
        return sign(coord) * (m / len);
    } else {
        float gx = step(corner.y, corner.x);
        return sign(coord) * float2(gx, 1.0 - gx);
    }
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 c = coord - halfSize;
    float radius = radiusAt(c, cornerRadii);
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradRounded(c, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float a = abs(d);
    float t = clamp((a - cutoff) / max(1.0 - cutoff, 0.0001), 0.0, 1.0);
    float smoothT = t * t * (3.0 - 2.0 * t);
    float intensity = pow(smoothT, falloff);
    return color * intensity;
}
"""

private data class FitGlassDirectionalHighlightStyle(
    val angleDeg: Float,
    val spreadDeg: Float,
    val falloff: Float = 1f
) : HighlightStyle {
    override val color: Color get() = Color.White
    override val blendMode: BlendMode get() = BlendMode.Plus

    override fun DrawScope.createShader(
        shape: Shape,
        runtimeShaderCache: RuntimeShaderCache
    ): RuntimeShader? {
        if (!isRuntimeShaderSupported()) return null
        val maxRadius = size.minDimension / 2f
        val radii = if (shape is CornerBasedShape) {
            val isLtr = layoutDirection == LayoutDirection.Ltr
            val topLeft = if (isLtr) shape.topStart.toPx(size, this) else shape.topEnd.toPx(size, this)
            val topRight = if (isLtr) shape.topEnd.toPx(size, this) else shape.topStart.toPx(size, this)
            val bottomRight = if (isLtr) shape.bottomEnd.toPx(size, this) else shape.bottomStart.toPx(size, this)
            val bottomLeft = if (isLtr) shape.bottomStart.toPx(size, this) else shape.bottomEnd.toPx(size, this)
            floatArrayOf(
                topLeft.coerceAtMost(maxRadius),
                topRight.coerceAtMost(maxRadius),
                bottomRight.coerceAtMost(maxRadius),
                bottomLeft.coerceAtMost(maxRadius)
            )
        } else {
            floatArrayOf(maxRadius, maxRadius, maxRadius, maxRadius)
        }
        return runtimeShaderCache.obtainRuntimeShader(
            "FitNoteGlassDirectionalHighlight",
            FIT_GLASS_DIRECTIONAL_SHADER
        ).apply {
            setFloatUniform("size", size.width, size.height)
            setFloatUniform("cornerRadii", radii)
            setColorUniform("color", Color.White)
            setFloatUniform("angle", angleDeg * (PI / 180f).toFloat())
            setFloatUniform("falloff", falloff)
            setFloatUniform(
                "cutoff",
                cos(spreadDeg.coerceIn(0f, 90f) * (PI / 180f).toFloat())
            )
        }
    }
}

/**
 * 两侧很细的线阴影：贴形状外侧的一条窄黑影，只在左右弧面出现、向中间消失。
 * 只画在形状外部，不侵入玻璃内部，因此不会和贴边高光叠出两层。
 */
internal fun Modifier.fitGlassSideLineShadow(shape: Shape, recipe: FitGlassEdgeRecipe): Modifier = drawWithContent {
    val w = size.width
    val h = size.height
    val shadowPx = recipe.sideShadowWidthDp.dp.toPx()
    val peak = recipe.sideShadowAlpha.coerceIn(0f, 1f)
    if (peak > 0.001f && shadowPx > 0.01f && w > 1f && h > 1f) {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = Path().apply { addOutline(outline) }
        val fadePx = minOf(h * 0.30f, w * 0.22f).coerceAtLeast(1f)
        val f = (fadePx / w).coerceIn(0.001f, 0.5f)
        val sideBrush = Brush.horizontalGradient(
            0f to Color.Black.copy(alpha = peak),
            f * 0.24f to Color.Black.copy(alpha = peak * 0.78f),
            f * 0.52f to Color.Black.copy(alpha = peak * 0.34f),
            f * 0.80f to Color.Black.copy(alpha = peak * 0.08f),
            f to Color.Black.copy(alpha = 0f),
            1f - f to Color.Black.copy(alpha = 0f),
            1f - f * 0.80f to Color.Black.copy(alpha = peak * 0.08f),
            1f - f * 0.52f to Color.Black.copy(alpha = peak * 0.34f),
            1f - f * 0.24f to Color.Black.copy(alpha = peak * 0.78f),
            1f to Color.Black.copy(alpha = peak),
            startX = 0f,
            endX = w
        )
        val layers = 3
        val layerAlpha = (1f - (1f - peak).toDouble().pow(1.0 / layers).toFloat()).coerceIn(0f, 1f)
        clipPath(clip, ClipOp.Difference) {
            for (i in layers downTo 1) {
                drawPath(
                    path = clip,
                    brush = sideBrush,
                    style = Stroke(
                        width = 2f * shadowPx * i / layers,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    ),
                    alpha = layerAlpha
                )
            }
        }
    }
    drawContent()
}

/**
 * 按法线半球衰减生成沿圆角矩形轮廓的水平高光笔刷：
 * 顶/底直边全亮，进入圆角后按 cos(phi) 与高光张角 cutoff 做 smoothstep，侧边完全归零。
 */
internal fun fitGlassDirectionalEdgeBrush(
    boundsLeft: Float,
    boundsRight: Float,
    boundsTop: Float,
    boundsBottom: Float,
    cornerPx: Float,
    recipe: FitGlassEdgeRecipe,
    color: Color = Color.White,
    stops: Int = 33
): Brush {
    val w = (boundsRight - boundsLeft).coerceAtLeast(1f)
    val h = (boundsBottom - boundsTop).coerceAtLeast(1f)
    val halfW = w / 2f
    val r = cornerPx.coerceIn(0f, minOf(halfW, h / 2f)).coerceAtLeast(0.001f)
    val straightHalf = (halfW - r).coerceAtLeast(0f)
    val cutoff = recipe.cutoffCos()
    val peak = recipe.alpha.coerceIn(0f, 1f)
    val list = ArrayList<Pair<Float, Color>>(stops)
    for (i in 0 until stops) {
        val u = i.toFloat() / (stops - 1).toFloat()
        val dx = kotlin.math.abs(u - 0.5f) * w
        val cosPhi = if (dx <= straightHalf) 1f else {
            val sinPhi = ((dx - straightHalf) / r).coerceIn(0f, 1f)
            kotlin.math.sqrt((1f - sinPhi * sinPhi).coerceAtLeast(0f))
        }
        val t = ((cosPhi - cutoff) / (1f - cutoff).coerceAtLeast(0.0001f)).coerceIn(0f, 1f)
        val smoothT = t * t * (3f - 2f * t)
        list.add(u to color.copy(alpha = peak * smoothT))
    }
    return Brush.horizontalGradient(*list.toTypedArray(), startX = 0f, endX = w)
}
