package com.fitnote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.InteractiveHighlight
import com.fitnote.app.ui.components.LiquidBottomBar
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.theme.FitNoteTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import ui.feice.mochi.theme.MochiColorScheme
import ui.feice.mochi.theme.PaletteStyle
import ui.feice.mochi.theme.darkColorScheme

/**
 * 独立的「深色可读性」对照 Demo 页（仅调试包「更多 → 调试 → 深色可读性」可见）。
 *
 * - 整页固定在深色下预览（内层再包一层 FitNoteTheme(darkTheme = true)），不受系统浅色/深色影响；
 * - 每个控件组紧挨着放「现状」（当前 FitNote 深色）与「改版」（mochi 组件库深色设计）：小控件左右并排，大控件整宽上下；
 * - 改版色值取自手机上「麻薯 Mochi Demo」深色模式的实拍截图（逐像素采样，见 MochiRealDark）：
 *   画布 #131316、卡片 #222225、输入框 #333337、主色 #3F8FF7 配白字、Tonal #343438 配白字、
 *   弹窗玻璃 #2A2A2C、弹窗按钮 #4A4A4C、底栏玻璃 #434347 + 选中药丸 #2C2C2F、次文字 #95959B、危险红 #EB534E；
 * - mochi 的纯色组件没有描边（只有 Outlined 按钮与分隔线），改版一律不画边框；
 * - 全部为 Demo 页内独立实现，不改动任何业务组件与正式页面。
 */
@Composable
fun DarkReadabilityDemoScreen(onBack: () -> Unit) {
    var dialogRequest by remember { mutableStateOf<DarkDemoDialogRequest?>(null) }
    var formName by remember { mutableStateOf("卧推") }
    val pageBackdrop = rememberLayerBackdrop()
    // 改版配色：按手机麻薯 Mochi Demo 深色实拍取色生成
    val cs = remember { mochiRealDarkScheme() }

    FitNoteTheme(darkTheme = true) {
        Box(
            Modifier
                .fillMaxSize()
                .background(cs.background)
                .testTag("dark-readability-demo-root")
        ) {
            // 录制整页（黑色环境底 + 所有滚动内容）作为弹窗玻璃的采样层；内容本身不使用 pageBackdrop，避免自采样。
            Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
                DarkDemoScene(canvas = cs.background, modifier = Modifier.matchParentSize())
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 56.dp)
                ) {
                    ProfileBackHeader("深色可读性", onBack)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        DarkDemoIntroCard(cs)
                        DarkDemoTokensSection(cs)
                        DarkDemoTypographySection(cs)
                        DarkDemoBottomBarSection(cs)
                        DarkDemoDialogSection(cs, onOpen = { dialogRequest = it })
                        DarkDemoButtonsSection(cs)
                        DarkDemoDropdownSection(cs)
                        DarkDemoInputSection(cs, formName, { formName = it })
                        DarkDemoFooterNote(cs)
                    }
                }
            }

            val request = dialogRequest
            if (request != null) {
                DarkDemoDialogOverlay(
                    request = request,
                    cs = cs,
                    backdrop = pageBackdrop,
                    name = formName,
                    onNameChange = { formName = it },
                    onDismiss = { dialogRequest = null }
                )
            }
        }
    }
}

// ───────────────────────── 现状（当前 FitNote 深色，仅用于对照） ─────────────────────────

private object DarkDemoCurrent {
    val Surface = Color(0xFF1C1C1E)
    val OnSurface = Color(0xFFF5F8FF)
    val Secondary = Color(0xFFA7B2C3)
    val Tertiary = Color(0xFF808896)
    val SurfaceVariant = Color(0xFF222B39)
    val Primary = Color(0xFF5AB2FF)
}

// ───────────────────────── 改版：手机「麻薯 Mochi Demo」深色实拍取色 ─────────────────────────

private object MochiRealDark {
    val Canvas = Color(0xFF131316)          // 页面底色
    val Card = Color(0xFF222225)            // 分组卡片
    val Field = Color(0xFF333337)           // 卡片里的胶囊输入框填充
    val Tonal = Color(0xFF343438)           // Tonal 按钮 / 分段控件底
    val Pill = Color(0xFF444448)            // 卡片上的胶囊触发按钮
    val MenuPanel = Color(0xFF2B2B2D)       // 下拉菜单面板（厚玻璃）
    val DialogPanel = Color(0xFF2A2A2C)     // 警告框面板（厚玻璃）
    val DialogButton = Color(0xFF4A4A4C)    // 警告框普通按钮
    val BarGlass = Color(0xFF434347)        // 玻璃底栏
    val BarIndicator = Color(0xFF2C2C2F)    // 底栏选中药丸
    val Primary = Color(0xFF3F8FF7)         // 主色（蓝）
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceVariant = Color(0xFF95959B)
    val Error = Color(0xFFEB534E)
    val Divider = Color(0xFF3A3A3E)
}

/**
 * 第三版改版（深色混合方案，仅深色模式）：以 FitNote 原版玻璃外观为底，向手机麻薯实拍灰靠一点。
 * - 文字层级 + 卡片：直接照手机麻薯实拍（卡片 #222225、纯白 / #95959B / 鲜蓝 #3F8FF7）；
 * - 底栏：原版玻璃机制 + 麻薯灰调暗（#4E4E53·40%），选中药丸白色 22% 提亮；
 * - 弹窗：原版玻璃弹窗 tint 往麻薯灰抬到 #26262A·80%；
 * - 按钮 / 下拉：保留原版结构与玻璃，底色 / 面板叠加一点底栏那种灰 #343438 / #222225；
 * - 输入框：直接用手机麻薯改版（#333337 胶囊），不加亮边；
 * - 边框：底栏 / 弹窗 / 按钮 / 下拉 / 菜单统一用 glassEdgeHighlight 的上下极浅内收高光，左右不画线，弹窗内按钮不加。
 */
private object DarkHybrid {
    // 底栏：亮度再降 20%（#626268 → #4E4E53），透明度降到 40% 让底更透
    val BarGlass = Color(0xFF4E4E53)
    const val BarGlassAlpha = 0.40f
    val BarPill = Color(0xFFFFFFFF)
    const val BarPillAlpha = 0.22f
    val DialogTint = Color(0xFF26262A)
    const val DialogTintAlpha = 0.80f
    val ButtonSurface = Color(0xFF343438)
    const val ButtonSurfaceAlpha = 0.62f
    val DialogButton = Color(0xFF343438)
    const val DialogButtonAlpha = 0.58f
    val MenuPanel = Color(0xFF222225)
    const val MenuPanelAlpha = 0.64f
}

/**
 * 玻璃内收极浅高光边（替代整圈均匀描边）：
 * - 只画上、下两条很浅的亮线，用 Brush.horizontalGradient（两端透明 → 中间白色 α≈0.25–0.30 → 两端透明）；
 * - 线条 0.75dp，并从轮廓往内缩 1dp 描，形成贴着内壁的「收回去」内反光感，不会在边缘鼓起；
 * - 左右两侧不画任何线；圆形（circular = true）沿圆的内壁上下两段弧描边；
 * - 不再叠加亮芯，保持很浅很细的一层。
 */
private fun Modifier.glassEdgeHighlight(
    shape: Shape,
    alpha: Float = 0.28f,
    lineHeight: Dp = 0.75.dp,
    circular: Boolean = false,
    inset: Dp = 1.dp
): Modifier = drawWithContent {
    drawContent()
    val outline = shape.createOutline(size, layoutDirection, this)
    val clip = Path().apply { addOutline(outline) }
    clipPath(clip) {
        val w = size.width
        val h = size.height
        val t = lineHeight.toPx()
        val inPx = inset.toPx()
        val mainBrush = Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0f),
            0.10f to Color.White.copy(alpha = alpha * 0.10f),
            0.24f to Color.White.copy(alpha = alpha * 0.40f),
            0.38f to Color.White.copy(alpha = alpha * 0.78f),
            0.50f to Color.White.copy(alpha = alpha),
            0.62f to Color.White.copy(alpha = alpha * 0.78f),
            0.76f to Color.White.copy(alpha = alpha * 0.40f),
            0.90f to Color.White.copy(alpha = alpha * 0.10f),
            1f to Color.White.copy(alpha = 0f),
            startX = 0f,
            endX = w
        )
        if (circular) {
            // 圆形：沿圆内壁的上、下两段弧描细亮线
            val arcInset = inPx + t / 2f
            val topLeft = Offset(arcInset, arcInset)
            val arcSize = Size(w - arcInset * 2f, h - arcInset * 2f)
            drawArc(mainBrush, 180f, 180f, false, topLeft, arcSize, style = Stroke(t))
            drawArc(mainBrush, 0f, 180f, false, topLeft, arcSize, style = Stroke(t))
        } else {
            // 胶囊 / 圆角矩形：上、下两条水平亮线往内缩 1dp 描，贴内壁
            drawRect(mainBrush, Offset(inPx, inPx), Size(w - inPx * 2f, t))
            drawRect(mainBrush, Offset(inPx, h - inPx - t), Size(w - inPx * 2f, t))
        }
    }
}

private fun mochiRealDarkScheme(): MochiColorScheme {
    val base = darkColorScheme(keyColor = MochiRealDark.Primary, style = PaletteStyle.TonalSpot)
    return base.copy(
        background = MochiRealDark.Canvas,
        onBackground = MochiRealDark.OnSurface,
        surface = MochiRealDark.Canvas,
        onSurface = MochiRealDark.OnSurface,
        surfaceDim = MochiRealDark.Canvas,
        surfaceContainerLowest = Color(0xFF0E0E11),
        surfaceContainerLow = Color(0xFF1B1B1E),
        surfaceContainer = MochiRealDark.Card,
        surfaceContainerHigh = MochiRealDark.MenuPanel,
        surfaceContainerHighest = MochiRealDark.Tonal,
        surfaceBright = MochiRealDark.Tonal,
        primary = MochiRealDark.Primary,
        onPrimary = MochiRealDark.OnSurface,
        secondary = Color(0xFFC7C7CC),
        onSecondary = Color(0xFF2A2A2D),
        secondaryContainer = MochiRealDark.Tonal,
        onSecondaryContainer = MochiRealDark.OnSurface,
        surfaceVariant = MochiRealDark.Field,
        onSurfaceVariant = MochiRealDark.OnSurfaceVariant,
        outline = Color(0xFF8E8E93),
        outlineVariant = MochiRealDark.Divider,
        error = MochiRealDark.Error,
        onError = Color(0xFFFFFFFF),
        errorContainer = Color(0xFF4A1F1D),
        onErrorContainer = Color(0xFFFFDAD6)
    )
}

private val DarkDemoTabs = listOf(
    LiquidTab("calendar", "日历", R.drawable.ic_tab_calendar),
    LiquidTab("templates", "模板", R.drawable.ic_tab_template),
    LiquidTab("actions", "动作", R.drawable.ic_tab_action),
    LiquidTab("stats", "统计", R.drawable.ic_tab_stats),
    LiquidTab("profile", "备份", R.drawable.ic_tab_backup)
)

private data class DarkDemoDialogRequest(val kind: Int, val enhanced: Boolean)

private fun Color.hexRgb(): String = "%06X".format(toArgb() and 0xFFFFFF)

// ───────────────────────── 页头 / 场景 / 通用小组件 ─────────────────────────

@Composable
private fun DarkDemoScene(canvas: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRect(canvas)
            val r1 = size.width * 0.8f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF10375E).copy(alpha = 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.05f),
                    radius = r1
                ),
                radius = r1,
                center = Offset(size.width * 0.85f, size.height * 0.05f)
            )
            val r2 = size.width * 0.85f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0A3D4A).copy(alpha = 0.45f), Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.62f),
                    radius = r2
                ),
                radius = r2,
                center = Offset(size.width * 0.08f, size.height * 0.62f)
            )
        }
    )
}

/** 迷你采样层：给液态玻璃控件/底栏提供确定性的深色底（黑底 + 右侧冷蓝光块），不让玻璃采到空环境。 */
@Composable
private fun DarkDemoMiniScene(modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRect(Color.Black)
            drawRect(
                color = Color(0xFF10375E).copy(alpha = 0.4f),
                topLeft = Offset(size.width * 0.45f, 0f),
                size = Size(size.width * 0.6f, size.height)
            )
            drawRect(
                color = Color(0xFF0A3D4A).copy(alpha = 0.35f),
                topLeft = Offset(0f, size.height * 0.55f),
                size = Size(size.width * 0.5f, size.height * 0.5f)
            )
        }
    )
}

@Composable
private fun DarkDemoBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            DarkDemoMiniScene(Modifier.matchParentSize())
        }
        CompositionLocalProvider(
            LocalSurfaceBackdrop provides backdrop,
            LocalGlassBackdrop provides backdrop
        ) {
            Box(content = content)
        }
    }
}

@Composable
private fun DarkDemoSectionHeader(cs: MochiColorScheme, index: String, title: String, desc: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(cs.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(index, color = cs.onPrimaryContainer, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
        }
        Text(desc, fontSize = 13.sp, lineHeight = 19.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun DarkDemoCard(
    cs: MochiColorScheme,
    modifier: Modifier = Modifier,
    fill: Color = cs.surfaceContainer,
    borderColor: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun DarkDemoPairLabel(cs: MochiColorScheme, text: String, enhanced: Boolean) {
    val bg = if (enhanced) cs.secondaryContainer else Color(0xFF2A2A2C)
    val fg = if (enhanced) cs.onSecondaryContainer else DarkDemoCurrent.Secondary
    Text(
        text,
        Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun DarkDemoIntroCard(cs: MochiColorScheme) {
    DarkDemoCard(cs) {
        Text("深色可读性对照 · 独立沙盒", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = cs.onSurface)
        Text(
            "本页固定在深色下预览，不改任何业务组件和正式页面。\n" +
                "每组先放「现状」（当前 FitNote 深色样式），紧接「改版」（第三版深色混合方案，仅深色模式）：" +
                "文字层级与卡片直接照手机「麻薯 Mochi Demo」深色实拍（#222225 卡片、纯白 / #95959B / 鲜蓝 #3F8FF7）；" +
                "底栏综合原版与麻薯灰玻璃，亮度再降 20% 并更透（#4E4E53·40%），选中白色药丸提亮；" +
                "弹窗 tint 往麻薯灰抬一点；按钮、下拉在原版基础上叠一点底栏灰 #343438 / #222225；输入框直接用麻薯改版（不加亮边）；" +
                "底栏 / 弹窗 / 按钮 / 下拉统一用玻璃内收极浅高光（0.75dp、内缩 1dp、中间白 α≈0.26–0.30、两端透明，圆形沿圆弧描边，左右不画线）；弹窗内按钮不加高光。",
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = cs.onSurfaceVariant
        )
    }
}

// ───────────────────────── A. 改版深色色板（mochi 实时生成） ─────────────────────────

@Composable
private fun DarkDemoTokensSection(cs: MochiColorScheme) {
    DarkDemoSectionHeader(
        cs,
        "A",
        "改版深色色板（手机麻薯实拍 + 混合色）",
        "前 15 个色值从手机「麻薯 Mochi Demo」深色模式截图上逐像素采样；最后 5 个是本版深色混合方案新增：" +
            "底栏 #4E4E53·40%（亮度再降 20%、更透）、选中药丸白色 22%、弹窗/按钮/菜单在原版基础上叠一点灰；高光一律极浅内收（内缩 1dp、白 α≈0.26–0.30），弹窗内按钮与输入框不加高光。"
    )
    DarkDemoCard(cs) {
        val tokens = listOf(
            "background 画布" to MochiRealDark.Canvas,
            "surfaceContainer 卡片" to MochiRealDark.Card,
            "surfaceVariant 输入框" to MochiRealDark.Field,
            "surfaceContainerHigh 菜单" to MochiRealDark.MenuPanel,
            "Tonal 按钮底" to MochiRealDark.Tonal,
            "胶囊触发按钮" to MochiRealDark.Pill,
            "primary 主色" to MochiRealDark.Primary,
            "弹窗玻璃面板" to MochiRealDark.DialogPanel,
            "弹窗普通按钮" to MochiRealDark.DialogButton,
            "底栏玻璃" to MochiRealDark.BarGlass,
            "底栏选中药丸" to MochiRealDark.BarIndicator,
            "onSurface 主文字" to MochiRealDark.OnSurface,
            "onSurfaceVariant 次文字" to MochiRealDark.OnSurfaceVariant,
            "error 危险红" to MochiRealDark.Error,
            "分隔线" to MochiRealDark.Divider,
            "底栏混合灰 40%" to DarkHybrid.BarGlass,
            "底栏选中药丸 白22%" to DarkHybrid.BarPill,
            "弹窗混合灰 80%" to DarkHybrid.DialogTint,
            "按钮混合灰 62%" to DarkHybrid.ButtonSurface,
            "菜单玻璃 tint 64%" to DarkHybrid.MenuPanel
        )
        tokens.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, color) ->
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(color)
                        )
                        Text(name, color = cs.onSurface, fontSize = 10.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                        Text("#${color.hexRgb()}", color = cs.onSurfaceVariant, fontSize = 10.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ───────────────────────── 1. 文字层级 ─────────────────────────

@Composable
private fun DarkDemoTypographySection(cs: MochiColorScheme) {
    DarkDemoSectionHeader(
        cs,
        "1",
        "文字层级",
        "同样的字放在深色卡片上：现状有三套灰（onSurface / #A7B2C3 / #808896），末档偏暗，卡片 #1C1C1E 贴黑底层级弱；" +
            "改版照手机麻薯：卡片换成 #222225，标题/正文纯白，说明文字 #95959B，链接与强调用鲜蓝 #3F8FF7（不是浅蓝）。"
    )
    DarkDemoPairLabel(cs, "现状（当前深色）", false)
    DarkDemoCard(cs, fill = DarkDemoCurrent.Surface) {
        Text("背 + 后束 + 三头", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = DarkDemoCurrent.OnSurface)
        Text("一套适合二分化或三分化的训练计划", fontSize = 15.sp, color = DarkDemoCurrent.OnSurface)
        Text("Lucien · 9 个动作 · 24 组", fontSize = 13.sp, color = DarkDemoCurrent.Secondary)
        Text("浏览 29 · 下载 0", fontSize = 12.sp, color = DarkDemoCurrent.Tertiary)
        Text("查看详情 →", fontSize = 15.sp, color = DarkDemoCurrent.Primary)
        Text("↑ 辅助文字 #808896，和次级文字亮度差很小", fontSize = 11.sp, color = DarkDemoCurrent.Tertiary)
    }
    DarkDemoPairLabel(cs, "改版（麻薯卡片 + 文字层级）", true)
    DarkDemoCard(cs) {
        Text("背 + 后束 + 三头", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
        Text("一套适合二分化或三分化的训练计划", fontSize = 15.sp, color = cs.onSurface)
        Text("Lucien · 9 个动作 · 24 组", fontSize = 13.sp, color = cs.onSurfaceVariant)
        Text("浏览 29 · 下载 0", fontSize = 12.sp, color = cs.onSurfaceVariant)
        Text("查看详情 →", fontSize = 15.sp, color = cs.primary)
        Text("↑ onSurface / onSurfaceVariant 两档 + primary 强调，无描边", fontSize = 11.sp, color = cs.onSurfaceVariant)
    }
}

// ───────────────────────── 2. 底部导航栏 ─────────────────────────

@Composable
private fun DarkDemoBottomBarSection(cs: MochiColorScheme) {
    var currentIndex by remember { mutableIntStateOf(0) }
    var newIndex by remember { mutableIntStateOf(0) }
    DarkDemoSectionHeader(
        cs,
        "2",
        "底部导航栏",
        "现状玻璃底色 #121212·40% 叠在纯黑上几乎等于黑，选中药丸只有 10% 白，还带一圈亮边。" +
            "改版综合两者（仅深色）：原版玻璃机制保留，容器 #4E4E53·40%，亮度再降 20% 且更透；" +
            "选中药丸是提亮的白色 22%（选中更亮），选中图标文字鲜蓝 #3F8FF7、未选中纯白；" +
            "边框是极浅内收高光：上下两条 0.75dp 细线、内缩 1dp 贴内壁（中间最亮但仅白 α0.30、向两端渐隐，左右不画线）。"
    )
    DarkDemoPairLabel(cs, "现状（当前 LiquidBottomBar）", false)
    DarkDemoBottomBarFrame(cs, enhanced = false, selected = currentIndex, onSelect = { currentIndex = it })
    DarkDemoPairLabel(cs, "改版（更白更透 + 上下渐变高光）", true)
    DarkDemoBottomBarFrame(cs, enhanced = true, selected = newIndex, onSelect = { newIndex = it })
}

@Composable
private fun DarkDemoBottomBarFrame(
    cs: MochiColorScheme,
    enhanced: Boolean,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(132.dp)
            .clip(shape)
    ) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            DarkDemoBarSampleScene(Modifier.matchParentSize())
        }
        if (!enhanced) {
            LiquidBottomBar(
                backdrop = backdrop,
                tabs = DarkDemoTabs,
                selectedIndex = selected,
                onSelect = onSelect,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .height(72.dp),
                pillEnabled = true,
                useBackdrop = true,
                dark = true
            )
        } else {
            // 改版：原版 LiquidBottomBar 玻璃引擎 + 更白更透的容器 + 提亮药丸 + 上下切面渐变高光（无整圈描边）
            LiquidBottomBar(
                backdrop = backdrop,
                tabs = DarkDemoTabs,
                selectedIndex = selected,
                onSelect = onSelect,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .height(72.dp)
                    .glassEdgeHighlight(Capsule(), alpha = 0.30f),
                pillEnabled = true,
                useBackdrop = true,
                dark = true,
                containerColorOverride = DarkHybrid.BarGlass.copy(alpha = DarkHybrid.BarGlassAlpha),
                pillColorOverride = DarkHybrid.BarPill.copy(alpha = DarkHybrid.BarPillAlpha),
                rimHighlight = false
            )
        }
    }
}

@Composable
private fun DarkDemoBarSampleScene(modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFF0B1B2E), Color(0xFF000000))))) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C1C1E)))
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF14324F)))
            }
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF2A2A2C)))
        }
    }
}

// ───────────────────────── 3. V1 / V2 弹窗 ─────────────────────────

@Composable
private fun DarkDemoDialogSection(cs: MochiColorScheme, onOpen: (DarkDemoDialogRequest) -> Unit) {
    DarkDemoSectionHeader(
        cs,
        "3",
        "V1 / V2 弹窗",
        "点按钮打开弹窗看实效果。现状玻璃 tint #161616·58% 叠在深色页面上就是一块没边界的黑。" +
            "改版综合两者（仅深色）：原版玻璃弹窗 + 往麻薯灰抬到 #26262A·80%；" +
            "边框不用整圈描边，改成上下两条极浅的内收高光（内缩 1dp、中间白 α≈0.30、两端透明），左右两侧没有亮线；" +
            "弹窗内按钮不加高光，只叠加一点底栏灰 #343438；输入框直接用麻薯改版，也不加亮边。"
    )
    DarkDemoPairLabel(cs, "现状（当前弹窗玻璃）", false)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DarkDemoCurrentTrigger("V1 表单弹窗", modifier = Modifier.weight(1f)) {
            onOpen(DarkDemoDialogRequest(kind = 1, enhanced = false))
        }
        DarkDemoCurrentTrigger("V2 删除弹窗", modifier = Modifier.weight(1f)) {
            onOpen(DarkDemoDialogRequest(kind = 2, enhanced = false))
        }
    }
    DarkDemoPairLabel(cs, "改版（原版弹窗 + 一点灰 + 上下渐变高光）", true)
    DarkDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DarkDemoHybridGlassButton(
                text = "V1 表单弹窗",
                tint = DarkDemoCurrent.Primary,
                onClick = { onOpen(DarkDemoDialogRequest(kind = 1, enhanced = true)) },
                modifier = Modifier.weight(1f)
            )
            DarkDemoHybridGlassButton(
                text = "V2 删除弹窗",
                tint = DarkDemoCurrent.Primary,
                onClick = { onOpen(DarkDemoDialogRequest(kind = 2, enhanced = true)) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DarkDemoCurrentTrigger(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(Color(0xFF1C1C22))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = DarkDemoCurrent.OnSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun DarkDemoDialogOverlay(
    request: DarkDemoDialogRequest,
    cs: MochiColorScheme,
    backdrop: Backdrop,
    name: String,
    onNameChange: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val enhanced = request.enhanced
    val shape = RoundedCornerShape(28.dp)
    // 改版：原版玻璃弹窗 + 往手机麻薯面板灰 #2A2A2C 抬一点（#26262A·80%），保留原版描边
    val hybridGlass = DarkHybrid.DialogTint.copy(alpha = DarkHybrid.DialogTintAlpha)
    val tint = if (enhanced) hybridGlass else Color(0xFF161616).copy(alpha = 0.58f)
    // 现状保持原版 1.5dp·白 8%；改版不用整圈描边，改用上下渐变高光（glassEdgeHighlight）
    val rim = Color.White.copy(alpha = 0.08f)
    // 现状 45%；改版略深一点让玻璃层次出来
    val scrimAlpha = if (enhanced) 0.48f else 0.45f

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = scrimAlpha))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("dark-demo-dialog-overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(horizontal = 26.dp)
                .fillMaxWidth()
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(4.dp.toPx())
                    },
                    highlight = { null },
                    onDrawSurface = { drawRect(tint) }
                )
                .then(
                    if (enhanced) Modifier.glassEdgeHighlight(shape = shape, alpha = 0.30f)
                    else Modifier.border(1.5.dp, rim, shape)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 20.dp, vertical = 22.dp)
                .testTag(if (enhanced) "dark-demo-dialog-new" else "dark-demo-dialog-current"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (request.kind == 1) {
                Text(
                    "添加备注",
                    color = if (enhanced) cs.onSurface else DarkDemoCurrent.OnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                if (enhanced) {
                    DarkDemoMochiInputField(
                        cs = cs,
                        value = name,
                        onValueChange = onNameChange,
                        placeholder = "写点什么",
                        supporting = "最多 20 个字",
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    DarkDemoCurrentInputField(
                        value = name,
                        onValueChange = onNameChange,
                        label = "备注",
                        placeholder = "写点什么",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (enhanced) {
                        DarkDemoHybridDialogAction("取消", cs, DarkDemoDialogActionRole.Cancel, Modifier.weight(1f), onDismiss)
                        DarkDemoHybridDialogAction("保存", cs, DarkDemoDialogActionRole.Primary, Modifier.weight(1f), onDismiss)
                    } else {
                        DarkDemoCurrentDialogAction("取消", destructive = false, filled = false, modifier = Modifier.weight(1f), onClick = onDismiss)
                        DarkDemoCurrentDialogAction("保存", destructive = false, filled = true, modifier = Modifier.weight(1f), onClick = onDismiss)
                    }
                }
            } else {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF93000A).copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = null,
                        tint = Color(0xFFFF6B6B),
                        modifier = Modifier.size(24.dp)
                    )
                }
                Text(
                    "删除这条记录？",
                    color = if (enhanced) cs.onSurface else DarkDemoCurrent.OnSurface,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "删除后无法恢复，确定要继续吗？",
                    color = if (enhanced) cs.onSurfaceVariant else DarkDemoCurrent.Secondary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (enhanced) {
                        DarkDemoHybridDialogAction("取消", cs, DarkDemoDialogActionRole.Cancel, Modifier.weight(1f), onDismiss)
                        DarkDemoHybridDialogAction("删除", cs, DarkDemoDialogActionRole.Destructive, Modifier.weight(1f), onDismiss)
                    } else {
                        DarkDemoCurrentDialogAction("取消", destructive = false, filled = false, modifier = Modifier.weight(1f), onClick = onDismiss)
                        DarkDemoCurrentDialogAction("删除", destructive = true, filled = true, modifier = Modifier.weight(1f), onClick = onDismiss)
                    }
                }
            }
        }
    }
}

private enum class DarkDemoDialogActionRole { Cancel, Primary, Destructive }

/** 改版弹窗按钮：原版胶囊 + 蓝/红字，不加高光；底色从 #121212·42% 叠成一点底栏灰 #343438·58%。 */
@Composable
private fun DarkDemoHybridDialogAction(
    label: String,
    cs: MochiColorScheme,
    role: DarkDemoDialogActionRole,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    val bg = DarkHybrid.DialogButton.copy(alpha = DarkHybrid.DialogButtonAlpha)
    val fg: Color = when (role) {
        DarkDemoDialogActionRole.Primary -> DarkDemoCurrent.Primary
        DarkDemoDialogActionRole.Destructive -> cs.error
        DarkDemoDialogActionRole.Cancel -> cs.onSurface
    }
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** 现状弹窗按钮（保持原样用于对照）。 */
@Composable
private fun DarkDemoCurrentDialogAction(
    label: String,
    destructive: Boolean,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    val bg = Color(0xFF121212).copy(alpha = 0.42f)
    val fg = when {
        filled && destructive -> DarkDemoCurrent.Primary.copy(red = 1f, green = 0.42f, blue = 0.42f)
        filled -> DarkDemoCurrent.Primary
        else -> DarkDemoCurrent.OnSurface
    }
    val borderColor = Color.White.copy(alpha = if (filled) 0.10f else 0.06f)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

// ───────────────────────── 4. 按钮 ─────────────────────────

@Composable
private fun DarkDemoButtonsSection(cs: MochiColorScheme) {
    DarkDemoSectionHeader(
        cs,
        "4",
        "按钮",
        "左边现状：玻璃按钮只是 #121212·42% + 蓝字/白字，主次区分弱。" +
            "右边改版（仅深色）：沿用原版液体玻璃按钮（vibrancy + blur 2dp + lens 12/24、按压放大吸附），" +
            "surface 从 #121212·42% 叠一点底栏灰到 #343438·62%，文字仍是原版的蓝字 / 白字 / 禁用 45% 透明；" +
            "边框改成上下两条极浅内收高光（0.75dp、内缩 1dp、中间白 α0.26、两端透明），左右两侧不画亮线，图标圆钮沿圆弧描边。"
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkDemoPairLabel(cs, "现状", false)
            DarkDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LiquidGlassButton(text = "保存", onClick = {}, tint = DarkDemoCurrent.Primary)
                    LiquidGlassButton(text = "取消", onClick = {})
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        LiquidGlassButton(text = "小号", onClick = {}, tint = DarkDemoCurrent.Primary, compact = true)
                        LiquidGlassButton(text = "禁用", onClick = {}, enabled = false, tint = DarkDemoCurrent.Primary, compact = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LiquidGlassIconButton(
                            iconRes = R.drawable.ic_add,
                            contentDescription = "添加",
                            onClick = {},
                            tint = DarkDemoCurrent.Primary,
                            size = 44.dp
                        )
                        LiquidGlassIconButton(
                            iconRes = R.drawable.ic_check,
                            contentDescription = "完成",
                            onClick = {},
                            size = 44.dp
                        )
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkDemoPairLabel(cs, "改版（原版按钮 + 一点灰）", true)
            DarkDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DarkDemoHybridGlassButton(text = "保存", onClick = {}, tint = DarkDemoCurrent.Primary)
                    DarkDemoHybridGlassButton(text = "取消", onClick = {})
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DarkDemoHybridGlassButton(text = "小号", onClick = {}, tint = DarkDemoCurrent.Primary, compact = true)
                        DarkDemoHybridGlassButton(text = "禁用", onClick = {}, enabled = false, tint = DarkDemoCurrent.Primary, compact = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DarkDemoHybridGlassIconButton(
                            iconRes = R.drawable.ic_add,
                            contentDescription = "添加",
                            onClick = {},
                            tint = DarkDemoCurrent.Primary,
                            size = 44.dp
                        )
                        DarkDemoHybridGlassIconButton(
                            iconRes = R.drawable.ic_check,
                            contentDescription = "完成",
                            onClick = {},
                            size = 44.dp
                        )
                    }
                }
            }
        }
    }
}

/** 改版玻璃按钮：原版 LiquidGlassButton 的玻璃引擎与按压手感，surface 从 #121212·42% 叠一点底栏灰到 #343438·62%。 */
@Composable
private fun DarkDemoHybridGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    compact: Boolean = false
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val isSurface = tint != null
    val surfaceColor = DarkHybrid.ButtonSurface.copy(alpha = DarkHybrid.ButtonSurfaceAlpha)
    val textColor = tint ?: Color(0xFFF5F8FF)
    val animationScope = androidx.compose.runtime.rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val glass = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { Capsule() },
            effects = {
                vibrancy()
                blur(2.dp.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())
            },
            // 不用整圈高光描边，改由外层 glassEdgeHighlight 画上下两条渐变亮线
            highlight = { null },
            layerBlock = if (enabled) {
                {
                    val progress = interactiveHighlight.pressProgress
                    val targetScale = minOf(1.08f, 1f + 2f * 6.dp.toPx() / size.width.coerceAtLeast(1f))
                    val scale = 1f + (targetScale - 1f) * progress
                    scaleX = scale
                    scaleY = scale
                }
            } else null,
            onDrawSurface = {
                if (isSurface) drawRect(surfaceColor)
            }
        )
    } else {
        Modifier.background(if (isSurface) surfaceColor else Color.Transparent, Capsule())
    }
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .then(glass)
            .glassEdgeHighlight(Capsule(), alpha = 0.26f)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .then(
                if (enabled) Modifier.then(interactiveHighlight.modifier).then(interactiveHighlight.gestureModifier)
                else Modifier
            )
            .then(
                if (compact) Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                else Modifier.height(48.dp).padding(horizontal = 16.dp)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text,
            color = textColor,
            fontWeight = if (isSurface) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (compact) 13.sp else 15.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/** 改版玻璃图标圆钮：同改版按钮的灰玻璃 surface，描边保留。 */
@Composable
private fun DarkDemoHybridGlassIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    size: Dp = 44.dp
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val isSurface = tint != null
    val surfaceColor = DarkHybrid.ButtonSurface.copy(alpha = DarkHybrid.ButtonSurfaceAlpha)
    val iconColor = tint ?: Color(0xFFF5F8FF)
    val animationScope = androidx.compose.runtime.rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    val glass = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(2.dp.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())
            },
            // 不用整圈高光描边，改由外层 glassEdgeHighlight 画上下两条渐变亮线
            highlight = { null },
            layerBlock = if (enabled) {
                {
                    val progress = interactiveHighlight.pressProgress
                    val targetScale = minOf(1.08f, 1f + 2f * 6.dp.toPx() / this.size.width.coerceAtLeast(1f))
                    val scale = 1f + (targetScale - 1f) * progress
                    scaleX = scale
                    scaleY = scale
                }
            } else null,
            onDrawSurface = {
                if (isSurface) drawRect(surfaceColor)
            }
        )
    } else {
        Modifier.background(if (isSurface) surfaceColor else Color.Transparent, CircleShape)
    }
    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.45f)
            .then(glass)
            .glassEdgeHighlight(CircleShape, alpha = 0.26f, circular = true)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onClick = onClick
            )
            .then(
                if (enabled) Modifier.then(interactiveHighlight.modifier).then(interactiveHighlight.gestureModifier)
                else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(iconRes), contentDescription, tint = iconColor, modifier = Modifier.size(size * 0.44f))
    }
}

// ───────────────────────── 5. 下拉菜单 / 选项 ─────────────────────────

@Composable
private fun DarkDemoDropdownSection(cs: MochiColorScheme) {
    DarkDemoSectionHeader(
        cs,
        "5",
        "下拉菜单 / 选项",
        "上一版这里看着不透是因为 Demo 偷懒用了纯色块模拟；这次两边都改成真玻璃（vibrancy + blur 4dp + lens 14/26），" +
            "并在面板后面垫了一层高对比彩色场景，好对照透感。现状就是原版 tint #161616·58% / 浅色白 56%；" +
            "改版（仅深色）保留原版玻璃和选中行 13% 蓝底 + 蓝字 ✓，tint 从 #161616 往底栏灰抬到 #222225·64%，仍然半透明透底；" +
            "边框改成上下两条极浅内收高光（0.75dp、内缩 1dp、中间白 α0.30、两端透明），左右两侧不画亮线。"
    )
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            DarkDemoMenuBrightScene(Modifier.matchParentSize())
        }
        CompositionLocalProvider(
            LocalSurfaceBackdrop provides backdrop,
            LocalGlassBackdrop provides backdrop
        ) {
            Row(
                Modifier.fillMaxWidth().padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkDemoPairLabel(cs, "现状（原版玻璃 #161616·58%）", false)
                    DarkDemoGlassMenuPanel(hybrid = false)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DarkDemoPairLabel(cs, "改版（原版玻璃 + 一点灰 + 上下高光）", true)
                    DarkDemoGlassMenuPanel(hybrid = true)
                }
            }
        }
    }
}

/** 下拉区块专用的高对比采样场景：让玻璃面板的透底、模糊和折射看得出来。 */
@Composable
private fun DarkDemoMenuBrightScene(modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            drawRect(
                Brush.verticalGradient(
                    listOf(Color(0xFF3B6ED6), Color(0xFF0F766E), Color(0xFF1E1B4B))
                )
            )
            drawCircle(
                color = Color(0xFFFBBF24).copy(alpha = 0.85f),
                radius = size.width * 0.20f,
                center = Offset(size.width * 0.80f, size.height * 0.20f)
            )
            drawCircle(
                color = Color(0xFFA855F7).copy(alpha = 0.80f),
                radius = size.width * 0.24f,
                center = Offset(size.width * 0.18f, size.height * 0.80f)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(size.width * 0.06f, size.height * 0.44f),
                size = Size(size.width * 0.62f, size.height * 0.07f)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.38f),
                topLeft = Offset(size.width * 0.10f, size.height * 0.56f),
                size = Size(size.width * 0.45f, size.height * 0.05f)
            )
        }
    )
}

@Composable
private fun DarkDemoCurrentMenuRow(
    label: String,
    selected: Boolean,
    secondary: Boolean = false
) {
    val textColor = when {
        selected -> DarkDemoCurrent.Primary
        secondary -> DarkDemoCurrent.Secondary
        else -> DarkDemoCurrent.OnSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                if (selected) Modifier.background(DarkDemoCurrent.Primary.copy(alpha = 0.13f))
                else Modifier
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
        if (selected) {
            Text("✓", color = DarkDemoCurrent.Primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * 下拉菜单面板（真玻璃，不是纯色块）：
 * - 现状 = 原版 GlassMenuOverlay 回退玻璃：vibrancy + blur 4dp + lens(14/26) + Highlight.Default 描边 + tint #161616·58%；
 * - 改版 = 同款玻璃与描边，tint 从 #161616 往底栏灰抬到 #222225·64%，依旧半透明透底。
 */
@Composable
private fun DarkDemoGlassMenuPanel(hybrid: Boolean) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val shape = RoundedCornerShape(18.dp)
    val tint = if (hybrid) DarkHybrid.MenuPanel.copy(alpha = DarkHybrid.MenuPanelAlpha)
    else Color(0xFF161616).copy(alpha = 0.58f)
    val surface = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(4.dp.toPx())
                lens(14.dp.toPx(), 26.dp.toPx())
            },
            highlight = { if (hybrid) null else Highlight.Default },
            onDrawSurface = { drawRect(tint) }
        )
    } else {
        Modifier.background(tint, shape)
    }
    Column(
        surface
            .then(if (hybrid) Modifier.glassEdgeHighlight(shape = shape, alpha = 0.30f) else Modifier)
            .fillMaxWidth()
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        DarkDemoCurrentMenuRow("全部", selected = true)
        DarkDemoCurrentMenuRow("胸", selected = false)
        DarkDemoCurrentMenuRow("背", selected = false)
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 6.dp)
                .height(1.dp)
                .background(DarkDemoCurrent.SurfaceVariant)
        )
        DarkDemoCurrentMenuRow("管理身体部位", selected = false, secondary = true)
        if (hybrid) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("删除记录", modifier = Modifier.weight(1f), color = Color(0xFFEB534E), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }
    }
}

// ───────────────────────── 6. 输入框 ─────────────────────────

@Composable
private fun DarkDemoInputSection(cs: MochiColorScheme, name: String, onNameChange: (String) -> Unit) {
    DarkDemoSectionHeader(
        cs,
        "6",
        "输入框",
        "左边现状：输入框底色 #121212·42% 在黑页面上几乎消失，标签和占位字只有 55% 透明度。" +
            "右边改版本版直接采用手机麻薯输入框实拍：#222225 卡片里胶囊填充 #333337、正文纯白、占位 #95959B、光标 #3F8FF7、" +
            "下方说明 #95959B；错误态底色红 12%、说明文字 #EB534E，不加整圈描边也不加高光亮边（保持麻薯实拍的纯色胶囊）。"
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkDemoPairLabel(cs, "现状", false)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(DarkDemoCurrent.Surface)
                    .padding(10.dp)
            ) {
                DarkDemoCurrentInputField(
                    value = name,
                    onValueChange = onNameChange,
                    label = "名称",
                    placeholder = "请输入",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DarkDemoPairLabel(cs, "改版（手机麻薯实拍）", true)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cs.surfaceContainer)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DarkDemoMochiInputField(
                    cs = cs,
                    value = name,
                    onValueChange = onNameChange,
                    placeholder = "请输入名称",
                    supporting = "最多 20 个字",
                    modifier = Modifier.fillMaxWidth()
                )
                DarkDemoMochiInputField(
                    cs = cs,
                    value = "",
                    onValueChange = {},
                    placeholder = "名称不能为空",
                    supporting = "名称不能为空",
                    error = true,
                    height = 46.dp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

/** 现状输入框（保持原样用于对照）。 */
@Composable
private fun DarkDemoCurrentInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = ""
) {
    val shape = RoundedCornerShape(16.dp)
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .background(Color(0xFF121214))
            .border(
                1.5.dp,
                if (focused) DarkDemoCurrent.Primary.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.06f),
                shape
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, color = DarkDemoCurrent.Secondary, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth()) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        color = DarkDemoCurrent.Secondary.copy(alpha = 0.55f),
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                    singleLine = true,
                    textStyle = TextStyle(color = DarkDemoCurrent.OnSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(DarkDemoCurrent.Primary)
                )
            }
        }
    }
}

/** 改版输入框：照手机麻薯实拍——卡片 #222225 里的胶囊填充 #333337，无描边。 */
@Composable
private fun DarkDemoMochiInputField(
    cs: MochiColorScheme,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    supporting: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    height: Dp = 56.dp
) {
    val shape = RoundedCornerShape(percent = 50)
    val container = if (error) cs.error.copy(alpha = 0.12f) else MochiRealDark.Field
    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(shape)
                .background(container)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    color = cs.onSurfaceVariant,
                    fontSize = 15.sp,
                    maxLines = 1
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                cursorBrush = SolidColor(if (error) cs.error else cs.primary)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            supporting,
            color = if (error) cs.error else cs.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}

@Composable
private fun DarkDemoFooterNote(cs: MochiColorScheme) {
    DarkDemoCard(cs, fill = cs.surfaceContainerLow) {
        Text("说明", color = cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(
            "以上改版全部是本页内的独立实现（仅深色模式），未改动任何业务组件、弹窗类或正式页面。" +
                "第三版混合方案：文字层级 + 卡片照手机麻薯实拍；底栏玻璃 #4E4E53·40%（亮度再降 20%、更透），选中白色药丸提亮；" +
                "弹窗 tint #26262A·80%；按钮、下拉在原版基础上叠一点底栏灰 #343438 / #222225；输入框沿用麻薯改版、不加亮边；" +
                "底栏 / 弹窗 / 按钮 / 下拉统一加极浅内收高光——0.75dp 细线内缩 1dp 贴内壁（中间白 α≈0.26–0.30、两端透明），圆形沿圆弧描边，左右不画线；弹窗内按钮不加高光。" +
                "看完告诉我哪些区块按这版定稿，我再回灌到共用组件（LiquidBottomBar / 玻璃弹窗 / 按钮 / 菜单 / 输入框）。",
            color = cs.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
    }
}