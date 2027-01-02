package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collect
import kotlin.coroutines.coroutineContext
import com.fitnote.app.R
import com.fitnote.app.ui.components.FitSegmentedControl
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.GlassMenuItem
import com.fitnote.app.ui.components.GlassMenuDropdown
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassMoreMenuButton
import com.fitnote.app.ui.components.GlassMoreMenuItem
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.rememberGlassMoreMenuState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.mochiBackdropSource

/**
 * 玻璃质感测试（仅调试包含真实实现）：
 * 一、弹窗：现用 V4 弹窗 vs 新弹窗玻璃（更通透 + 折射高光阴影，加回同款黑色遮罩；两者同样例正文 + 同一屏幕中心）；
 * 二、下拉菜单：真实 mochi-compose MochiDropdown（玻璃菜单）vs 新下拉菜单（按 mochi DropdownMorph 复刻的水滴托盘/融球/交叉淡化）vs 我们现版 GlassMenuDropdown，
 *     另附分化计划的「更多菜单」（GlassMoreMenuButton：液态玻璃圆按钮 + 纯色面板贴边统一边框）。
 * 慢放倍率同时驱动两个弹窗、新下拉菜单、真实 MochiDropdown（同步窗口 MotionDurationScale）与更多菜单。
 * 所有对照实现都只在本调试页内，不改业务组件（GlassMoreMenu 的统一边框除外）。
 */
@Composable
fun GlassTextureLabScreen(dark: Boolean, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val themeSwitcher = LocalThemeModeSwitcher.current
    // 0 = 0.25×，1 = 0.5×，2 = 1×
    var speedIndex by rememberSaveable { mutableStateOf(2) }
    val playbackSpeed = when (speedIndex) {
        0 -> 0.25f
        1 -> 0.5f
        else -> 1f
    }
    val debugTimeScale = 1f / playbackSpeed
    SideEffect { GlassDialogDebugMotion.timeScale = debugTimeScale }
    // 真实 mochi-compose 组件（MochiDropdown）的形变走 Compose Animatable + Recomposer 默认 MotionDurationScale，
    // 不读 GlassDialogDebugMotion；这里把当前窗口 Recomposer 的 MotionDurationScale 同步成同一个倍率（离开页面恢复 1f），
    // 让「Mochi 原版」下拉菜单与手写组件共用慢放倍率。业务弹窗/新下拉菜单用 withContext 覆盖自己的倍率，不受它叠加。
    val windowMotionScaleRef = remember { arrayOfNulls<MotionDurationScale>(1) }
    LaunchedEffect(Unit) {
        val scale = coroutineContext[MotionDurationScale]
        windowMotionScaleRef[0] = scale
        snapshotFlow { GlassDialogDebugMotion.timeScale }.collect { factor ->
            applyWindowMotionScale(scale, factor)
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            applyWindowMotionScale(windowMotionScaleRef[0], 1f)
            GlassDialogDebugMotion.timeScale = 1f
        }
    }
    var themeTapOrigin by remember { mutableStateOf(Offset.Zero) }

    // 本页局部 backdrop：页面内容录进 labBackdrop 供覆盖层采样。
    // 页内玻璃按钮（新下拉菜单触发胶囊、更多菜单按钮、现版下拉菜单）必须采样它所在卡片的那块
    // 彩色测试墙，否则会读到根 AmbientBackground，看起来就像完全透明的塑料片、没有任何模糊。
    // 注意不能用包含按钮本身的 labBackdrop 做 LocalSurfaceBackdrop（会形成图层自引用，RenderNode
    // 树成环导致 RenderThread SIGSEGV），所以给每个测试卡片的 LabGlassWall 单独录一层 backdrop。
    val labBackdrop = rememberLayerBackdrop()
    // 记录 labBackdrop 层在窗口中的原点（真机直接让 kyant LayerBackdrop 自己换算坐标会拿不到位置，
    // 弹窗玻璃改由自己按窗口坐标把页面图层画进 BlurEffect 层，保证背景文字真正被模糊）。
    val labBackdropOrigin = remember { FloatArray(2) }
    val ambientBackdrop = LocalSurfaceBackdrop.current
    val menuWallBackdrop = rememberLayerBackdrop()
    val menuGlassBackdrop = if (ambientBackdrop != null) {
        rememberCombinedBackdrop(ambientBackdrop, menuWallBackdrop)
    } else {
        menuWallBackdrop
    }
    val moreWallBackdrop = rememberLayerBackdrop()
    val moreGlassBackdrop = if (ambientBackdrop != null) {
        rememberCombinedBackdrop(ambientBackdrop, moreWallBackdrop)
    } else {
        moreWallBackdrop
    }
    val mochiMenuHost = remember { LabMochiMenuHostState() }
    val iosDialogHost = rememberLabIosDialogHostState()
    // 真实 mochi 下拉菜单用的采样源（mochi 自带一层 backdrop，与 kyant 互不干扰）
    val mochiMenuBackdrop = rememberLabMochiBackdrop(dark)

    var originalDialogOpen by remember { mutableStateOf(false) }
    var originalDialogAnchor by remember { mutableStateOf(Rect.Zero) }
    var iosDialogOpen by remember { mutableStateOf(false) }
    var iosDialogAnchor by remember { mutableStateOf(Rect.Zero) }

    val sortItems = remember { listOf("最近编辑", "创建时间", "标题", "文件大小") }
    var mochiSortIndex by rememberSaveable { mutableIntStateOf(0) }
    var ourSortIndex by rememberSaveable { mutableIntStateOf(0) }
    val glassSortItems = sortItems.map { GlassMenuItem(it, selected = it == sortItems[ourSortIndex]) }

    // 更多菜单（分化计划右上角同款）
    val moreMenuState = rememberGlassMoreMenuState()
    val moreMenuItems = remember {
        listOf(
            GlassMoreMenuItem("交换训练日"),
            GlassMoreMenuItem("分享计划"),
            GlassMoreMenuItem("恢复导入的计划", divider = true),
        )
    }
    var moreMenuClickCount by remember { mutableIntStateOf(0) }

    CompositionLocalProvider(LocalLabIosDialog provides iosDialogHost) {
        Box(Modifier.fillMaxSize()) {
            // 页面内容（录进 labBackdrop 给 kyant 玻璃采样；同时录进 mochiMenuBackdrop 给真实 MochiDropdown 采样）
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .layerBackdrop(labBackdrop)
                    .onGloballyPositioned {
                        val p = it.positionInWindow()
                        labBackdropOrigin[0] = p.x
                        labBackdropOrigin[1] = p.y
                    }
                    .mochiBackdropSource(mochiMenuBackdrop)
                    .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    GlassBackButton(
                        onClick = {
                            // 离开页面前先把窗口级动画倍率恢复 1f，避免容器变换返回动画也慢放。
                            applyWindowMotionScale(windowMotionScaleRef[0], 1f)
                            onBack()
                        },
                        modifier = Modifier.testTag("glass-texture-lab-back")
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "玻璃质感测试",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "弹窗玻璃 · 下拉菜单（Mochi 参照对照）",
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

                // ---------- 一、弹窗 ----------
                LabSectionTitle(
                    title = "一、弹窗：原版 vs 新弹窗玻璃",
                    desc = if (dark) {
                        "左：现用 V4 弹窗（深色膜 80% + 黑遮罩 45%，模糊 4dp，阴影 18dp）\n右：新弹窗玻璃（深色膜 80%，模糊 10dp + 折射，高光 + 28dp 阴影；已加回同款黑遮罩 45%）"
                    } else {
                        "左：现用 V4 弹窗（白膜 55% + 黑遮罩 28%，模糊 4dp，阴影 18dp）\n右：新弹窗玻璃（白膜 55%，模糊 10dp + 折射，高光 + 28dp 阴影；已加回同款黑遮罩 28%）"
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
                                text = "打开新弹窗玻璃",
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
                    title = "二、下拉菜单：Mochi 原版 vs 新下拉菜单",
                    desc = "左：真实 mochi-compose MochiDropdown（玻璃菜单 LiquidMenu：按下按钮整颗变形成菜单并盖住按钮，玻璃托盘 + 按钮色融球交叉淡入淡出）\n中：新下拉菜单（按 mochi DropdownMorph 逐式复刻的水滴托盘 + 全程半透明玻璃融球，可慢放）\n右：我们现版的 GlassMenuDropdown（178dp 宽 / 圆角 20 / 选中高亮 + 右侧 ✓）\n慢放倍率现在同时作用于两个弹窗、两个下拉菜单与更多菜单。"
                )
                CompositionLocalProvider(LocalSurfaceBackdrop provides menuGlassBackdrop) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .clip(RoundedCornerShape(24.dp))
                ) {
                    LabGlassWall(Modifier.matchParentSize().layerBackdrop(menuWallBackdrop))
                    Row(
                        Modifier.fillMaxSize().padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Mochi 原版",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            CompositionLocalProvider(LocalMochiBackdrop provides mochiMenuBackdrop) {
                                LabRealMochiDropdown(
                                    dark = dark,
                                    label = "排序：${sortItems[mochiSortIndex]}",
                                    items = sortItems,
                                    selectedIndex = mochiSortIndex,
                                    onSelect = { mochiSortIndex = it },
                                    backdrop = mochiMenuBackdrop,
                                    modifier = Modifier.fillMaxWidth().testTag("glass-texture-lab-mochi-dropdown")
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "真实 MochiDropdown（mochi-compose 0.7.0 原生玻璃菜单）：按钮拉长放大成菜单并刚好盖住按钮，水滴托盘融球展开，收起往外弹回。",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "新下拉菜单",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            LabMochiDropdown(
                                host = mochiMenuHost,
                                items = sortItems,
                                label = "排序：${sortItems[mochiMenuHost.selectedIndex]}",
                                modifier = Modifier.testTag("glass-texture-lab-new-dropdown")
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "手写复刻 mochi 包裹形变：触发胶囊与展开托盘都是半透明液态玻璃（按钮模糊 4dp → 面板模糊 10dp，贴边高光）；按下缩成水滴沉进玻璃托盘，托盘拉长放大成 250dp / 圆角 32 菜单盖住按钮原位；收起时水滴往外弹一下，再长回玻璃按钮，全程不闪纯色。",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(
                                "我们的现版",
                                color = Color.White,
                                fontSize = 11.sp,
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
                                "现版 GlassMenuDropdown：178dp 宽 / 圆角 20，选中项高亮 + 右侧 ✓，玻璃白膜 55% + 模糊 4dp。",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
                }
                // 分化计划右上角「更多菜单」（GlassMoreMenuButton：液态玻璃圆按钮 + 面板贴边统一边框）
                LabBarCompareCard(
                    title = "更多菜单（分化计划右上角 · 液态玻璃按钮）",
                    desc = "GlassMoreMenuButton 真实组件：圆形「⋯」按钮改为与页面其他按钮同款的液态玻璃（深色 #343438·62% 半透明底 + 模糊 2dp / 折射 12·24dp + 贴边高光，不再是纯色实底）；展开后的面板同样改成动态融球毛玻璃（vibrancy + 模糊 10dp + 阴影 + 统一贴边边框）；轮廓按平滑融球液滴逐帧重画，高密度采样让圆角顺滑、不再呈多边形。"
                ) {
                    CompositionLocalProvider(LocalSurfaceBackdrop provides moreGlassBackdrop) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(96.dp)
                            .clip(RoundedCornerShape(20.dp))
                    ) {
                        LabGlassWall(Modifier.matchParentSize().layerBackdrop(moreWallBackdrop))
                        Text(
                            if (moreMenuClickCount == 0) {
                                "点右上角 ⋯ 看水滴托盘展开 / 收起\n（按钮 48dp，液态玻璃 + 贴边统一边框）"
                            } else {
                                "已选第 ${moreMenuClickCount} 次操作 · 继续点 ⋯ 回放动效"
                            },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 14.dp, end = 72.dp)
                        )
                        GlassMoreMenuButton(
                            items = moreMenuItems,
                            onItemClick = { moreMenuClickCount += 1 },
                            iconRes = R.drawable.ic_more_vertical,
                            state = moreMenuState,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 12.dp)
                                .testTag("glass-texture-lab-more-menu")
                        )
                    }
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
                title = "原版玻璃弹窗",
                onClose = { originalDialogOpen = false }
            )
        }

        // 新弹窗玻璃（本页独立演示宿主）
        LabIosDialog(
            visible = iosDialogOpen,
            sourceBounds = iosDialogAnchor,
            onDismissRequest = { iosDialogOpen = false },
            maxWidth = GlassV4DialogStyles.Standard.maxWidth,
            contentPadding = GlassV4DialogStyles.Standard.contentPadding,
            panelCornerRadius = GlassV4DialogStyles.Standard.panelCornerRadius
        ) {
            LabDialogSampleContent(
                title = "新弹窗玻璃",
                onClose = { iosDialogOpen = false }
            )
        }
    }
}

private fun applyWindowMotionScale(scale: MotionDurationScale?, factor: Float) {
    if (scale == null) return
    runCatching {
        val setter = scale.javaClass.getMethod("setScaleFactor", java.lang.Float.TYPE)
        setter.invoke(scale, factor)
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
private fun LabDialogSampleContent(title: String, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface
        )
        // 两个弹窗用完全相同的正文（同样的长度/行数），保证面板高度一致，只对比玻璃观感与居中位置。
        Text(
            text = "示例正文：这段文字用于对照两个弹窗的排版、面板高度与屏幕居中位置，两边文案完全相同。玻璃的透明度、模糊与折射差异见上方说明。",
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
