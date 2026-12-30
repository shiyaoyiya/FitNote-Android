package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.GlassInputField
import com.fitnote.app.ui.components.GlassMenuItem
import com.fitnote.app.ui.components.GlassMenuDropdown
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.LiquidBottomBar
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.LocalFitLightEdgeHighlightPreview
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.theme.FitNoteTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 「浅色模式高光」前后对照 Demo 页（仅调试包「更多 → 调试 → 浅色高光」可见）。
 *
 * 两侧都用业务原版组件（LiquidBottomBar / LiquidGlassButton / LiquidGlassIconButton /
 * GlassMenuDropdown / LiquidGlassFilterChip / GlassSheetHost + GlassInputField），
 * 改版侧只是把 [LocalFitLightEdgeHighlightPreview] 打开：直接套用深色的内收高光几何，
 * 内阴影+高光模拟玻璃厚度：上下边缘各一条中间亮（α≈0.8）、向两端消失的白色高光线；左右弧面各一圈向内渐变的黑色低 α 内阴影，向中间迅速淡出。
 */
@Composable
fun LightHighlightDemoScreen(onBack: () -> Unit) {
    FitNoteTheme(darkTheme = false) {
        val sheetHost = LocalGlassSheetHost.current
        Box(
            Modifier
                .fillMaxSize()
                .background(LightDemo.Canvas)
                .testTag("light-highlight-demo-root")
        ) {
            Box(Modifier.fillMaxSize()) {
                LightDemoScene(Modifier.matchParentSize())
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 56.dp)
                ) {
                    ProfileBackHeader("浅色高光", onBack)
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LightDemoIntroCard()
                        LightDemoBottomBarSection()
                        LightDemoButtonsSection()
                        LightDemoDialogSection(onOpen = { enhanced ->
                            sheetHost?.show(
                                onDismissRequest = {},
                                lightPreview = enhanced,
                                content = {
                                    LightDemoSheetContent(
                                        onClose = { sheetHost.hide() }
                                    )
                                }
                            )
                        })
                        LightDemoDropdownSection()
                        LightDemoChipSection()
                        LightDemoInputSection()
                    }
                }
            }
        }
    }
}

private object LightDemo {
    val Canvas = Color(0xFFF2F3F7)
    val Card = Color(0xFFFFFFFF)
    val Primary = Color(0xFF0088FF)
    val OnSurface = Color(0xFF17181C)
    val Secondary = Color(0xFF6B7280)
    val Tertiary = Color(0xFF9CA3AF)
    val Fill = Color(0xFFF1F2F6)
    val DividerDark = Color(0xFFE9EAF1)
}

private val LightDemoTabs = listOf(
    LiquidTab("calendar", "日历", R.drawable.ic_tab_calendar),
    LiquidTab("templates", "模板", R.drawable.ic_tab_template),
    LiquidTab("actions", "动作", R.drawable.ic_tab_action),
    LiquidTab("stats", "统计", R.drawable.ic_tab_stats),
    LiquidTab("profile", "备份", R.drawable.ic_tab_backup)
)

private val LightDemoMenuItems = listOf(
    GlassMenuItem(label = "全部", selected = true),
    GlassMenuItem(label = "肩部"),
    GlassMenuItem(label = "背部"),
    GlassMenuItem(label = "腿部"),
    GlassMenuItem(label = "胸部")
)

// ───────────────────────── 场景 / 通用小组件 ─────────────────────────

@Composable
private fun LightDemoScene(modifier: Modifier = Modifier) {
    Box(
        modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFFF7F8FC), Color(0xFFEEF1F8), Color(0xFFF4F1FA))
            )
        )
    ) {
        Box(
            Modifier.matchParentSize().drawWithContent {
                drawContent()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFDCE9FF).copy(alpha = 0.75f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.10f),
                        radius = size.width * 0.62f
                    ),
                    radius = size.width * 0.62f,
                    center = Offset(size.width * 0.86f, size.height * 0.10f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFFF3E4FF).copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.08f, size.height * 0.55f),
                        radius = size.width * 0.66f
                    ),
                    radius = size.width * 0.66f,
                    center = Offset(size.width * 0.08f, size.height * 0.55f)
                )
            }
        )
    }
}

/** 给玻璃控件提供高对比浅色彩色采样底（让白高光、透底和模糊都看得出来）。 */
@Composable
private fun LightDemoColorScene(modifier: Modifier = Modifier) {
    Box(
        modifier.drawWithContent {
            drawContent()
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFFBFD9FF), Color(0xFFD9F2E6), Color(0xFFF3E0FF)),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
            )
            drawCircle(
                color = Color(0xFFFFC56E).copy(alpha = 0.85f),
                radius = size.width * 0.20f,
                center = Offset(size.width * 0.82f, size.height * 0.22f)
            )
            drawCircle(
                color = Color(0xFF7FB2FF).copy(alpha = 0.75f),
                radius = size.width * 0.24f,
                center = Offset(size.width * 0.16f, size.height * 0.78f)
            )
            drawRect(
                color = Color.White.copy(alpha = 0.55f),
                topLeft = Offset(size.width * 0.08f, size.height * 0.42f),
                size = Size(size.width * 0.58f, size.height * 0.08f)
            )
        }
    )
}

@Composable
private fun LightDemoBackdropBox(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            LightDemoColorScene(Modifier.matchParentSize())
        }
        CompositionLocalProvider(
            LocalSurfaceBackdrop provides backdrop,
            LocalGlassBackdrop provides backdrop
        ) {
            content()
        }
    }
}

@Composable
private fun LightDemoSectionHeader(index: String, title: String, desc: String) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFE3F1FF)),
                contentAlignment = Alignment.Center
            ) {
                Text(index, color = LightDemo.Primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = LightDemo.OnSurface)
        }
        Text(desc, fontSize = 13.sp, lineHeight = 19.sp, color = LightDemo.Secondary)
    }
}

@Composable
private fun LightDemoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LightDemo.Card)
            .border(1.dp, Color(0xFFE8EAF2), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
private fun LightDemoPairLabel(text: String, enhanced: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (enhanced) LightDemo.Primary else Color(0xFFB3B8C4))
        )
        Text(
            text,
            color = if (enhanced) LightDemo.Primary else LightDemo.Secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun LightDemoIntroCard() {
    LightDemoCard {
        Text("浅色模式组件高光", color = LightDemo.OnSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            "两侧都是业务原版组件，改版侧只打开预览开关：在原玻璃画法上撤掉整圈 Highlight.Default，" +
                "用贴边高光+外阴影模拟玻璃厚度：高光沿圆角内壁走一圈，上下边缘最亮（中心 α≈0.8）并沿圆角圆滑过渡到两端渐隐；左右弧面外侧各一条 2.5dp 更深更硬的外阴影，向中间迅速淡出，中间保持干净的半透明白。",
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = LightDemo.Secondary
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(LightDemo.DividerDark))
        Text(
            "应用范围（与深色一致）：底栏、普通玻璃按钮、圆形图标按钮、弹窗玻璃面板、下拉触发器与菜单面板、选择芯片；" +
                "输入框 / 搜索框、弹窗内按钮不加高光。",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = LightDemo.Tertiary
        )
    }
}

// ───────────────────────── 1. 底部导航栏 ─────────────────────────

@Composable
private fun LightDemoBottomBarSection() {
    var currentIndex by remember { mutableIntStateOf(0) }
    var newIndex by remember { mutableIntStateOf(0) }
    LightDemoSectionHeader(
        "1",
        "底部导航栏",
        "同一个 LiquidBottomBar：现状保留浅色原版整圈亮边；改版上下边缘画中间亮、向两端消失的白色高光线，左右弧面加向内渐变的低 α 黑色内阴影。"
    )
    LightDemoPairLabel("现状（原版组件）", false)
    LightDemoBottomBarFrame(enhanced = false, selected = currentIndex, onSelect = { currentIndex = it })
    LightDemoPairLabel("改版（原版组件 + 内收高光）", true)
    LightDemoBottomBarFrame(enhanced = true, selected = newIndex, onSelect = { newIndex = it })
}

@Composable
private fun LightDemoBottomBarFrame(
    enhanced: Boolean,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().height(132.dp).clip(shape)) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            LightDemoBarSampleScene(Modifier.matchParentSize())
        }
        CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides enhanced) {
            LiquidBottomBar(
                backdrop = backdrop,
                tabs = LightDemoTabs,
                selectedIndex = selected,
                onSelect = onSelect,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .height(72.dp),
                pillEnabled = true,
                useBackdrop = true,
                dark = false
            )
        }
    }
}

@Composable
private fun LightDemoBarSampleScene(modifier: Modifier = Modifier) {
    Box(modifier.background(Brush.verticalGradient(listOf(Color(0xFFE3EEFF), Color(0xFFF7F8FC))))) {
        Column(
            Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFFFFF)))
                Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFD8E8FF)))
            }
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFFFFF)))
        }
    }
}

// ───────────────────────── 2. 按钮 / 图标按钮 ─────────────────────────

@Composable
private fun LightDemoButtonsSection() {
    LightDemoSectionHeader(
        "2",
        "按钮 / 图标按钮",
        "同样是原版 LiquidGlassButton / LiquidGlassIconButton：现状是整圈 Highlight.Default；" +
            "改版保留原版液态玻璃与按压动效，边缘高光换成上下高光线 + 左右弧面内阴影的玻璃厚度画法。"
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightDemoPairLabel("现状", false)
            LightDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides false) {
                        LiquidGlassButton(text = "保存", onClick = {}, tint = LightDemo.Primary)
                        LiquidGlassButton(text = "取消", onClick = {})
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassButton(text = "小号", onClick = {}, tint = LightDemo.Primary, compact = true)
                            LiquidGlassButton(text = "禁用", onClick = {}, enabled = false, tint = LightDemo.Primary, compact = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LiquidGlassIconButton(
                                iconRes = R.drawable.ic_add,
                                contentDescription = "添加",
                                onClick = {},
                                tint = LightDemo.Primary,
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
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightDemoPairLabel("改版（原版组件 + 内收高光）", true)
            LightDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
                Column(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides true) {
                        LiquidGlassButton(text = "保存", onClick = {}, tint = LightDemo.Primary)
                        LiquidGlassButton(text = "取消", onClick = {})
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassButton(text = "小号", onClick = {}, tint = LightDemo.Primary, compact = true)
                            LiquidGlassButton(text = "禁用", onClick = {}, enabled = false, tint = LightDemo.Primary, compact = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            LiquidGlassIconButton(
                                iconRes = R.drawable.ic_add,
                                contentDescription = "添加",
                                onClick = {},
                                tint = LightDemo.Primary,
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
        }
    }
}

// ───────────────────────── 3. 弹窗 ─────────────────────────

@Composable
private fun LightDemoDialogSection(onOpen: (Boolean) -> Unit) {
    LightDemoSectionHeader(
        "3",
        "弹窗玻璃面板",
        "点开的是真实 GlassSheetHost 底部弹层：现状整圈亮边；改版只撤掉整圈并加内收高光。" +
            "弹窗内部按钮和输入框仍按统一规则不加高光。"
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightDemoPairLabel("现状（原版组件）", false)
            LightDemoTriggerButton("打开弹窗", enhanced = false, modifier = Modifier.fillMaxWidth()) {
                onOpen(false)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LightDemoPairLabel("改版（原版组件 + 内收高光）", true)
            LightDemoTriggerButton("打开弹窗", enhanced = true, modifier = Modifier.fillMaxWidth()) {
                onOpen(true)
            }
        }
    }
}

@Composable
private fun LightDemoTriggerButton(
    text: String,
    enhanced: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(if (enhanced) Color.White else Color(0xFFF7F8FC))
            .border(
                1.dp,
                if (enhanced) Color.Transparent else Color(0xFFD5D9E3),
                shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = LightDemo.Primary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun LightDemoSheetContent(onClose: () -> Unit) {
    var note by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("添加备注", color = LightDemo.OnSurface, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        GlassInputField(
            value = note,
            onValueChange = { note = it },
            label = "备注",
            placeholder = "写点什么",
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassButton(
                text = "取消",
                onClick = onClose,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassButton(
                text = "保存",
                onClick = onClose,
                modifier = Modifier.weight(1f),
                tint = LightDemo.Primary
            )
        }
    }
}

// ───────────────────────── 4. 下拉菜单 / 触发器 ─────────────────────────

@Composable
private fun LightDemoDropdownSection() {
    LightDemoSectionHeader(
        "4",
        "下拉选择器 / 菜单面板",
        "同样是原版 GlassMenuDropdown（含真实 GlassMenuOverlay 菜单面板）：点两侧触发器展开对比——" +
            "现状是整圈 Highlight.Default；改版触发胶囊和面板都改为内收高光，仍是同一套液态玻璃开合。"
    )
    val backdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Box(Modifier.matchParentSize().layerBackdrop(backdrop)) {
            LightDemoColorScene(Modifier.matchParentSize())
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
                    LightDemoPairLabel("现状（点开看面板）", false)
                    var selected by remember { mutableIntStateOf(0) }
                    CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides false) {
                        GlassMenuDropdown(
                            label = "标签：",
                            selectedLabel = LightDemoMenuItems[selected].label,
                            items = LightDemoMenuItems.mapIndexed { i, item ->
                                item.copy(selected = i == selected)
                            },
                            onItemClick = { selected = it },
                            modifier = Modifier.fillMaxWidth(),
                            lightHighlightPreview = false
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LightDemoPairLabel("改版（点开看面板）", true)
                    var selected by remember { mutableIntStateOf(0) }
                    CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides true) {
                        GlassMenuDropdown(
                            label = "标签：",
                            selectedLabel = LightDemoMenuItems[selected].label,
                            items = LightDemoMenuItems.mapIndexed { i, item ->
                                item.copy(selected = i == selected)
                            },
                            onItemClick = { selected = it },
                            modifier = Modifier.fillMaxWidth(),
                            lightHighlightPreview = true
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── 5. 选择芯片 ─────────────────────────

@Composable
private fun LightDemoChipSection() {
    LightDemoSectionHeader(
        "5",
        "选择芯片",
        "原版 LiquidGlassFilterChip：现状选中/未选中都用整圈 Highlight.Default；" +
            "改版保留原有的选中主色填充与缩放，只把边缘换成内收高光。"
    )
    LightDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LightDemoPairLabel("现状", false)
            CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides false) {
                LightDemoChipRow()
            }
            LightDemoPairLabel("改版（原版组件 + 内收高光）", true)
            CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides true) {
                LightDemoChipRow()
            }
        }
    }
}

@Composable
private fun LightDemoChipRow() {
    var selectedIndex by remember { mutableIntStateOf(0) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val labels = listOf("胸部", "背部", "肩部", "腿部")
        labels.forEachIndexed { index, label ->
            LiquidGlassFilterChip(
                selected = index == selectedIndex,
                onClick = { selectedIndex = index },
                label = label
            )
        }
    }
}

// ───────────────────────── 6. 输入框 / 搜索框 ─────────────────────────

@Composable
private fun LightDemoInputSection() {
    LightDemoSectionHeader(
        "6",
        "输入框 / 搜索框",
        "按统一规则输入框、搜索框不加高光：两侧都用原版 GlassSearchField / GlassInputField，预览开关对它们不生效。"
    )
    LightDemoBackdropBox(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LightDemoPairLabel("现状", false)
            CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides false) {
                LightDemoInputSample()
            }
            LightDemoPairLabel("改版（保持一致，不加高光）", true)
            CompositionLocalProvider(LocalFitLightEdgeHighlightPreview provides true) {
                LightDemoInputSample()
            }
        }
    }
}

@Composable
private fun LightDemoInputSample() {
    var query by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = "搜索模板、动作或标签",
            onSearch = {},
            modifier = Modifier.fillMaxWidth(),
            leadingIconRes = R.drawable.ic_search
        )
        GlassInputField(
            value = note,
            onValueChange = { note = it },
            label = "动作名称",
            placeholder = "例如：史密斯 15 度 卧推",
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}