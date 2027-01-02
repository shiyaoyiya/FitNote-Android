package com.fitnote.app.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.FitDarkPalette
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassMenuItem
import com.fitnote.app.ui.components.GlassMenuDropdown
import com.fitnote.app.ui.components.GlassMoreMenuItem
import com.fitnote.app.ui.components.GlassMoreMenuButton
import com.fitnote.app.ui.components.GlassMorphDialog
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.GlassV3Dialog
import com.fitnote.app.ui.components.GlassV3DialogStyles
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.fitGlassEdgeHighlight
import com.fitnote.app.ui.components.rememberGlassMoreMenuState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.Locale
import kotlin.math.pow

/**
 * 元素组件高光统一配方（调试页专用，不改业务组件）：
 * 直接沿用原版的 kyant 边缘高光（Highlight.Default，贴边描边 + 模糊 + Plus 混合，与玻璃本体融为一体，不会像内收线那样出现两层），
 * 把原版 kyant 贴边高光的方向顺时针旋转到约 85°（默认 angle=45° 四边均匀 → 约 85° 上下边亮、左右两侧几乎不亮），并在形状外侧补一条很细的黑线阴影。
 * 深浅两色共用这一套，仅高光透明度不同，由页面滑块分别调节。
 */
internal data class HighlightLabRecipe(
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
        // kyant 的 HighlighStyle.color 会被 shader 强制改成不透明，真正控制整体亮度的是 Highlight.alpha（图层透明度）。
        alpha = alpha.coerceIn(0f, 1f),
        // 方向统一固定为 90°（顶灯从正上方照下，abs 保留上下双边高光），覆盖范围由 spreadDeg 高光张角控制。
        style = HighlightLabDirectionalStyle(angleDeg = 90f, spreadDeg = spreadDeg)
    )
}

/**
 * 高光 shader：按“顶灯从上方照物体”的几何法线夹角衰减，不再用横向 u² 权重。
 * - abs(dot(grad, normal)) 在 90° 时顶边/底边法线与灯同向，最亮；左右侧边法线水平，为 0；
 * - 圆角处法线沿弧连续旋转，从直边到拐角自然渐弱；圆半径越大弧越长，高光覆盖范围越大；
 * - 超过高光张角 spreadDeg 后完全为 0，张角内用 smoothstep 平滑过渡（起止都不硬切）。
 */
private val HIGHLIGHT_LAB_DIRECTIONAL_SHADER = """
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

private data class HighlightLabDirectionalStyle(
    val angleDeg: Float,
    val spreadDeg: Float,
    val falloff: Float = 1f
) : HighlightStyle {
    override val color: Color get() = Color.White
    override val blendMode: BlendMode get() = BlendMode.Plus

    override fun DrawScope.createShader(
        shape: Shape,
        runtimeShaderCache: com.kyant.backdrop.RuntimeShaderCache
    ): com.kyant.backdrop.RuntimeShader? {
        if (!com.kyant.backdrop.isRuntimeShaderSupported()) return null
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
            "FitNoteHighlightLabDirectional",
            HIGHLIGHT_LAB_DIRECTIONAL_SHADER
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
internal fun Modifier.labSideLineShadow(shape: Shape, recipe: HighlightLabRecipe): Modifier = drawWithContent {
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

/** 高光/阴影按组件类型独立调参，互不共用：按键、弹窗、底栏、下拉菜单、输入框各自一组（深浅再各一份）。 */
private enum class HighlightLabComponent(val label: String) {
    Button("按键"),
    Dialog("弹窗"),
    BottomBar("底栏"),
    Dropdown("下拉菜单"),
    MoreMenu("更多菜单"),
    Input("输入框")
}

private enum class LabDialogKind(val label: String, val cornerDp: Dp) {
    V4("V4 弹窗", 28.dp),
    V3("V3 弹窗", 30.dp),
    V1("V1 形变弹窗", 28.dp)
}

/** 2027-01-02 真机调定并归一化后的各组件默认基线（角度统一 90°、其余保留两位小数、输入框线宽 0.70dp、高光张角默认 60°）。 */
private fun defaultHighlightLabRecipe(dark: Boolean, component: HighlightLabComponent): HighlightLabRecipe {
    val base = when (dark to component) {
        false to HighlightLabComponent.Button -> HighlightLabRecipe(90f, 0.20f, 0.75f, 1.50f, 0.30f, 1.30f)
        false to HighlightLabComponent.Dialog -> HighlightLabRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f)
        false to HighlightLabComponent.BottomBar -> HighlightLabRecipe(90f, 0.20f, 0.25f, 1.50f, 0.30f, 1.30f)
        false to HighlightLabComponent.Dropdown -> HighlightLabRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f)
        false to HighlightLabComponent.MoreMenu -> HighlightLabRecipe(90f, 0.15f, 0.70f, 1.50f, 0.30f, 1.50f)
        false to HighlightLabComponent.Input -> HighlightLabRecipe(90f, 0.30f, 0.70f, 1.00f, 0.30f, 1.30f)
        true to HighlightLabComponent.Button -> HighlightLabRecipe(90f, 0.30f, 0.75f, 1.50f, 0.35f, 1.35f)
        true to HighlightLabComponent.Dialog -> HighlightLabRecipe(90f, 0.20f, 0.60f, 0.50f, 0.30f, 1.50f)
        true to HighlightLabComponent.BottomBar -> HighlightLabRecipe(90f, 0.20f, 0.70f, 1.50f, 0.40f, 1.50f)
        true to HighlightLabComponent.Dropdown -> HighlightLabRecipe(90f, 0.20f, 0.60f, 0.50f, 0.30f, 1.50f)
        true to HighlightLabComponent.MoreMenu -> HighlightLabRecipe(90f, 0.20f, 0.60f, 0.50f, 0.30f, 1.50f)
        true to HighlightLabComponent.Input -> HighlightLabRecipe(90f, 0.25f, 0.70f, 1.50f, 0.30f, 1.50f)
        else -> HighlightLabRecipe(90f, 0.20f, 0.70f, 1.50f, 0.30f, 1.50f)
    }
    return base.copy(spreadDeg = 60f)
}

private fun roundTwoDecimals(value: Float): Float = kotlin.math.round(value * 100f) / 100f

private fun highlightLabRecipeKey(dark: Boolean, component: HighlightLabComponent): String =
    "recipe_${if (dark) "dark" else "light"}_${component.name}"

private fun loadHighlightLabRecipe(
    prefs: android.content.SharedPreferences,
    dark: Boolean,
    component: HighlightLabComponent
): HighlightLabRecipe? {
    val raw = prefs.getString(highlightLabRecipeKey(dark, component), null) ?: return null
    val parts = raw.split(',')
    if (parts.size != 6 && parts.size != 7) return null
    val values = parts.mapNotNull { it.trim().toFloatOrNull() }
    if (values.size != parts.size) return null
    // 兼容旧 6 字段记录：角度统一 90°，其余参数按显示精度四舍五入，输入框线宽统一 0.70dp。
    return HighlightLabRecipe(
        angleDeg = 90f,
        alpha = roundTwoDecimals(values[1]).coerceIn(0f, 1f),
        widthDp = if (component == HighlightLabComponent.Input) 0.70f else roundTwoDecimals(values[2]),
        blurDp = roundTwoDecimals(values[3]),
        sideShadowAlpha = roundTwoDecimals(values[4]).coerceIn(0f, 1f),
        sideShadowWidthDp = roundTwoDecimals(values[5]),
        spreadDeg = (if (values.size >= 7) values[6] else 60f).coerceIn(15f, 90f)
    )
}

private fun saveHighlightLabRecipe(
    prefs: android.content.SharedPreferences,
    dark: Boolean,
    component: HighlightLabComponent,
    recipe: HighlightLabRecipe
) {
    prefs.edit().putString(
        highlightLabRecipeKey(dark, component),
        listOf(
            recipe.angleDeg, recipe.alpha, recipe.widthDp, recipe.blurDp,
            recipe.sideShadowAlpha, recipe.sideShadowWidthDp, recipe.spreadDeg
        ).joinToString(",")
    ).apply()
}

@Composable
fun ElementHighlightLabScreen(dark: Boolean, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val themeSwitcher = LocalThemeModeSwitcher.current
    var themeTapOrigin by remember { mutableStateOf(Offset.Zero) }

    // 每个组件类型 × 深浅主题各记一组调参数值，互不影响；切主题/切组件时滑块自动切到那一组。
    // 所有参数写入 SharedPreferences，退出页面/杀进程后再次进入仍保留上次调好的结果。
    val context = LocalContext.current
    val labPrefs = remember(context) {
        context.applicationContext.getSharedPreferences("fitnote_element_highlight_lab", Context.MODE_PRIVATE)
    }
    val lightRecipes = remember(labPrefs) {
        mutableStateMapOf<HighlightLabComponent, HighlightLabRecipe>().apply {
            HighlightLabComponent.entries.forEach { component ->
                put(component, loadHighlightLabRecipe(labPrefs, false, component) ?: defaultHighlightLabRecipe(false, component))
            }
        }
    }
    val darkRecipes = remember(labPrefs) {
        mutableStateMapOf<HighlightLabComponent, HighlightLabRecipe>().apply {
            HighlightLabComponent.entries.forEach { component ->
                put(component, loadHighlightLabRecipe(labPrefs, true, component) ?: defaultHighlightLabRecipe(true, component))
            }
        }
    }
    var selectedComponent by remember(labPrefs) {
        val saved = labPrefs.getString("selected_component", null)
        mutableStateOf(
            HighlightLabComponent.entries.firstOrNull { it.name == saved } ?: HighlightLabComponent.Button
        )
    }
    val recipes = if (dark) darkRecipes else lightRecipes
    val recipe = recipes[selectedComponent] ?: defaultHighlightLabRecipe(dark, selectedComponent)
    val updateRecipe: ((HighlightLabRecipe) -> HighlightLabRecipe) -> Unit = { transform ->
        val updated = transform(recipe)
        recipes[selectedComponent] = updated
        saveHighlightLabRecipe(labPrefs, dark, selectedComponent, updated)
    }
    fun recipeOf(component: HighlightLabComponent): HighlightLabRecipe =
        recipes[component] ?: defaultHighlightLabRecipe(dark, component)
    val buttonRecipe = recipeOf(HighlightLabComponent.Button)
    val dialogRecipe = recipeOf(HighlightLabComponent.Dialog)
    val bottomBarRecipe = recipeOf(HighlightLabComponent.BottomBar)
    val dropdownRecipe = recipeOf(HighlightLabComponent.Dropdown)
    val moreMenuRecipe = recipeOf(HighlightLabComponent.MoreMenu)
    val inputRecipe = recipeOf(HighlightLabComponent.Input)

    val labBackdrop = rememberLayerBackdrop()
    var dialogAnchor by remember { mutableStateOf(Rect.Zero) }
    var openOriginal by remember { mutableStateOf<LabDialogKind?>(null) }
    var openOptimized by remember { mutableStateOf<LabDialogKind?>(null) }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .layerBackdrop(labBackdrop)
                .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassBackButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("highlight-lab-back")
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "高光调试",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "每个组件一页：上面样式预览，下面独立调参；左原版 / 右优化版",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            // ---------- 主题切换 ----------
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "当前主题：${if (dark) "深色" else "浅色"}（各组件深浅各记一组）",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassButton(
                    text = if (dark) "切到浅色" else "切到深色",
                    onClick = {
                        themeSwitcher?.requestThemeMode(if (dark) "light" else "dark", themeTapOrigin)
                    },
                    compact = true,
                    modifier = Modifier
                        .onTapOrigin { themeTapOrigin = it }
                        .testTag("highlight-lab-theme")
                )
            }

            // ---------- 组件页面切换栏 ----------
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surface.copy(alpha = 0.72f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HighlightLabComponent.entries.forEach { component ->
                    val selected = component == selectedComponent
                    Box(
                        Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.primary else Color.Transparent)
                            .clickable {
                                selectedComponent = component
                                labPrefs.edit().putString("selected_component", component.name).apply()
                            }
                            .testTag("highlight-lab-component-${component.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = component.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            // ---------- 当前组件的独立页面：上面样式预览，下面调参滑块 ----------
            when (selectedComponent) {
                HighlightLabComponent.Button -> {
                    LabSectionHeader(
                        title = "按键",
                        desc = "左：现用原版　右：优化版（按键专属高光/阴影，滑块只调整按键）。"
                    )
                    LabWallCard {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LabCompareRow(
                                caption = "胶囊玻璃按钮（普通）",
                                left = {
                                    LiquidGlassButton(text = "保存训练", onClick = {})
                                },
                                right = {
                                    LabGlassPill(
                                        text = "保存训练",
                                        dark = dark,
                                        compact = false,
                                        accented = false,
                                        optimized = true,
                                        recipe = buttonRecipe
                                    )
                                }
                            )
                            LabCompareRow(
                                caption = "胶囊玻璃按钮（紧凑 / 带色底）",
                                left = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LiquidGlassButton(text = "保存", onClick = {}, compact = true)
                                        LiquidGlassButton(text = "删除", onClick = {}, tint = colors.error, compact = true)
                                    }
                                },
                                right = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LabGlassPill(
                                            text = "保存", dark = dark, compact = true,
                                            accented = false, optimized = true, recipe = buttonRecipe
                                        )
                                        LabGlassPill(
                                            text = "删除", dark = dark, compact = true,
                                            accented = true, optimized = true, recipe = buttonRecipe
                                        )
                                    }
                                }
                            )
                            LabCompareRow(
                                caption = "圆形图标按钮（返回 / 更多）",
                                left = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassBackButton(onClick = {})
                                        LiquidGlassIconButton(
                                            iconRes = R.drawable.ic_more_vertical,
                                            contentDescription = "更多",
                                            onClick = {},
                                            size = 44.dp
                                        )
                                    }
                                },
                                right = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        LabGlassCircle(
                                            iconRes = R.drawable.ic_arrow_back,
                                            dark = dark, optimized = true, recipe = buttonRecipe
                                        )
                                        LabGlassCircle(
                                            iconRes = R.drawable.ic_more_vertical,
                                            dark = dark, optimized = true, recipe = buttonRecipe
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                HighlightLabComponent.Dialog -> {
                    LabSectionHeader(
                        title = "弹窗",
                        desc = "左：现用原版　右：优化版（弹窗专属高光/阴影；V4/V3/V1 玻璃样式相同，仅动效不同）。"
                    )
                    LabWallCard {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val previewKind = LabDialogKind.V4
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("原版")
                                    LabDialogPanelReplica(dark, optimized = false, recipe = dialogRecipe, kind = previewKind)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("优化版")
                                    LabDialogPanelReplica(dark, optimized = true, recipe = dialogRecipe, kind = previewKind)
                                }
                            }
                            Text(
                                "V4 / V3 / V1 用同一套玻璃样式，点下面按钮看各自动效：",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LabDialogKind.entries.forEach { kind ->
                                    LabWallActionButton(
                                        text = "原版 ${kind.label}",
                                        modifier = Modifier
                                            .weight(1f)
                                            .onGloballyPositioned { dialogAnchor = it.boundsInWindow() }
                                    ) { openOriginal = kind }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LabDialogKind.entries.forEach { kind ->
                                    LabWallActionButton(
                                        text = "优化版 ${kind.label}",
                                        modifier = Modifier
                                            .weight(1f)
                                            .onGloballyPositioned { dialogAnchor = it.boundsInWindow() }
                                    ) { openOptimized = kind }
                                }
                            }
                        }
                    }
                }

                HighlightLabComponent.BottomBar -> {
                    LabSectionHeader(
                        title = "底栏",
                        desc = "左：原版　右：优化版（底栏专属高光/阴影，滑块只调整底栏）。"
                    )
                    LabWallCard {
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LabSideLabel("原版")
                                LabBottomBarReplica(dark = dark, optimized = false, recipe = bottomBarRecipe)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LabSideLabel("优化版")
                                LabBottomBarReplica(dark = dark, optimized = true, recipe = bottomBarRecipe)
                            }
                        }
                    }
                }

                HighlightLabComponent.Dropdown -> {
                    LabSectionHeader(
                        title = "下拉菜单",
                        desc = "左：原版（业务组件可直接点开）　右：优化版（下拉菜单专属高光/阴影，滑块只调整下拉菜单）。"
                    )
                    LabWallCard {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val sortItems = remember { listOf("最近编辑", "创建时间", "标题") }
                            var ourSortIndex by remember { mutableStateOf(0) }
                            LabCompareRow(
                                caption = "触发胶囊（业务 GlassMenuDropdown）",
                                left = {
                                    GlassMenuDropdown(
                                        label = "",
                                        selectedLabel = "排序：${sortItems[ourSortIndex]}",
                                        items = sortItems.map { GlassMenuItem(it, selected = it == sortItems[ourSortIndex]) },
                                        onItemClick = { ourSortIndex = it },
                                        triggerHeight = 40.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                right = {
                                    LabDropdownTriggerReplica(
                                        label = "排序：最近编辑",
                                        dark = dark,
                                        optimized = true,
                                        recipe = dropdownRecipe
                                    )
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("原版 · 展开面板")
                                    LabDropdownPanelReplica(dark, optimized = false, recipe = dropdownRecipe)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("优化版 · 展开面板")
                                    LabDropdownPanelReplica(dark, optimized = true, recipe = dropdownRecipe)
                                }
                            }
                        }
                    }
                }

                HighlightLabComponent.MoreMenu -> {
                    LabSectionHeader(
                        title = "更多菜单",
                        desc = "左：原版业务 GlassMoreMenu　右：优化版（更多菜单专属高光/阴影，滑块只调整更多菜单）。"
                    )
                    LabWallCard {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LabCompareRow(
                                caption = "更多菜单 · 圆形「⋯」按钮（左为业务 GlassMoreMenuButton，点开可看融球动效）",
                                left = {
                                    val moreState = rememberGlassMoreMenuState()
                                    GlassMoreMenuButton(
                                        items = remember {
                                            listOf(
                                                GlassMoreMenuItem("交换训练日"),
                                                GlassMoreMenuItem("分享计划"),
                                                GlassMoreMenuItem("恢复导入的计划", divider = true)
                                            )
                                        },
                                        onItemClick = {},
                                        iconRes = R.drawable.ic_more_vertical,
                                        state = moreState
                                    )
                                },
                                right = {
                                    LabGlassCircle(
                                        iconRes = R.drawable.ic_more_vertical,
                                        dark = dark,
                                        optimized = true,
                                        recipe = moreMenuRecipe
                                    )
                                }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("原版 · 更多菜单面板")
                                    LabMorePanelReplica(dark, optimized = false, recipe = moreMenuRecipe)
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    LabSideLabel("优化版 · 更多菜单面板")
                                    LabMorePanelReplica(dark, optimized = true, recipe = moreMenuRecipe)
                                }
                            }
                        }
                    }
                }

                HighlightLabComponent.Input -> {
                    LabSectionHeader(
                        title = "输入框",
                        desc = "左：原版业务输入框　右：优化版（输入框专属高光/阴影，滑块只调整输入框）。"
                    )
                    LabWallCard {
                        Column(
                            Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            LabCompareRow(
                                caption = "搜索框胶囊",
                                left = {
                                    GlassSearchField(
                                        value = "",
                                        onValueChange = {},
                                        placeholder = "搜索模板",
                                        onSearch = {},
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                right = {
                                    LabSearchReplica(dark = dark, optimized = true, recipe = inputRecipe)
                                }
                            )
                            LabCompareRow(
                                caption = "输入框（单行）",
                                left = {
                                    GlassInputField(
                                        value = "",
                                        onValueChange = {},
                                        label = "体重 (kg)",
                                        placeholder = "例如 75.0",
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                },
                                right = {
                                    LabInputReplica(dark = dark, optimized = true, recipe = inputRecipe)
                                }
                            )
                        }
                    }
                }
            }

            // ---------- 调参滑块：放在当前组件预览下面，只调整当前组件 ----------
            HighlightRecipeControlCard(
                componentLabel = selectedComponent.label,
                dark = dark,
                recipe = recipe,
                updateRecipe = updateRecipe,
                onReset = {
                    val defaults = defaultHighlightLabRecipe(dark, selectedComponent)
                    recipes[selectedComponent] = defaults
                    saveHighlightLabRecipe(labPrefs, dark, selectedComponent, defaults)
                }
            )

            Spacer(Modifier.height(24.dp))

        }

        // 优化版弹窗：本页独立全屏遮罩 + 居中的新配方玻璃面板（不改业务弹窗）
        openOptimized?.let { kind ->
            LabHighlightDialogOverlay(
                dark = dark,
                kind = kind,
                recipe = dialogRecipe,
                backdrop = labBackdrop,
                anchor = dialogAnchor,
                onDismiss = { openOptimized = null }
            )
        }
    }

    // 原版弹窗：直接调业务真实弹窗（走业务全局宿主，还原现用观感）
    GlassV4Dialog(
        visible = openOriginal == LabDialogKind.V4,
        sourceBounds = dialogAnchor,
        onDismissRequest = { openOriginal = null },
        style = GlassV4DialogStyles.Standard
    ) {
        LabDialogSampleBody(title = "V4 弹窗 · 原版", onClose = { openOriginal = null })
    }
    GlassV3Dialog(
        visible = openOriginal == LabDialogKind.V3,
        sourceBounds = dialogAnchor,
        onDismissRequest = { openOriginal = null },
        style = GlassV3DialogStyles.Compact
    ) {
        LabDialogSampleBody(title = "V3 弹窗 · 原版", onClose = { openOriginal = null })
    }
    GlassMorphDialog(
        visible = openOriginal == LabDialogKind.V1,
        sourceBounds = dialogAnchor,
        onDismissRequest = { openOriginal = null }
    ) {
        LabDialogSampleBody(title = "V1 形变弹窗 · 原版", onClose = { openOriginal = null })
    }
}

@Composable
private fun LabSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(88.dp)
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
        Text(
            valueText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.width(52.dp)
        )
    }
}

@Composable
private fun HighlightRecipeControlCard(
    componentLabel: String,
    dark: Boolean,
    recipe: HighlightLabRecipe,
    updateRecipe: ((HighlightLabRecipe) -> HighlightLabRecipe) -> Unit,
    onReset: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${componentLabel} · 调参（${if (dark) "深色" else "浅色"}）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                "恢复默认",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(onClick = onReset)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("highlight-lab-reset")
            )
        }
        LabSliderRow(
            label = "高光张角",
            value = recipe.spreadDeg,
            range = 20f..90f,
            valueText = String.format(Locale.US, "%.0f°", recipe.spreadDeg)
        ) { v -> updateRecipe { it.copy(spreadDeg = v) } }
        LabSliderRow(
            label = "高光强度",
            value = recipe.alpha,
            range = 0f..1.0f,
            valueText = String.format(Locale.US, "%.2f", recipe.alpha)
        ) { v -> updateRecipe { it.copy(alpha = v) } }
        LabSliderRow(
            label = "高光线宽",
            value = recipe.widthDp,
            range = 0.25f..2.0f,
            valueText = String.format(Locale.US, "%.2fdp", recipe.widthDp)
        ) { v -> updateRecipe { it.copy(widthDp = v) } }
        LabSliderRow(
            label = "高光模糊",
            value = recipe.blurDp,
            range = 0f..1.5f,
            valueText = String.format(Locale.US, "%.2fdp", recipe.blurDp)
        ) { v -> updateRecipe { it.copy(blurDp = v) } }
        LabSliderRow(
            label = "两侧阴影强度",
            value = recipe.sideShadowAlpha,
            range = 0f..1.0f,
            valueText = String.format(Locale.US, "%.2f", recipe.sideShadowAlpha)
        ) { v -> updateRecipe { it.copy(sideShadowAlpha = v) } }
        LabSliderRow(
            label = "两侧阴影宽度",
            value = recipe.sideShadowWidthDp,
            range = 0.5f..4.0f,
            valueText = String.format(Locale.US, "%.2fdp", recipe.sideShadowWidthDp)
        ) { v -> updateRecipe { it.copy(sideShadowWidthDp = v) } }
    }
}

@Composable
private fun LabSectionHeader(title: String, desc: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 16.sp
        )
    }
}

/** 对照区容器：不再铺彩色玻璃墙，组件直接落在页面纯色主题背景上，只对照高光与阴影。 */
@Composable
private fun LabWallCard(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth()) {
        content()
    }
}

@Composable
private fun LabSideLabel(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun LabCompareRow(
    caption: String,
    left: @Composable () -> Unit,
    right: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            caption,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LabSideLabel("原版")
                Box(Modifier.fillMaxWidth()) { left() }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LabSideLabel("优化版")
                Box(Modifier.fillMaxWidth()) { right() }
            }
        }
    }
}

@Composable
private fun LabWallActionButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(if (dark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.88f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (dark) Color.White else Color(0xFF1C1C1E),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LabDialogSampleBody(title: String, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface
        )
        Text(
            text = "示例正文：这段文字用于对照弹窗面板的排版与边缘高光、左右窄阴影，两边文案完全相同。",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface.copy(alpha = 0.85f),
            lineHeight = 20.sp
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LiquidGlassButton(text = "关闭", onClick = onClose, compact = true)
        }
    }
}

/** 彩色玻璃背景测试墙。 */
@Composable
private fun LabColorWall(modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFD66B),
                        Color(0xFFFF8A5B),
                        Color(0xFF6C63FF),
                        Color(0xFF2ED3B7)
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                )
            )
            drawCircle(
                color = Color(0xFFFFF7AD).copy(alpha = 0.85f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.16f, size.height * 0.24f)
            )
            drawCircle(
                color = Color(0xFF00C2FF).copy(alpha = 0.75f),
                radius = size.minDimension * 0.36f,
                center = Offset(size.width * 0.86f, size.height * 0.30f)
            )
            drawCircle(
                color = Color(0xFFFF4D8D).copy(alpha = 0.68f),
                radius = size.minDimension * 0.30f,
                center = Offset(size.width * 0.62f, size.height * 0.80f)
            )
            for (i in 0 until 5) {
                drawRect(
                    color = Color.White.copy(alpha = 0.62f),
                    topLeft = Offset(size.width * (0.08f + i * 0.19f), size.height * 0.64f),
                    size = Size(size.width * 0.035f, size.height * 0.24f)
                )
            }
            drawRoundRect(
                color = Color(0xFF1C1C1E).copy(alpha = 0.78f),
                topLeft = Offset(size.width * 0.08f, size.height * 0.08f),
                size = Size(size.width * 0.34f, size.height * 0.12f),
                cornerRadius = CornerRadius(size.height * 0.06f)
            )
        }
    )
}

/**
 * 通用玻璃复刻件：与业务组件同参数的 drawBackdrop 玻璃底 + 可切换的高光方向。
 * - optimized = false：原版高光（浅色 kyant Highlight.Default；深色按各业务组件现用修饰符 fitGlassEdgeHighlight 或 Highlight.Default）；
 * - optimized = true：其他一律不动，只把 kyant 贴边高光换成旋转后的方向（[HighlightLabRecipe.toHighlight]），并在外侧加窄线阴影。
 */
@Composable
private fun LabGlassReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    shape: Shape,
    fillDark: Color,
    fillLight: Color,
    blurDp: Float = 4f,
    lensH: Float = 16f,
    lensW: Float = 26f,
    shadowRadiusDp: Float = 20f,
    shadowOffsetYDp: Float = 6f,
    shadowAlphaDark: Float = 0.42f,
    shadowAlphaLight: Float = 0.16f,
    optimizedShadowRadiusDp: Float = shadowRadiusDp,
    optimizedShadowOffsetYDp: Float = shadowOffsetYDp,
    optimizedShadowAlphaDark: Float = shadowAlphaDark,
    optimizedShadowAlphaLight: Float = shadowAlphaLight,
    innerRadiusDp: Float = 8f,
    innerAlphaDark: Float = 0.06f,
    innerAlphaLight: Float = 0.52f,
    oldKyantDarkHighlight: Boolean = false,
    oldEdgeAlpha: Float? = null,
    sheenAlpha: Float = 0f,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = LocalSurfaceBackdrop.current
    val dropShadowRadiusDp = if (optimized) optimizedShadowRadiusDp else shadowRadiusDp
    val dropShadowOffsetYDp = if (optimized) optimizedShadowOffsetYDp else shadowOffsetYDp
    val dropShadowAlphaDark = if (optimized) optimizedShadowAlphaDark else shadowAlphaDark
    val dropShadowAlphaLight = if (optimized) optimizedShadowAlphaLight else shadowAlphaLight
    val dropShadow: (() -> Shadow?)? = if (
        dropShadowRadiusDp <= 0f || (dropShadowAlphaDark <= 0f && dropShadowAlphaLight <= 0f)
    ) {
        null
    } else {
        {
            Shadow(
                radius = dropShadowRadiusDp.dp,
                offset = DpOffset(0.dp, dropShadowOffsetYDp.dp),
                color = Color.Black.copy(alpha = if (dark) dropShadowAlphaDark else dropShadowAlphaLight)
            )
        }
    }
    val glass: Modifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurDp.dp.toPx())
                if (lensH > 0f && lensW > 0f) {
                    lens(
                        refractionHeight = lensH.dp.toPx(),
                        refractionAmount = lensW.dp.toPx(),
                        depthEffect = true
                    )
                }
            },
            highlight = {
                when {
                    optimized -> recipe.toHighlight()
                    dark -> if (oldKyantDarkHighlight) Highlight.Default.copy(alpha = 0.45f) else null
                    else -> Highlight.Default
                }
            },
            shadow = dropShadow,
            innerShadow = {
                InnerShadow(
                    radius = innerRadiusDp.dp,
                    offset = DpOffset(0.dp, 1.dp),
                    color = Color.White.copy(alpha = if (dark) innerAlphaDark else innerAlphaLight)
                )
            },
            onDrawSurface = {
                drawRect(if (dark) fillDark else fillLight)
                if (sheenAlpha > 0f) {
                    // 新玻璃外观：面板顶部 55% 高度的白色 sheen 渐隐。
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = sheenAlpha),
                                Color.White.copy(alpha = 0f)
                            ),
                            startY = 0f,
                            endY = size.height * 0.55f
                        )
                    )
                }
            }
        )
    } else {
        Modifier.background(if (dark) fillDark else fillLight, shape)
    }
    Box(
        modifier = modifier
            // 窄线阴影必须放在玻璃修饰符外层先画，否则会被 drawBackdrop 的玻璃层盖住（之前放在里面所以看不出效果）。
            .then(if (optimized) Modifier.labSideLineShadow(shape, recipe) else Modifier)
            .then(glass)
            .then(
                if (!optimized && dark && oldEdgeAlpha != null) {
                    Modifier.fitGlassEdgeHighlight(shape, alpha = oldEdgeAlpha)
                } else {
                    Modifier
                }
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}

/** 胶囊玻璃按钮复刻件（对应 LiquidGlassButton：vibrancy + 模糊 2dp + 折射 12·24dp）。 */
@Composable
private fun LabGlassPill(
    text: String,
    dark: Boolean,
    compact: Boolean,
    accented: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = Capsule()
    val surfaceColor = if (dark) {
        FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha)
    } else {
        Color.White.copy(alpha = 0.3f)
    }
    val content: @Composable BoxScope.() -> Unit = {
        Row(
            modifier = if (compact) {
                Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            } else {
                Modifier.height(48.dp).padding(horizontal = 16.dp)
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = text,
                color = if (accented) colors.primary else colors.onSurface,
                fontWeight = if (accented) FontWeight.SemiBold else FontWeight.Normal,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
            )
        }
    }
    // 带色底才会在表面垫一层底色；普通玻璃按钮透底。
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = shape,
        fillDark = if (accented) surfaceColor else Color.Transparent,
        fillLight = if (accented) surfaceColor else Color.Transparent,
        blurDp = 2f,
        lensH = 12f,
        lensW = 24f,
        shadowRadiusDp = 0f,
        shadowOffsetYDp = 0f,
        shadowAlphaDark = 0f,
        shadowAlphaLight = 0f,
        innerRadiusDp = 6f,
        innerAlphaDark = 0.06f,
        innerAlphaLight = 0.5f,
        oldEdgeAlpha = 0.26f,
        modifier = modifier,
        content = content
    )
}

/** 圆形玻璃图标按钮复刻件（对应 LiquidGlassIconButton / GlassBackButton）。 */
@Composable
private fun LabGlassCircle(
    iconRes: Int,
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = CircleShape,
        fillDark = FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha),
        fillLight = Color.Transparent,
        blurDp = 2f,
        lensH = 12f,
        lensW = 24f,
        shadowRadiusDp = 0f,
        shadowOffsetYDp = 0f,
        shadowAlphaDark = 0f,
        shadowAlphaLight = 0f,
        innerRadiusDp = 6f,
        innerAlphaDark = 0.06f,
        innerAlphaLight = 0.5f,
        oldEdgeAlpha = 0.26f,
        modifier = modifier.size(44.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.onSurface,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** 弹窗面板静态预览复刻件（对应业务 V4/V3/V1 新玻璃外观：10dp 模糊 + 1.06 倍背景形变 + 深色 #26262A·80% / 浅色白 55% + 顶部 sheen）。 */
@Composable
private fun LabDialogPanelReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    kind: LabDialogKind,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = RoundedCornerShape(kind.cornerDp),
        fillDark = Color(0xFF26262A).copy(alpha = 0.80f),
        fillLight = Color.White.copy(alpha = 0.55f),
        blurDp = 10f,
        lensH = 0f,
        lensW = 0f,
        shadowRadiusDp = 28f,
        shadowOffsetYDp = 10f,
        shadowAlphaDark = 0.58f,
        shadowAlphaLight = 0.26f,
        optimizedShadowRadiusDp = 9f,
        optimizedShadowOffsetYDp = 3f,
        optimizedShadowAlphaDark = 0.22f,
        optimizedShadowAlphaLight = 0.08f,
        innerRadiusDp = 10f,
        innerAlphaDark = 0.10f,
        innerAlphaLight = 0.50f,
        oldEdgeAlpha = 0.34f,
        sheenAlpha = if (dark) 0.06f else 0.16f,
        modifier = modifier.fillMaxWidth().height(112.dp)
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                kind.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
            Text(
                "示例正文：对照面板边缘的上下高光与左右黑色窄阴影。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface.copy(alpha = 0.85f),
                lineHeight = 15.sp
            )
        }
    }
}

/** 底栏复刻件（对应 LiquidBottomBar：玻璃条胶囊 + 选中药丸 + 未选中药丸）。 */
@Composable
private fun LabBottomBarReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val labels = listOf("训练", "计划", "我的")
    val selected = 0
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = Capsule(),
        fillDark = FitDarkPalette.BarGlass.copy(alpha = FitDarkPalette.BarGlassAlpha),
        fillLight = Color(0xFFFAFAFA).copy(alpha = 0.4f),
        blurDp = 8f,
        lensH = 24f,
        lensW = 24f,
        shadowRadiusDp = 20f,
        shadowOffsetYDp = 3f,
        shadowAlphaDark = 0f,
        shadowAlphaLight = 0f,
        innerRadiusDp = 8f,
        innerAlphaDark = 0.06f,
        innerAlphaLight = 0.5f,
        oldEdgeAlpha = 0.30f,
        modifier = modifier.fillMaxWidth().height(64.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            labels.forEachIndexed { index, label ->
                val isSelected = index == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .background(
                            if (isSelected) {
                                if (dark) FitDarkPalette.BarPill.copy(FitDarkPalette.BarPillAlpha)
                                else Color.Black.copy(alpha = 0.1f)
                            } else {
                                Color.Transparent
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (dark) Color.White else Color.Black,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

/** 下拉触发胶囊复刻件（对应 GlassMenuDropdown 的 fitLiquidGlassSurface 配方）。 */
@Composable
private fun LabDropdownTriggerReplica(
    label: String,
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = Capsule(),
        fillDark = FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha),
        fillLight = Color.White.copy(alpha = 0.18f),
        blurDp = 4f,
        lensH = 12f,
        lensW = 20f,
        shadowRadiusDp = 8f,
        shadowOffsetYDp = 2f,
        shadowAlphaDark = 0.32f,
        shadowAlphaLight = 0.12f,
        optimizedShadowRadiusDp = 0f,
        optimizedShadowOffsetYDp = 0f,
        optimizedShadowAlphaDark = 0f,
        optimizedShadowAlphaLight = 0f,
        innerAlphaDark = 0.20f,
        innerAlphaLight = 0.50f,
        oldEdgeAlpha = 0.26f,
        modifier = modifier.fillMaxWidth().height(40.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurface,
            maxLines = 1
        )
    }
}

/** 下拉展开面板静态复刻件（对应业务「新下拉菜单」：250dp 宽 / 32dp 圆角 / 42dp 行高，10dp 模糊 + 深色 #2A2A2D·62% / 浅色白 58% + 顶部 sheen）。 */
@Composable
private fun LabDropdownPanelReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val items = listOf("最近编辑", "创建时间", "标题")
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = RoundedCornerShape(32.dp),
        fillDark = Color(0xFF2A2A2D).copy(alpha = 0.62f),
        fillLight = Color.White.copy(alpha = 0.58f),
        blurDp = 10f,
        lensH = 0f,
        lensW = 0f,
        shadowRadiusDp = 22f,
        shadowOffsetYDp = 8f,
        shadowAlphaDark = 0.45f,
        shadowAlphaLight = 0.18f,
        optimizedShadowRadiusDp = 9f,
        optimizedShadowOffsetYDp = 3f,
        optimizedShadowAlphaDark = 0.18f,
        optimizedShadowAlphaLight = 0.06f,
        innerRadiusDp = 8f,
        innerAlphaDark = 0.08f,
        innerAlphaLight = 0.48f,
        oldKyantDarkHighlight = true,
        oldEdgeAlpha = null,
        sheenAlpha = if (dark) 0.06f else 0.16f,
        modifier = modifier.fillMaxWidth().height(146.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(vertical = 10.dp)
        ) {
            items.forEachIndexed { index, item ->
                Row(
                    Modifier.fillMaxWidth().height(42.dp).padding(start = 10.dp, end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(Modifier.width(33.dp), contentAlignment = Alignment.CenterStart) {
                        if (index == 0) {
                            Text(
                                text = "✓",
                                color = colors.onSurface,
                                fontSize = 17.sp
                            )
                        }
                    }
                    Text(
                        text = item,
                        fontSize = 17.sp,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 更多菜单展开面板静态复刻件（对应 GlassMoreMenu 面板：模糊 10dp，深色 #2A2A2D·62% / 浅色白 58%）。 */
@Composable
private fun LabMorePanelReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val items = listOf("交换训练日", "分享计划", "恢复导入的计划")
    LabGlassReplica(
        dark = dark,
        optimized = optimized,
        recipe = recipe,
        shape = RoundedCornerShape(24.dp),
        fillDark = Color(0xFF26262A).copy(alpha = 0.88f),
        fillLight = Color.White.copy(alpha = 0.68f),
        blurDp = 10f,
        lensH = 12f,
        lensW = 12f,
        shadowRadiusDp = 22f,
        shadowOffsetYDp = 8f,
        shadowAlphaDark = 0.45f,
        shadowAlphaLight = 0.18f,
        optimizedShadowRadiusDp = 9f,
        optimizedShadowOffsetYDp = 3f,
        optimizedShadowAlphaDark = 0.18f,
        optimizedShadowAlphaLight = 0.06f,
        innerAlphaDark = 0.08f,
        innerAlphaLight = 0.48f,
        oldKyantDarkHighlight = true,
        oldEdgeAlpha = null,
        modifier = modifier.fillMaxWidth().height(118.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            items.forEach { item ->
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 深色实底控件的贴边高光：不采样背景（effects 为空，表面直接画实底色），
 * 只在优化版挂上旋转后的 kyant 贴边高光与两侧窄线阴影；原版保持纯实底无高光。
 */
@Composable
private fun Modifier.labSolidHighlightSurface(
    shape: Shape,
    fill: Color,
    recipe: HighlightLabRecipe,
    highlightEnabled: Boolean
): Modifier {
    val backdrop = LocalSurfaceBackdrop.current
    if (!highlightEnabled || backdrop == null) return this.background(fill, shape)
    return this
        .labSideLineShadow(shape, recipe)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {},
            highlight = { recipe.toHighlight() },
            shadow = null,
            innerShadow = null,
            onDrawSurface = { drawRect(fill) }
        )
}

/**
 * 搜索框胶囊复刻件：深色现用实底 #333337（无高光），优化版补上同款贴边高光；
 * 浅色玻璃配方同 GlassSearchField（模糊 4dp + 折射 16·26dp + 白 50%）。
 */
@Composable
private fun LabSearchReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(percent = 50)
    if (dark) {
        Box(
            modifier
                .height(44.dp)
                .fillMaxWidth()
                .background(FitDarkPalette.Field, shape)
                .labSolidHighlightSurface(shape, FitDarkPalette.Field, recipe, highlightEnabled = optimized)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                "搜索模板",
                style = MaterialTheme.typography.bodyMedium,
                color = FitDarkPalette.OnSurfaceVariant,
                maxLines = 1
            )
        }
    } else {
        LabGlassReplica(
            dark = false,
            optimized = optimized,
            recipe = recipe,
            shape = shape,
            fillDark = FitDarkPalette.Field,
            fillLight = Color.White.copy(alpha = 0.5f),
            blurDp = 4f,
            lensH = 16f,
            lensW = 26f,
            shadowRadiusDp = 0f,
            shadowOffsetYDp = 0f,
            shadowAlphaDark = 0f,
            shadowAlphaLight = 0f,
            oldEdgeAlpha = null,
            modifier = modifier.height(44.dp).fillMaxWidth()
        ) {
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                    "搜索模板",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }
    }
}

/** 输入框复刻件：深色现用纯色 #333337（无高光），优化版补上统一高光 + 左右窄黑影；浅色同 GlassInputField 玻璃底。 */
@Composable
private fun LabInputReplica(
    dark: Boolean,
    optimized: Boolean,
    recipe: HighlightLabRecipe,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape: Shape = if (dark) Capsule() else RoundedCornerShape(16.dp)
    val fieldContent: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "体重 (kg)",
                style = MaterialTheme.typography.labelSmall,
                color = if (dark) FitDarkPalette.OnSurfaceVariant else colors.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "例如 75.0",
                style = MaterialTheme.typography.bodyMedium,
                color = if (dark) FitDarkPalette.OnSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.55f)
            )
        }
    }
    if (dark) {
        Box(
            modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .background(FitDarkPalette.Field, shape)
                .labSolidHighlightSurface(shape, FitDarkPalette.Field, recipe, highlightEnabled = optimized)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            fieldContent()
        }
    } else {
        LabGlassReplica(
            dark = false,
            optimized = optimized,
            recipe = recipe,
            shape = shape,
            fillDark = FitDarkPalette.Field,
            fillLight = Color.White.copy(alpha = 0.5f),
            blurDp = 3f,
            lensH = 14f,
            lensW = 22f,
            shadowRadiusDp = 0f,
            shadowOffsetYDp = 0f,
            shadowAlphaLight = 0f,
            oldEdgeAlpha = null,
            modifier = modifier.fillMaxWidth().heightIn(min = 50.dp)
        ) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)) {
                fieldContent()
            }
        }
    }
}

/**
 * 优化版弹窗实机预览：全屏遮罩 + 居中玻璃面板（新配方高光）。
 * 动效照搬业务 V4/V3/V1 的几何节奏：触发按钮边缘先鼓出小液滴种子 → 沿按钮到屏幕中心方向脱离飞行 →
 * 边飞边以 ease-out 摊开成圆角面板（末段圆泡才收成面板圆角），弹簧过冲落定；关闭走逆过程缩回按钮。
 * 面板本体用新配方高光 + 两侧窄线阴影，业务弹窗零改动。
 */
@Composable
private fun LabHighlightDialogOverlay(
    dark: Boolean,
    kind: LabDialogKind,
    recipe: HighlightLabRecipe,
    backdrop: com.kyant.backdrop.Backdrop,
    anchor: Rect,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var panelSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    var closing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        progress.animateTo(
            1f,
            spring(dampingRatio = 0.76f, stiffness = 185f, visibilityThreshold = 0.0005f)
        )
    }

    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(
                    0f,
                    spring(dampingRatio = 0.80f, stiffness = 165f, visibilityThreshold = 0.0005f)
                )
                onDismiss()
            }
        }
    }

    val p = progress.value
    val panelW = panelSize.width.toFloat()
    val panelH = panelSize.height.toFloat()
    val hasMetrics = panelW > 1f && panelH > 1f && rootBounds.width > 1f
    val targetCenter = rootBounds.center
    val panelRect = Rect(
        targetCenter.x - panelW / 2f,
        targetCenter.y - panelH / 2f,
        targetCenter.x + panelW / 2f,
        targetCenter.y + panelH / 2f
    )
    val seedSize = with(density) { 36.dp.toPx() }
    val seed = if (hasMetrics && anchor.width > 1f && anchor.height > 1f) {
        labDialogSeed(anchor, panelRect, seedSize)
    } else {
        Rect(
            targetCenter.x - seedSize / 2f,
            targetCenter.y - seedSize / 2f,
            targetCenter.x + seedSize / 2f,
            targetCenter.y + seedSize / 2f
        )
    }
    val cornerPx = with(density) { kind.cornerDp.toPx() }
    val clampedP = p.coerceIn(0f, 1f)
    val morph = if (hasMetrics) {
        labDialogMorphRect(
            seed = seed,
            panel = panelRect,
            panelCornerPx = cornerPx,
            progress = p,
            cornerProgress = labSmoothstep(0.42f, 0.98f, clampedP),
            density = density.density
        )
    } else {
        null
    }
    val contentAlpha = labSmoothstep(0.62f, 0.90f, clampedP)
    val contentScale = 0.78f + 0.22f * labSmoothstep(0.52f, 0.98f, clampedP)
    val shape = if (morph != null) {
        RoundedCornerShape(with(density) { morph.radiusPx.toDp() })
    } else {
        RoundedCornerShape(kind.cornerDp)
    }
    val scrimTarget = if (dark) 0.45f else 0.28f

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() }
    ) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    alpha = scrimTarget * labSmoothstep(0.30f, 0.86f, progress.value)
                }
                .background(Color.Black)
                .clickable(onClick = dismiss)
        )
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val m = morph
                    if (hasMetrics && m != null && panelW > 1f && panelH > 1f) {
                        alpha = 1f
                        scaleX = m.width / panelW
                        scaleY = m.height / panelH
                        translationX = m.centerX - targetCenter.x
                        translationY = m.centerY - targetCenter.y
                    } else {
                        alpha = 0f
                    }
                }
                .onSizeChanged { panelSize = it }
                // 阴影画在玻璃外层，才不会被 drawBackdrop 的玻璃层盖掉。
                .labSideLineShadow(shape, recipe)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(10.dp.toPx())
                    },
                    highlight = { recipe.toHighlight() },
                    shadow = {
                        Shadow(
                            radius = 9.dp,
                            offset = DpOffset(0.dp, 3.dp),
                            color = Color.Black.copy(alpha = if (dark) 0.22f else 0.08f)
                        )
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 10.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) 0.10f else 0.50f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (dark) Color(0xFF26262A).copy(alpha = 0.80f)
                            else Color.White.copy(alpha = 0.55f)
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (dark) 0.06f else 0.16f),
                                    Color.White.copy(alpha = 0f)
                                ),
                                startY = 0f,
                                endY = size.height * 0.55f
                            )
                        )
                    }
                )
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = contentAlpha
                        scaleX = contentScale
                        scaleY = contentScale
                    }
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${kind.label} · 优化版高光",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface
                )
                Text(
                    text = "示例正文：这段文字用于对照弹窗面板的排版与边缘高光、左右窄阴影，两边文案完全相同。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface.copy(alpha = 0.85f),
                    lineHeight = 20.sp
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "关闭",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(percent = 50))
                            .clickable(onClick = dismiss)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private fun labSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 与业务 V4 相同的液滴种子：端点贴在按钮/卡片朝屏幕中心的那条边上。 */
private fun labDialogSeed(anchor: Rect, panel: Rect, seedSizePx: Float): Rect {
    val s = seedSizePx.coerceAtMost(min(anchor.width, anchor.height)).coerceAtLeast(1f)
    val half = s * 0.5f
    val dx = panel.center.x - anchor.center.x
    val dy = panel.center.y - anchor.center.y
    val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val ux = dx / dist
    val uy = dy / dist
    val halfW = anchor.width / 2f
    val halfH = anchor.height / 2f
    val tx = if (abs(ux) > 0.0001f) halfW / abs(ux) else Float.MAX_VALUE
    val ty = if (abs(uy) > 0.0001f) halfH / abs(uy) else Float.MAX_VALUE
    val reach = (min(tx, ty) - half).coerceAtLeast(0f)
    val cx = anchor.center.x + ux * reach
    val cy = anchor.center.y + uy * reach
    return Rect(cx - half, cy - half, cx + half, cy + half)
}

private data class LabDialogMorphRect(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val radiusPx: Float
)

/** 与业务 V4 [v4StandaloneMorphRect] 同一套几何：0→0.32 吐泡脱离，0.32→1 ease-out 飞向中心摊开成面板。 */
private fun labDialogMorphRect(
    seed: Rect,
    panel: Rect,
    panelCornerPx: Float,
    progress: Float,
    cornerProgress: Float,
    density: Float
): LabDialogMorphRect {
    val raw = progress.coerceAtLeast(0f)
    val settleT = raw.coerceIn(0f, 1f)
    val detachEnd = 0.32f
    val detach = labSmoothstep(0f, detachEnd, settleT)
    val exRaw = if (raw <= detachEnd) 0f else ((raw - detachEnd) / (1f - detachEnd)).coerceAtLeast(0f)
    val ex = if (exRaw <= 1f) 1f - (1f - exRaw) * (1f - exRaw) else exRaw
    val moveT = ex.coerceIn(0f, 1f)
    val cardW = panel.width.coerceAtLeast(1f)
    val cardH = panel.height.coerceAtLeast(1f)
    val seedMin = min(seed.width, seed.height).coerceAtLeast(1f)
    val dxDir = panel.center.x - seed.center.x
    val dyDir = panel.center.y - seed.center.y
    val dist = sqrt(dxDir * dxDir + dyDir * dyDir).coerceAtLeast(1f)
    val detachTravel = min(42f * density, dist * 0.36f)
    val detachedCx = seed.center.x + dxDir / dist * detachTravel * detach
    val detachedCy = seed.center.y + dyDir / dist * detachTravel * detach
    val bubbleW = (seedMin * 0.42f) + (seedMin * 0.96f - seedMin * 0.42f) * detach
    val bubbleH = bubbleW * (1f + 0.08f * detach)
    val width = (bubbleW + (cardW - bubbleW) * ex).coerceAtLeast(1f)
    val height = (bubbleH + (cardH - bubbleH) * ex).coerceAtLeast(1f)
    val cx = detachedCx + (panel.center.x - detachedCx) * moveT
    val travelDir = if (panel.center.y >= seed.center.y) 1f else -1f
    val dip = travelDir * min(6f * density, abs(panel.center.y - seed.center.y) * 0.08f) *
        sin(PI.toFloat() * moveT)
    val cy = detachedCy + (panel.center.y - detachedCy) * moveT + dip
    val cp = cornerProgress.coerceIn(0f, 1f)
    val corners = panelCornerPx + cardW * 0.48f * (1f - cp)
    val finalRadius = min(cardH / 2f, corners)
    val bubbleRadius = min(bubbleW, bubbleH) / 2f
    val radius = (bubbleRadius + (finalRadius - bubbleRadius) * cp)
        .coerceIn(0f, min(width, height) / 2f)
    return LabDialogMorphRect(cx, cy, width, height, radius)
}
