package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.FitSegmentedControl
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.GlassMenuItem
import com.fitnote.app.ui.components.GlassMenuDropdown
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.LiquidBottomBar
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * 玻璃质感测试（仅调试包含真实实现）：
 * 一、弹窗透明度：现用 V4 弹窗 vs 仿 iOS 调整版（无黑色遮罩 + 更通透 + 高光/阴影/折射）；
 * 二、下拉菜单：照 mochi-compose「选择列表」复刻的 iOS 27 玻璃菜单 vs 我们的 GlassMenuDropdown 现版；
 * 三、底栏：照 mochi-compose MochiGlassTabBar 复刻的底栏 vs 我们的 LiquidBottomBar 现版。
 * 所有对照实现都只在本调试页内，不改任何业务组件。
 */
@Composable
fun GlassTextureLabScreen(dark: Boolean, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val themeSwitcher = LocalThemeModeSwitcher.current
    // 0 = 0.25×，1 = 0.5×，2 = 1×
    var speedIndex by rememberSaveable { mutableStateOf(2) }
    val playbackSpeed = when (speedIndex) {
        0 -> 0.25f
        1 -> 0.5f
        else -> 1f
    }
    SideEffect { GlassDialogDebugMotion.timeScale = 1f / playbackSpeed }
    DisposableEffect(Unit) {
        onDispose { GlassDialogDebugMotion.timeScale = 1f }
    }
    var themeTapOrigin by remember { mutableStateOf(Offset.Zero) }

    // 本页局部 backdrop：页面内容录进 labBackdrop，Mochi 菜单 / iOS 风格弹窗的玻璃从它采样。
    val labBackdrop = rememberLayerBackdrop()
    val mochiMenuHost = remember { LabMochiMenuHostState() }
    val iosDialogHost = rememberLabIosDialogHostState()

    var originalDialogOpen by remember { mutableStateOf(false) }
    var originalDialogAnchor by remember { mutableStateOf(Rect.Zero) }
    var iosDialogOpen by remember { mutableStateOf(false) }
    var iosDialogAnchor by remember { mutableStateOf(Rect.Zero) }

    val sortItems = remember { listOf("最近编辑", "创建时间", "标题", "文件大小") }
    var ourSortIndex by rememberSaveable { mutableIntStateOf(0) }
    val glassSortItems = sortItems.map { GlassMenuItem(it, selected = it == sortItems[ourSortIndex]) }

    val labTabs = remember {
        listOf(
            LiquidTab("calendar", "日历", R.drawable.ic_tab_calendar),
            LiquidTab("templates", "模板", R.drawable.ic_tab_template),
            LiquidTab("actions", "动作", R.drawable.ic_tab_action),
            LiquidTab("stats", "统计", R.drawable.ic_tab_stats),
            LiquidTab("profile", "备份", R.drawable.ic_tab_backup)
        )
    }
    var mochiTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var ourTabIndex by rememberSaveable { mutableIntStateOf(1) }
    val mochiBarBackdrop = rememberLayerBackdrop()
    val ourBarBackdrop = rememberLayerBackdrop()

    CompositionLocalProvider(LocalLabIosDialog provides iosDialogHost) {
        Box(Modifier.fillMaxSize()) {
            // 页面内容（录进 labBackdrop，作为本页玻璃的采样源）
            Column(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(labBackdrop)
                    .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassBackButton(onClick = onBack, modifier = Modifier.testTag("glass-texture-lab-back"))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "玻璃质感测试",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "弹窗透明度 · 下拉菜单 · 底栏（Mochi 原版对照）",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }

                LabControlRow("慢放倍率") {
                    FitSegmentedControl(
                        selectedIndex = speedIndex,
                        onSelect = { speedIndex = it },
                        items = listOf("0.25×", "0.5×", "1×"),
                        modifier = Modifier.weight(1f).testTag("glass-texture-lab-speed")
                    )
                }

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "当前主题：${if (dark) "深色" else "浅色"}",
                        style = MaterialTheme.typography.bodyMedium,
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
                            .testTag("glass-texture-lab-theme")
                    )
                }

                // ---------- 一、弹窗透明度 ----------
                LabSectionTitle(
                    title = "一、弹窗透明度",
                    desc = if (dark) {
                        "左：现用 V4 弹窗（深色膜 80% + 黑遮罩 45%，模糊 4dp，阴影 18dp）\n右：iOS 调整版（深色膜 52%，无黑遮罩，模糊 10dp + 折射，高光 + 28dp 阴影）"
                    } else {
                        "左：现用 V4 弹窗（白膜 55% + 黑遮罩 28%，模糊 4dp，阴影 18dp）\n右：iOS 调整版（白膜 34%，无黑遮罩，模糊 10dp + 折射，高光 + 28dp 阴影）"
                    }
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    LabGlassWall(Modifier.matchParentSize())
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "玻璃背景测试区（透过弹窗看这块彩色背景透出多少）",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LabWallActionButton(
                                text = "打开原版弹窗",
                                modifier = Modifier
                                    .weight(1f)
                                    .onGloballyPositioned { originalDialogAnchor = it.boundsInWindow() }
                                    .testTag("glass-texture-lab-dialog-original")
                            ) { originalDialogOpen = true }
                            LabWallActionButton(
                                text = "打开 iOS 风弹窗",
                                modifier = Modifier
                                    .weight(1f)
                                    .onGloballyPositioned { iosDialogAnchor = it.boundsInWindow() }
                                    .testTag("glass-texture-lab-dialog-ios")
                            ) { iosDialogOpen = true }
                        }
                    }
                }

                // ---------- 二、下拉菜单 ----------
                LabSectionTitle(
                    title = "二、下拉菜单",
                    desc = "左：照 mochi-compose「选择列表」复刻的 iOS 27 玻璃菜单（250dp 宽 / 圆角 32 / 左侧对勾 / 0.45s grow 动效）\n右：我们现版的 GlassMenuDropdown（178dp 宽 / 圆角 20 / 选中高亮 + 右侧 ✓）"
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    LabGlassWall(Modifier.matchParentSize())
                    Row(
                        Modifier.fillMaxSize().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Mochi 原版（复刻）",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            LabMochiDropdown(
                                host = mochiMenuHost,
                                items = sortItems,
                                label = "iOS 27 玻璃菜单",
                                modifier = Modifier.testTag("glass-texture-lab-mochi-dropdown")
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "按在胶囊上直接开；按住可滑到选项松手选中。面板 250dp、圆角 32dp、10dp 内边距、行高 42dp；左侧 20dp 对勾；玻璃白膜 58% + 模糊 10dp + 透镜折射 + 高光投影。",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "我们的现版",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            GlassMenuDropdown(
                                label = "",
                                selectedLabel = "排序：${sortItems[ourSortIndex]}",
                                items = glassSortItems,
                                onItemClick = { ourSortIndex = it },
                                triggerHeight = 40.dp,
                                modifier = Modifier.testTag("glass-texture-lab-current-dropdown")
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "按下即开，按住滑选松手选中。面板最小宽 178dp、圆角 20dp；选中项主色 13% 高亮 + 右侧 ✓；玻璃 AGSL 白膜 55% + 模糊 4dp（无折射透镜）。",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }

                // ---------- 三、底栏 ----------
                LabSectionTitle(
                    title = "三、底栏对比",
                    desc = "上：照 mochi-compose MochiGlassTabBar 复刻的底栏（点按或按住滑动切项）\n下：我们的 LiquidBottomBar 现版（点按切换）"
                )
                LabBarCompareCard(
                    title = "Mochi 原版底栏（复刻）",
                    desc = "64dp 高 · 四周内缩 4dp · 黑色 10% 选中药丸 + 主色图标/文字 · 按住外扩 13dp 探出底栏 · 整条 1.0355 放大 · 26dp 图标 + 10sp 标签"
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(132.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        LabGlassWall(Modifier.matchParentSize().layerBackdrop(mochiBarBackdrop))
                        LabMochiTabBar(
                            backdrop = mochiBarBackdrop,
                            tabs = labTabs,
                            selectedIndex = mochiTabIndex,
                            onSelect = { mochiTabIndex = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, bottom = 16.dp)
                                .testTag("glass-texture-lab-mochi-bar")
                        )
                    }
                }
                LabBarCompareCard(
                    title = "我们的底栏（LiquidBottomBar）",
                    desc = "72dp 高 · #FAFAFA 40% 容器 · 药丸折射出主色图标/12sp 标签 · 药丸 78/56 放大 · 拖动跟手高光"
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(156.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        LabGlassWall(Modifier.matchParentSize().layerBackdrop(ourBarBackdrop))
                        LiquidBottomBar(
                            backdrop = ourBarBackdrop,
                            tabs = labTabs,
                            selectedIndex = ourTabIndex,
                            onSelect = { ourTabIndex = it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)
                                .height(72.dp)
                                .testTag("glass-texture-lab-current-bar")
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }

            // 覆盖层（不录进 labBackdrop，玻璃从 labBackdrop 采样）
            LabMochiMenuOverlayHost(
                host = mochiMenuHost,
                backdrop = labBackdrop,
                modifier = Modifier.fillMaxSize()
            )
            LabIosDialogHost(
                state = iosDialogHost,
                backdrop = labBackdrop,
                modifier = Modifier.fillMaxSize()
            )
        }

    // 现用原版 V4 弹窗（走业务全局宿主，真实还原当前观感）
    GlassV4Dialog(
        visible = originalDialogOpen,
        sourceBounds = originalDialogAnchor,
        onDismissRequest = { originalDialogOpen = false },
        style = GlassV4DialogStyles.Standard
    ) {
        LabDialogSampleContent(
            iosStyle = false,
            onClose = { originalDialogOpen = false }
        )
    }

    // iOS 风格调整版弹窗（本页独立演示宿主）
    LabIosDialog(
        visible = iosDialogOpen,
        sourceBounds = iosDialogAnchor,
        onDismissRequest = { iosDialogOpen = false },
        maxWidth = GlassV4DialogStyles.Standard.maxWidth,
        contentPadding = GlassV4DialogStyles.Standard.contentPadding,
        panelCornerRadius = GlassV4DialogStyles.Standard.panelCornerRadius
    ) {
        LabDialogSampleContent(
            iosStyle = true,
            onClose = { iosDialogOpen = false }
        )
    }
    }
}

@Composable
private fun LabControlRow(label: String, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun LabSectionTitle(title: String, desc: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, lineHeight = 16.sp)
    }
}

@Composable
private fun LabBarCompareCard(
    title: String,
    desc: String,
    content: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surface.copy(alpha = 0.72f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, lineHeight = 15.sp)
        content()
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (dark) Color.White else Color(0xFF1C1C1E),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LabDialogSampleContent(iosStyle: Boolean, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = if (iosStyle) "iOS 风格玻璃弹窗" else "原版玻璃弹窗",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface
        )
        Text(
            text = if (iosStyle) {
                "去掉黑色遮罩：白膜降到 34%（深色 52%），模糊 10dp + 透镜折射；靠顶部内收高光、边缘高光和 28dp 大阴影把玻璃托起来，背后颜色透得更明显。"
            } else {
                "现用 V4 原版：白膜 55%（深色 80%），模糊 4dp，边缘高光 + 18dp 阴影，弹窗打开时底层压一层黑色遮罩（浅色 28% / 深色 45%）。"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface.copy(alpha = 0.85f),
            lineHeight = 20.sp
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            LiquidGlassButton(
                text = "关闭",
                onClick = onClose,
                compact = true
            )
        }
    }
}

/** 彩色玻璃背景测试墙：高饱和渐变 + 色块 + 条纹 + 深色条，方便看出玻璃透出/模糊/折射的差别。 */
@Composable
private fun LabGlassWall(modifier: Modifier = Modifier) {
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
