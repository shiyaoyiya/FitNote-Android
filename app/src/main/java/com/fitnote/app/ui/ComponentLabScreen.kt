package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.fitnote.app.R
import com.fitnote.app.ui.components.ContainerSourceRegistry
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.FitDropdown
import com.fitnote.app.ui.components.FitDropdownItem
import com.fitnote.app.ui.components.FitNoteMochiTheme
import com.fitnote.app.ui.components.GlassBubbleDialogButton
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassDropdown
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.GlassMorphDialogButton
import com.fitnote.app.ui.components.GlassPanel
import com.fitnote.app.ui.components.MotionDurationScaleHost
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassStepper
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LiquidGlassSlider
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.UnderlineTextTabs
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import kotlinx.coroutines.delay
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.roundToInt
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiStepper
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTabRow

/**
 * 组件调试页（仅调试包「更多」菜单可见）：把 Mochi 原版下拉菜单与我们自写的液态玻璃下拉
 * 并排放在高对比彩色背景上，直接对照两套菜单的动效、模糊和折射差别。
 *
 * 整页背景故意不用纯色：彩色渐变 + 大色块圆 + 斜条纹，再加一列彩色卡片；
 * 两个下拉放在一张「悬浮」在页面上方的玻璃卡片里，彩色卡片从它底下滚动穿过，菜单往下展开时
 * 也正好盖在彩色卡片上——一眼就能看出液态玻璃的模糊 / 折射（Mochi 原版未开 mochi 玻璃引擎时是纯色面板）。
 */
@Composable
fun ComponentLabScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit = {}
) {
    LabContent(onBack, onNavigate)
}

@Composable
private fun LabContent(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val options = remember { listOf("全部", "胸", "背", "肩", "手臂", "腿") }
    val glassDropdownOptions = remember(options) {
        options.map { GlassDropdownOption(value = it, label = it) }
    }
    var mochiSelected by rememberSaveable { mutableIntStateOf(0) }
    var glassSelected by rememberSaveable { mutableIntStateOf(0) }
    var morphSpeed by rememberSaveable { mutableFloatStateOf(2.5f) }
    // 慢放倍率同步给页面容器变换测试子页（lab/container/{key} 读取 ContainerLabMotion.scale；业务页恒 1×）。
    SideEffect { ContainerLabMotion.scale = morphSpeed }
    var mochiDialogOpen by remember { mutableStateOf(false) }
    var glassDialogOpen by remember { mutableStateOf(false) }
    var floatingHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    // 本页自己的采样层：只录彩色背景 + 彩色卡片（不含会采样它的液玻控件，避免自采样导致 RenderThread 崩溃）。
    val ambientBackdrop = LocalSurfaceBackdrop.current
    val pageBackdrop = rememberLayerBackdrop()
    val pageCombined = if (ambientBackdrop != null) rememberCombinedBackdrop(ambientBackdrop, pageBackdrop) else pageBackdrop

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
        LabVividBackdrop(Modifier.matchParentSize())

        // 底层：可滚动的彩色卡片列表。顶部留出悬浮卡片的高度，往下滚时卡片会从悬浮卡片底下穿过去。
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(Modifier.height(with(density) { floatingHeightPx.toDp() } + 10.dp))
            Column(Modifier.padding(horizontal = 16.dp)) {
                options.forEachIndexed { index, label ->
                    if (index > 0) Spacer(Modifier.height(10.dp))
                    LabColorCard(index = index, title = "彩色卡片 ${index + 1} · $label")
                }
                Spacer(Modifier.height(12.dp))
                LabComponentGallery()
                Spacer(Modifier.height(12.dp))
                LabContainerTransformSection(onNavigate = onNavigate)
                Spacer(Modifier.height(12.dp))
                LabColorCard(index = 4, title = "彩色卡片 5 · 胸")
                Spacer(Modifier.height(10.dp))
                LabColorCard(index = 5, title = "彩色卡片 6 · 背")
                Spacer(Modifier.height(14.dp))
                Text(
                    "说明：下拉触发方式与业务页一致——按下即展开、按住滑选松手生效，点外面 / 返回键收起；" +
                        "下面各组件卡片左边是 FitNote 改版（液玻 / 自写），右边是 Mochi 原版，都可直接点、拖、切。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "当前主题：${if (colors.surface.luminanceIsDark()) "深色" else "浅色"}（可在「更多 → 切换深色/浅色模式」切换后再对比一次）",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }
        }

        // 顶层悬浮：标题栏 + 直接压在高对比彩色页面上的两栏下拉（不再垫卡片，方便直接看菜单的透明/模糊/折射）。
        CompositionLocalProvider(LocalSurfaceBackdrop provides pageCombined) {
        Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { floatingHeightPx = it.height }
        ) {
            ProfileBackHeader("组件调试", onBack)
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("component-lab-floating")
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "动画慢放 ×${"%.1f".format(morphSpeed)}",
                        style = MaterialTheme.typography.labelSmall.copy(shadow = LabTextShadow),
                        color = Color.White,
                        maxLines = 1
                    )
                    LiquidGlassSlider(
                        value = morphSpeed,
                        onValueChange = { raw ->
                            morphSpeed = ((raw * 2f).roundToInt() / 2f).coerceIn(1f, 5f)
                        },
                        valueRange = 1f..5f,
                        stepSize = 0.5f,
                        modifier = Modifier.weight(1f).testTag("component-lab-speed-slider")
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LabCompareColumn(
                        title = "Mochi 原版",
                        subtitle = "纯色面板",
                        modifier = Modifier.weight(1f).testTag("component-lab-mochi")
                    ) {
                        MotionDurationScaleHost(
                            slowFactor = morphSpeed,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                MochiOriginalDropdown(
                                    options = options,
                                    selectedIndex = mochiSelected,
                                    onSelect = { mochiSelected = it },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    LabCompareColumn(
                        title = "FitNote 改版",
                        subtitle = "液态玻璃",
                        modifier = Modifier.weight(1f).testTag("component-lab-glass")
                    ) {
                        GlassDropdown(
                            label = "标签：",
                            selectedLabel = options[glassSelected],
                            selectedValue = options[glassSelected],
                            options = glassDropdownOptions,
                            onSelect = { selected ->
                                options.indexOf(selected).takeIf { it >= 0 }?.let { glassSelected = it }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("component-lab-glass-trigger"),
                            menuTestTag = "component-lab-glass-menu",
                            minMenuWidth = 178.dp,
                            triggerHeight = 40.dp,
                            // 与上面滑杆同一倍率：改版下拉和左边 Mochi 原版同步慢放/加速。
                            morphSpeed = morphSpeed
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "弹窗 · 四个圆形按钮并排：现版 / 改版 V1（滴落液滴）/ 改版 V2（按钮变弹窗）/ Mochi 原版",
                    style = MaterialTheme.typography.labelSmall.copy(shadow = LabTextShadow),
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LabDialogColumn(
                        title = "现版",
                        subtitle = "GlassDialog",
                        modifier = Modifier.weight(1f).testTag("component-lab-current-dialog")
                    ) {
                        LiquidGlassIconButton(
                            iconRes = R.drawable.ic_delete,
                            contentDescription = "打开现版弹窗",
                            onClick = { glassDialogOpen = true },
                            tint = colors.error,
                            size = 44.dp,
                            modifier = Modifier.testTag("component-lab-current-dialog-trigger")
                        )
                    }
                    LabDialogColumn(
                        title = "改版 V1",
                        subtitle = "滴落液滴",
                        modifier = Modifier.weight(1f).testTag("component-lab-glass-dialog-v1")
                    ) {
                        GlassMorphDialogButton(
                            iconRes = R.drawable.ic_delete,
                            contentDescription = "打开改版 V1 弹窗",
                            tint = colors.error,
                            size = 44.dp,
                            maxWidth = 320.dp,
                            morphSpeed = morphSpeed,
                            modifier = Modifier.testTag("component-lab-glass-dialog-trigger")
                        ) { dismiss ->
                            LabDialogContent { dismiss() }
                        }
                    }
                    LabDialogColumn(
                        title = "改版 V2",
                        subtitle = "按钮变弹窗",
                        modifier = Modifier.weight(1f).testTag("component-lab-glass-dialog-v2")
                    ) {
                        GlassBubbleDialogButton(
                            title = "删除这条记录？",
                            message = "删除后无法恢复，确定要继续吗？",
                            iconRes = R.drawable.ic_delete,
                            tint = colors.error,
                            size = 44.dp,
                            maxWidth = 320.dp,
                            morphSpeed = morphSpeed,
                            modifier = Modifier.testTag("component-lab-glass-dialog-v2-trigger")
                        )
                    }
                    LabDialogColumn(
                        title = "Mochi 原版",
                        subtitle = "居中弹窗",
                        modifier = Modifier.weight(1f).testTag("component-lab-mochi-dialog")
                    ) {
                        MotionDurationScaleHost(
                            slowFactor = morphSpeed,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                                FitNoteMochiTheme {
                                    MochiIconButton(
                                        onClick = { mochiDialogOpen = true },
                                        size = 44.dp
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete),
                                            contentDescription = "打开原版弹窗",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    MochiDialog(
                                        visible = mochiDialogOpen,
                                        onDismissRequest = { mochiDialogOpen = false },
                                        title = "删除这条记录？",
                                        message = "删除后无法恢复，确定要继续吗？",
                                        actions = persistentListOf(
                                            MochiDialogAction(
                                                label = "取消",
                                                role = MochiDialogActionRole.Cancel,
                                                onClick = { mochiDialogOpen = false }
                                            ),
                                            MochiDialogAction(
                                                label = "删除",
                                                role = MochiDialogActionRole.Destructive,
                                                onClick = { mochiDialogOpen = false }
                                            )
                                        ),
                                        dismissOnOutsideTap = true
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "当前选中：Mochi 原版「${options[mochiSelected]}」· 改版「${options[glassSelected]}」" +
                        "（左边纯色面板 · 右边液态玻璃，背景故意用彩色渐变 + 斜条纹 + 彩色卡片看模糊和折射）；" +
                        "上方滑杆同时控制两边下拉菜单与弹窗的开合速度（×1 原速，×5 最慢）",
                    style = MaterialTheme.typography.labelSmall.copy(shadow = LabTextShadow),
                    color = Color.White
                )
            }
        }
        GlassDialog(
            visible = glassDialogOpen,
            onDismissRequest = { glassDialogOpen = false },
            maxWidth = 320.dp
        ) {
            LabDialogContent { glassDialogOpen = false }
        }
        // 弹窗菜单行（容器变换试验区）的弹窗由根布局统一挂载：从弹窗行进入测试页时弹窗保持组成，
        // 作为冻结来源场景留在容器页下面，返回收回时自然露出，不再先消失再重开。
        }
        }
    }
}

private val LabTextShadow = Shadow(
    color = Color.Black.copy(alpha = 0.55f),
    offset = Offset(0f, 1.5f),
    blurRadius = 4f
)

private fun Color.luminanceIsDark(): Boolean =
    (0.299f * red + 0.587f * green + 0.114f * blue) < 0.5f

@Composable
private fun LabCompareColumn(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge.copy(shadow = LabTextShadow),
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall.copy(shadow = LabTextShadow),
            color = Color.White.copy(alpha = 0.9f)
        )
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun LabDialogColumn(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium.copy(shadow = LabTextShadow),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall.copy(shadow = LabTextShadow, fontSize = 10.sp),
            color = Color.White.copy(alpha = 0.88f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.CenterStart) {
            content()
        }
    }
}

@Composable
private fun LabDialogContent(onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        "删除这条记录？",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = colors.onSurface
    )
    Spacer(Modifier.height(8.dp))
    Text(
        "删除后无法恢复，确定要继续吗？",
        style = MaterialTheme.typography.bodyMedium,
        color = colors.onSurfaceVariant
    )
    Spacer(Modifier.height(18.dp))
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiquidGlassButton(
            text = "取消",
            onClick = onClose,
            compact = true,
            modifier = Modifier.weight(1f)
        )
        LiquidGlassButton(
            text = "删除",
            onClick = onClose,
            tint = colors.error,
            compact = true,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Mochi 原版下拉：直接走 [FitDropdown]（MochiDropdown 纯色引擎），与改版下拉同款触发样式对照。 */
@Composable
private fun MochiOriginalDropdown(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    var expanded by remember { mutableStateOf(false) }
    val items = remember(options, selectedIndex) {
        options.mapIndexed { index, label ->
            FitDropdownItem(label = label, selected = index == selectedIndex)
        }
    }
    FitDropdown(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        items = items,
        onItemClick = { index ->
            expanded = false
            if (index in options.indices) onSelect(index)
        },
        modifier = modifier,
        menuWidth = 178.dp,
        buttonMinHeight = 40.dp,
        buttonPadding = PaddingValues(horizontal = 12.dp),
        buttonContent = {
            Text(
                "标签：",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                options[selectedIndex],
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "▾",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    )
}

/** 其余组件对照：每张悬浮玻璃小卡一组，左边 FitNote 改版、右边 Mochi 原版。 */
@Composable
private fun LabComponentGallery() {
    val colors = MaterialTheme.colorScheme

    // 按钮
    LabSectionCard(title = "按钮", testTag = "component-lab-section-button") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃") {
                LiquidGlassButton(
                    text = "开始训练",
                    onClick = {},
                    tint = colors.primary,
                    compact = true
                )
            }
            LabSide("Mochi 原版 · Filled") {
                FitNoteMochiTheme {
                    MochiButton(onClick = {}) {
                        Text("开始训练", maxLines = 1)
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 图标按钮
    LabSectionCard(title = "图标按钮", testTag = "component-lab-section-icon-button") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃") {
                LiquidGlassIconButton(
                    iconRes = R.drawable.ic_add,
                    contentDescription = "添加",
                    onClick = {},
                    size = 44.dp,
                    tooltip = null
                )
            }
            LabSide("Mochi 原版 · Tonal") {
                FitNoteMochiTheme {
                    MochiIconButton(onClick = {}, size = 44.dp) {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            contentDescription = "添加",
                            tint = colors.onSurface
                        )
                    }
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 开关
    var fitSwitch by rememberSaveable { mutableStateOf(true) }
    var mochiSwitch by rememberSaveable { mutableStateOf(true) }
    LabSectionCard(title = "开关", testTag = "component-lab-section-switch") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃") {
                LiquidGlassToggle(checked = fitSwitch, onCheckedChange = { fitSwitch = it })
            }
            LabSide("Mochi 原版") {
                FitNoteMochiTheme {
                    MochiSwitch(checked = mochiSwitch, onCheckedChange = { mochiSwitch = it })
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 滑块
    var fitSlider by rememberSaveable { mutableStateOf(60f) }
    var mochiSlider by rememberSaveable { mutableStateOf(60f) }
    LabSectionCard(title = "滑块（0–100）", testTag = "component-lab-section-slider") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃 · ${fitSlider.roundToInt()}") {
                LiquidGlassSlider(
                    value = fitSlider,
                    onValueChange = { fitSlider = it },
                    valueRange = 0f..100f,
                    stepSize = 5f
                )
            }
            LabSide("Mochi 原版 · ${mochiSlider.roundToInt()}") {
                FitNoteMochiTheme {
                    MochiSlider(
                        value = mochiSlider,
                        onValueChange = { mochiSlider = it },
                        valueRange = 0f..100f
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 分段选择
    val segmentOptions = remember { listOf("按天数", "按周", "按月") }
    var fitSegment by rememberSaveable { mutableIntStateOf(0) }
    var mochiSegment by rememberSaveable { mutableIntStateOf(0) }
    LabSectionCard(title = "分段选择", testTag = "component-lab-section-segmented") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃") {
                GlassSegmentedTabs(
                    options = segmentOptions,
                    selectedIndex = fitSegment,
                    onSelect = { fitSegment = it },
                    modifier = Modifier.fillMaxWidth(),
                    testTagPrefix = "lab-fit-seg"
                )
            }
            LabSide("Mochi 原版") {
                FitNoteMochiTheme {
                    MochiSegmentedControl(
                        selectedIndex = mochiSegment,
                        onSelect = { mochiSegment = it },
                        items = segmentOptions.toImmutableThree()
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 页内标签
    val tabOptions = remember { listOf("模板", "计划", "动作") }
    var fitTab by rememberSaveable { mutableIntStateOf(0) }
    var mochiTab by rememberSaveable { mutableIntStateOf(0) }
    LabSectionCard(title = "页内标签", testTag = "component-lab-section-tabrow") {
        LabPair {
            LabSide("FitNote 改版 · 下划线") {
                UnderlineTextTabs(
                    options = tabOptions,
                    selectedIndex = fitTab,
                    onSelect = { fitTab = it },
                    modifier = Modifier.fillMaxWidth(),
                    testTagPrefix = "lab-fit-tab"
                )
            }
            LabSide("Mochi 原版") {
                FitNoteMochiTheme {
                    MochiTabRow(
                        tabs = tabOptions.toImmutableThree(),
                        selectedIndex = mochiTab,
                        onSelect = { mochiTab = it },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 步进器
    var fitStep by rememberSaveable { mutableIntStateOf(12) }
    var mochiStep by rememberSaveable { mutableIntStateOf(12) }
    LabSectionCard(title = "步进器", testTag = "component-lab-section-stepper") {
        LabPair {
            LabSide("FitNote 改版") {
                GlassStepper(
                    value = fitStep,
                    onValueChange = { fitStep = it },
                    range = 0..30,
                    testTagPrefix = "lab-fit-stepper"
                )
            }
            LabSide("Mochi 原版") {
                FitNoteMochiTheme {
                    MochiStepper(
                        value = mochiStep,
                        onValueChange = { mochiStep = it },
                        range = 0..30
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))

    // 选择芯片
    var fitChip by rememberSaveable { mutableStateOf(true) }
    var mochiChip by rememberSaveable { mutableStateOf(true) }
    LabSectionCard(title = "选择芯片", testTag = "component-lab-section-chip") {
        LabPair {
            LabSide("FitNote 改版 · 液态玻璃") {
                LiquidGlassFilterChip(
                    selected = fitChip,
                    onClick = { fitChip = !fitChip },
                    label = "胸部"
                )
            }
            LabSide("Mochi 原版") {
                FitNoteMochiTheme {
                    MochiChip(
                        label = "胸部",
                        selected = mochiChip,
                        onClick = { mochiChip = !mochiChip },
                        showCheck = true
                    )
                }
            }
        }
    }
}

/** 三段及以内选项列表转成 Mochi 需要的不可变列表。 */
private fun List<String>.toImmutableThree() = persistentListOf(first(), get(1), get(2))

/**
 * 页面容器变换试验区：五类来源（圆角彩色卡片 / 胶囊按钮 / 圆形图标按钮 / 玻璃弹窗里的菜单行 / 无来源）
 * 全部进入同一条测试路由 `lab/container/{key}`，顶部慢放滑杆同步乘到该路由的容器变换时长上。
 */
@Composable
private fun LabContainerTransformSection(onNavigate: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(18.dp)
    val cardSource = rememberContainerSource("card", ContainerSourceShape.Rounded(18.dp), Color(0xFF651FFF))
    val capsuleSource = rememberContainerSource("capsule", ContainerSourceShape.Capsule, colors.primary)
    val circleSource = rememberContainerSource("circle", ContainerSourceShape.Circle, colors.primary)
    LabSectionCard(
        title = "页面容器变换（点来源展开测试页；顶部慢放滑杆同步控制进出时长；返回/侧滑都原路收回）",
        testTag = "component-lab-section-container-transform"
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .containerSource(cardSource)
                .clip(cardShape)
                .background(Brush.horizontalGradient(listOf(Color(0xFF651FFF), Color(0xFF00E5FF))))
                .clickable {
                    cardSource.record()
                    onNavigate("lab/container/card")
                }
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("component-lab-ct-card")
        ) {
            Text(
                "1 · 圆角彩色卡片",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                "18dp 圆角；快照从卡片原位放大铺满并淡出，正文 100% 原生尺寸交叉淡入",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .containerSource(capsuleSource)
                    .clip(RoundedCornerShape(50))
                    .background(colors.primary)
                    .clickable {
                        capsuleSource.record()
                        onNavigate("lab/container/capsule")
                    }
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .testTag("component-lab-ct-capsule")
            ) {
                Text(
                    "2 · 胶囊按钮",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onPrimary
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "起始圆角按控件真实形状封顶（胶囊取半高），从自身半圆头长出来",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            Box(
                Modifier
                    .containerSource(circleSource)
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable {
                        circleSource.record()
                        onNavigate("lab/container/circle")
                    }
                    .testTag("component-lab-ct-circle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "3",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.onPrimary
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassButton(
                text = "4 · 弹窗菜单行…",
                onClick = {
                    ContainerLabDialogState.instant = false
                    ContainerLabDialogState.highlightRow = false
                    ContainerLabDialogState.open = true
                },
                modifier = Modifier.weight(1f).testTag("component-lab-ct-open-dialog")
            )
            LiquidGlassButton(
                text = "5 · 无来源（占位方块）",
                onClick = { onNavigate("lab/container/none") },
                modifier = Modifier.weight(1f).testTag("component-lab-ct-none")
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "4：弹窗菜单行自身为来源，点行后弹窗留在底下作为背景，行本身放大成测试页；返回时容器落回该行，弹窗全程不消失，并高亮该行；" +
                "5：不登记来源，测试页从屏幕水平居中、垂直约 40% 的 72×72dp 圆角方块展开、反向收回。",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
fun LabContainerRowDialogContent(onNavigate: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val staticScene = com.fitnote.app.ui.components.LocalGlassDialogStatic.current
    LaunchedEffect(ContainerLabDialogState.highlightRow) {
        if (ContainerLabDialogState.highlightRow) {
            delay(900)
            ContainerLabDialogState.highlightRow = false
        }
    }
    Column(Modifier.fillMaxWidth().testTag("component-lab-ct-dialog")) {
        Text(
            "弹窗菜单行 → 容器变换",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
        )
        LabContainerDialogRow(
            key = "dialog-row",
            label = "从这里进入测试页（弹窗留在底下，返回落回此行并高亮）",
            highlighted = ContainerLabDialogState.highlightRow,
            interactive = !staticScene
        ) {
            onNavigate("lab/container/dialog-row")
        }
        LabContainerDialogRow(
            key = "dialog-other-1",
            label = "普通菜单项 · 无动作",
            highlighted = false,
            enabled = false,
            interactive = !staticScene
        )
        LabContainerDialogRow(
            key = "dialog-other-2",
            label = "普通菜单项 · 无动作",
            highlighted = false,
            enabled = false,
            interactive = !staticScene
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun LabContainerDialogRow(
    key: String,
    label: String,
    highlighted: Boolean,
    enabled: Boolean = true,
    interactive: Boolean = true,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val rowModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 3.dp)
    val visualModifier = Modifier
        .clip(RoundedCornerShape(14.dp))
        .background(
            when {
                highlighted -> colors.primary.copy(alpha = 0.22f)
                enabled -> colors.primary.copy(alpha = 0.10f)
                else -> Color.Transparent
            }
        )
        .padding(horizontal = 14.dp, vertical = 14.dp)
        .testTag(if (enabled) "component-lab-ct-dialog-row" else "component-lab-ct-dialog-row-disabled")
    if (interactive) {
        // 行本身是半透明浅色底：容器起始底色用同样的半透明主色，展开第一帧不会先变成一整块纯蓝。
        val source = rememberContainerSource(key, ContainerSourceShape.Rounded(14.dp), colors.primary.copy(alpha = 0.10f))
        Box(
            rowModifier
                .containerSource(source)
                .then(visualModifier)
                .clickable(enabled = enabled) {
                    source.record()
                    ContainerLabDialogState.instant = true
                    ContainerLabDialogState.highlightRow = false
                    ContainerSourceRegistry.registerReturnAction(key) {
                        ContainerLabDialogState.open = true
                        ContainerLabDialogState.instant = true
                        ContainerLabDialogState.highlightRow = true
                    }
                    // 弹窗保持打开：根布局会把弹窗作为冻结场景垫在容器页下面，行本身放大成页面。
                    onClick?.invoke()
                }
        ) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant
            )
        }
    } else {
        // 冻结来源场景：只画静态外观，不注册实时来源层（避免覆盖点击时记下的来源快照）。
        Box(rowModifier.then(visualModifier)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) colors.onSurface else colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LabSectionCard(
    title: String,
    testTag: String,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    GlassPanel(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(14.dp),
        floating = true
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun LabPair(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun RowScope.LabSide(
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.weight(1f)) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

/** 高频彩色背景：渐变底 + 大色块圆 + 斜条纹（非纯色，供液态玻璃模糊 / 折射取样）。 */
@Composable
private fun LabVividBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF29B6F6),
                        Color(0xFF7C4DFF),
                        Color(0xFFFF5C93),
                        Color(0xFFFFA726)
                    )
                )
            )
            .drawBehind {
                drawCircle(
                    color = Color(0xE6FFEB3B),
                    radius = size.width * 0.44f,
                    center = Offset(size.width * 0.10f, size.height * 0.16f)
                )
                drawCircle(
                    color = Color(0xE62EE6A8),
                    radius = size.width * 0.36f,
                    center = Offset(size.width * 0.96f, size.height * 0.30f)
                )
                drawCircle(
                    color = Color(0xE6FF4D4D),
                    radius = size.width * 0.30f,
                    center = Offset(size.width * 0.16f, size.height * 0.52f)
                )
                drawCircle(
                    color = Color(0xE6507BFF),
                    radius = size.width * 0.34f,
                    center = Offset(size.width * 0.92f, size.height * 0.68f)
                )
                drawCircle(
                    color = Color(0xE6FF80AB),
                    radius = size.width * 0.30f,
                    center = Offset(size.width * 0.30f, size.height * 0.88f)
                )
                // 斜条纹：让玻璃下的折射偏移有明显参照
                val stripeStep = 46.dp.toPx()
                val stripeWidth = 14.dp.toPx()
                val skew = size.height * 0.55f
                var x = -skew
                var darkStripe = false
                while (x < size.width + stripeStep) {
                    drawLine(
                        color = if (darkStripe) Color(0x33101828) else Color(0x40FFFFFF),
                        start = Offset(x, 0f),
                        end = Offset(x + skew, size.height),
                        strokeWidth = stripeWidth
                    )
                    x += stripeStep
                    darkStripe = !darkStripe
                }
            }
    )
}

/** 背景上的高对比彩色卡片：悬浮卡片滚过去 / 菜单往下展开时直接盖在它上面，看模糊 / 折射是否生效。 */
@Composable
private fun LabColorCard(index: Int, title: String) {
    val palettes = listOf(
        listOf(Color(0xFF00E5FF), Color(0xFFFFEA00)),
        listOf(Color(0xFFFF4081), Color(0xFF7C4DFF)),
        listOf(Color(0xFF00E676), Color(0xFF00B0FF)),
        listOf(Color(0xFFFF9100), Color(0xFFFF1744)),
        listOf(Color(0xFF651FFF), Color(0xFF00E5FF)),
        listOf(Color(0xFFFFEA00), Color(0xFFFF3D00))
    )
    val palette = palettes[index % palettes.size]
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(palette))
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("component-lab-card-$index")
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF101820)
        )
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(5) { block ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (block % 2 == 0) Color(0xCCFFFFFF) else Color(0xCC101820))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "ABCDEFG 0123456789 · 高对比文字/色块用于观察模糊、折射和边缘高光",
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = Color(0xFF101820).copy(alpha = 0.85f)
        )
    }
}