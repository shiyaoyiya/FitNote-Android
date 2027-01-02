package com.fitnote.app.ui
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.RollingNumberText

import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.GlassStepper
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.UnderlineTextTabs
import com.fitnote.app.R
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassV3DialogButton
import com.fitnote.app.ui.components.GlassV3DialogStyles
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LocalGlassOnGlass
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.SheetHeightMode
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.ShareSource
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.ResetScrollOnTabEnter
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.TopChromeFade
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.TopChromeState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.SwipeDragReorderColumn
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.fitGlassCardSurface
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.rememberDragReorderState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.FitMarqueeText
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import com.fitnote.app.ui.components.ContainerSourceRegistry
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.community.ShareDeepLink
import com.fitnote.app.community.TemplateSquareRoute
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect

/** 模板/分享封面统一的 6 色预设；模板颜色弹窗与发布/编辑分享弹窗共用。 */
internal val TEMPLATE_COLORS = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")

private fun uniqueNewTemplateName(templates: List<TemplateEntity>): String {
    val occupied = templates.filter { it.deletedAt == null }.mapTo(mutableSetOf()) { it.name.trim().lowercase() }
    var candidate = "新模板"
    var suffix = 2
    while (candidate.lowercase() in occupied) {
        candidate = "新模板 $suffix"
        suffix++
    }
    return candidate
}

/** Top-level "模板" tab: local templates (drag to reorder) and the community square. */
@Composable
fun TemplateCenterScreen(vm: FitNoteViewModel, nav: NavController, accountState: AccountUiState, header: @Composable () -> Unit = {}) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    val active = remember(templates) { templates.filter { it.deletedAt == null }.sortedBy { it.position } }
    // 每个模板包含几个动作只统计一次：之前每张模板卡都在组合时对整张 templateActions 表 count 一遍（模板数×动作数）。
    val localActionCounts = remember(templateActions) { templateActions.groupingBy { it.templateId }.eachCount() }
    // 深链打开：模板链接切到模板广场子页，计划链接切到计划广场子页；具体打开详情由对应广场 Route 消费。
    val pendingShareLink by ShareDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingShareLink?.kind) {
        when (pendingShareLink?.kind) {
            ShareDeepLink.Kind.TEMPLATE -> tab = 1
            ShareDeepLink.Kind.PLAN -> tab = 2
            null -> Unit
        }
    }
    // 两个子页共用同一块 backdrop：切换时不会出现“新的一帧 backdrop 还是空的”，
    // 顶栏的模糊渐变也因此不再闪一下。
    val sharedBackdrop = rememberLayerBackdrop()
    // 顶栏高度状态必须按子页常驻在父级：如果跟随 if/else 每次重建，新子页第一帧 chromeHeight=0，
    // 列表会按 padding=0 从屏幕最顶端铺满整屏闪一帧，等测量完才跳回正确位置。
    val density = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(density)
    val localChromeState = rememberTopChromeState(
        initialHeightPx = statusBarPx + with(density) { 104.dp.roundToPx() }
    )
    val squareChromeState = rememberTopChromeState(
        // 顶部只剩全局标题栏 + 分段标签 + 一行（标签下拉 + 搜索框），比旧版 186dp 少了整行筛选行。
        initialHeightPx = statusBarPx + with(density) { 149.dp.roundToPx() }
    )
    val planChromeState = rememberTopChromeState(
        // 计划广场顶栏：全局标题栏 + 分段标签 + 单行（标签下拉 | 搜索框 | 我的分享），与模板广场同高。
        initialHeightPx = statusBarPx + with(density) { 149.dp.roundToPx() }
    )
    // 三个子页各用一份标签条的话，切页时旧标签条直接随页面销毁、新标签条首帧就是选中态，永远看不到下划线动效。
    // 用 movableContentOf 把同一条标签条在三个子页之间“搬”过去，组合状态（选中进度动画）跨页保留。
    val tabBar = remember {
        androidx.compose.runtime.movableContentOf {
            UnderlineTextTabs(
                options = listOf("本地模板", "模板广场", "计划广场"),
                selectedIndex = tab,
                onSelect = { tab = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (tab == 0) {
            LocalTemplatesPane(
                tabBar = tabBar,
                vm = vm,
                nav = nav,
                active = active,
                actionCounts = localActionCounts,
                onRequestDelete = { pendingDelete = it },
                onCreate = { nav.navigate("template/_new") },
                onSelectTab = { tab = it },
                header = header,
                contentBackdrop = sharedBackdrop,
                chromeState = localChromeState
            )
        } else if (tab == 1) {
            TemplateSquareRoute(
                accountState = accountState,
                onBack = {},
                onManageSharing = { nav.navigate("template-sharing") { launchSingleTop = true } },
                onLogin = { nav.navigate("account") { launchSingleTop = true } },
                embedded = true,
                selectedTab = tab,
                onSelectTab = { tab = it },
                header = header,
                contentBackdrop = sharedBackdrop,
                chromeState = squareChromeState,
                tabBar = tabBar
            )
        } else {
            com.fitnote.app.planshare.PlanSquareRoute(
                accountState = accountState,
                onManageSharing = { nav.navigate("plan-sharing") { launchSingleTop = true } },
                onLogin = { nav.navigate("account") { launchSingleTop = true } },
                embedded = true,
                selectedTab = tab,
                onSelectTab = { tab = it },
                header = header,
                contentBackdrop = sharedBackdrop,
                chromeState = planChromeState,
                tabBar = tabBar
            )
        }
    }
    TemplateExchangePreviewDialog(vm)
    pendingDelete?.let { target ->
        val colors = MaterialTheme.colorScheme
        GlassDialogV4(visible = true, onDismissRequest = { pendingDelete = null }) {
            Column(
                Modifier.fillMaxWidth().testTag("delete-template-dialog").padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("删除模板？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "“${target.name}”会从新训练选择中移除，已有训练日的模板快照不受影响。",
                    color = colors.onSurfaceVariant
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = { pendingDelete = null },
                        modifier = Modifier.weight(1f).testTag("cancel-delete-template")
                    )
                    LiquidGlassButton(
                        text = "确认删除",
                        onClick = {
                            pendingDelete = null
                            val deletedId = target.id
                            vm.deleteTemplate(deletedId)
                            com.fitnote.app.ui.components.FitToastBus.showUndo("模板「${target.name}」已删除") {
                                vm.restoreTemplate(deletedId)
                            }
                        },
                        tint = colors.error,
                        modifier = Modifier.weight(1f).testTag("confirm-delete-template")
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalTemplatesPane(
    vm: FitNoteViewModel,
    nav: NavController,
    active: List<TemplateEntity>,
    actionCounts: Map<String, Int>,
    onRequestDelete: (TemplateEntity) -> Unit,
    onCreate: () -> Unit,
    onSelectTab: (Int) -> Unit,
    tabBar: @Composable () -> Unit,
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop(),
    chromeState: TopChromeState = rememberTopChromeState()
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val headerHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current
    // 新建模板 FAB：模板中心 → 新建模板页（template/_new）的容器变换来源。
    val newTemplateSource = rememberContainerSource("template/_new", ContainerSourceShape.Circle, colors.surface)
    // 首屏后台预组合分帧：第一帧只组合顶栏/背景壳，下一帧再挂列表（列表自身再分批铺卡片），
    // 把原本单帧 30ms+ 的整页组合拆成每帧十几毫秒以内。正常进入页面时 pendingPrewarm=false，直接挂列表。
    val prewarm = LocalTopTabPrewarmSignal.current
    val pendingPrewarm = remember { prewarm.active }
    var showList by remember { mutableStateOf(!pendingPrewarm) }
    // 顶栏外壳拆三帧：0 无 → 1 TopChromeFade 渐变模糊 → 2 TopChrome + 分段切换 → 3 底部两个玻璃按钮。
    // 三块一起组合仍有约 16ms 的单帧 UI 耗时；后台预组合时分帧组装，正常进入页面时直接为 3。
    var chromeStage by remember { mutableIntStateOf(if (pendingPrewarm) 0 else 3) }
    LaunchedEffect(pendingPrewarm) {
        if (!pendingPrewarm) {
            showList = true
            chromeStage = 3
            return@LaunchedEffect
        }
        withFrameNanos { }
        withFrameNanos { }
        showList = true
        // 等列表卡片分批铺完（LocalTemplateList 结束时把 active 置 false），再逐帧组合顶栏与玻璃按钮，
        // 这样页面外壳、列表壳、卡片、渐变模糊、顶栏、底部按钮各占独立帧，预组合时不再出现长帧。
        var frames = 0
        while (prewarm.active && frames < 40) {
            withFrameNanos { }
            frames++
        }
        withFrameNanos { }
        withFrameNanos { }
        chromeStage = 1
        withFrameNanos { }
        withFrameNanos { }
        chromeStage = 2
        withFrameNanos { }
        withFrameNanos { }
        chromeStage = 3
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            if (showList) {
                LocalTemplateList(
                    vm = vm,
                    nav = nav,
                    active = active,
                    actionCounts = actionCounts,
                    onRequestDelete = onRequestDelete,
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = headerHeight + 16.dp,
                        bottom = bottomInset + 84.dp
                    )
                )
            }
        }
        if (chromeStage >= 1) {
            // Mirrored progressive blur: opaque near the top edge, crystal clear at the bottom so the
            // template cards visibly scroll up underneath the transparent tab bar.
            TopChromeFade(
                state = chromeState,
                backdrop = combined,
                tintIntensity = if (dark) 0.72f else 0.55f,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
        if (chromeStage >= 2) {
            CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
                TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                    header()
                    tabBar()
                }
            }
        }
        if (chromeStage >= 3) {
            // Transparent floating action row: only the two circular glass buttons are drawn; the list
            // scrolls freely behind them.
            CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = bottomInset + 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassV3DialogButton(
                        iconRes = R.drawable.ic_share,
                        contentDescription = "导入 / 导出模板",
                        modifier = Modifier.testTag("template-exchange-open"),
                        size = 52.dp,
                        style = GlassV3DialogStyles.Standard
                    ) { dismiss ->
                        val latestTemplates by vm.templates.collectAsStateWithLifecycle()
                        val deletedTemplates = remember(latestTemplates) {
                            latestTemplates.filter { it.deletedAt != null }.sortedBy { it.position }
                        }
                        TemplateExchangeSheetContent(
                            vm = vm,
                            nav = nav,
                            active = active,
                            deleted = deletedTemplates,
                            onDismiss = dismiss
                        )
                    }
                    LiquidGlassIconButton(
                        iconRes = R.drawable.ic_add,
                        contentDescription = "新建模板",
                        onClick = {
                            newTemplateSource.record()
                            onCreate()
                        },
                        tint = colors.primary,
                        modifier = Modifier.containerSource(newTemplateSource).testTag("create-template")
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalTemplateList(
    vm: FitNoteViewModel,
    nav: NavController,
    active: List<TemplateEntity>,
    actionCounts: Map<String, Int>,
    onRequestDelete: (TemplateEntity) -> Unit,
    contentPadding: PaddingValues
) {
    val density = LocalDensity.current
    val keys = remember(active) { active.map { it.id } }
    // 首屏后台预组合时把卡片列表分帧铺开：首帧只组合前 1 张，后续每两帧补 2 张，
    // 避免待机时一帧集中组合整页（实测曾出现 30ms+ 的待机长帧）。全部完成后信号置 false，之后行为不变。
    val prewarm = LocalTopTabPrewarmSignal.current
    val pendingPrewarm = remember { prewarm.active && keys.isNotEmpty() }
    var prewarmCount by remember {
        mutableIntStateOf(if (pendingPrewarm) 0 else Int.MAX_VALUE)
    }
    LaunchedEffect(pendingPrewarm, keys.size) {
        if (!pendingPrewarm) {
            prewarmCount = Int.MAX_VALUE
            prewarm.active = false
            return@LaunchedEffect
        }
        var count = prewarmCount
        while (count < keys.size) {
            withFrameNanos { }
            withFrameNanos { }
            count = minOf(keys.size, count + 1)
            prewarmCount = count
        }
        prewarm.active = false
    }
    val listScroll = rememberScrollState()
    ResetScrollOnTabEnter(listScroll)
    val listOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    var viewportCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val byId = remember(active) { active.associateBy { it.id } }
    // 本地模板列表错峰入场：与动作历史页相同的闸门，首批卡片布局后即关闭，拖拽排序/新增模板不重播；
    // 顶部页常驻保活后，从其他顶部页切回本页时重新打开闸门并从 0 重播错峰入场。
    val enterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(enterGate)
    val hasActiveTemplates = active.isNotEmpty()
    LaunchedEffect(enterGate, hasActiveTemplates) {
        if (!hasActiveTemplates) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { enterGate.epoch }.collect {
            withFrameNanos { }
            enterGate.close()
        }
    }
    val indexById = remember(keys) { keys.withIndex().associate { (index, key) -> key to index } }
    if (active.isEmpty()) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.Center
        ) {
            EmptyHint("暂无可用模板。点击右下角“＋”新建模板，或通过左下角分享按钮导入文本。")
        }
        return
    }
    // 普通 Column（不是 LazyColumn）+ 共享的拖动排序列：长按拖起的卡片始终在其它卡片之上，
    // 可以一次连续跨越多张，松手后落位并持久化新顺序。
    Column(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewportCoords = it }
            .verticalScroll(listScroll, overscrollEffect = listOverscrollEffect)
            .testTag("template-local-list")
            .padding(start = contentPadding.calculateStartPadding(LocalLayoutDirection.current))
            .padding(end = contentPadding.calculateEndPadding(LocalLayoutDirection.current))
    ) {
        Spacer(Modifier.height(contentPadding.calculateTopPadding()))
        val templateCardBounds = remember { androidx.compose.runtime.mutableStateMapOf<String, androidx.compose.ui.geometry.Rect>() }
        val templateCardLayers = remember { androidx.compose.runtime.mutableStateMapOf<String, GraphicsLayer>() }
        val cardCornerPx = with(density) { 18.dp.toPx() }
        val cardColor = MaterialTheme.colorScheme.surface
        SwipeDragReorderColumn(
            keys = keys,
            onDragFinished = { order -> vm.reorderTemplates(order) },
            onDeleteClick = { templateId ->
                byId[templateId]?.let(onRequestDelete)
            },
            modifier = Modifier.fillMaxWidth(),
            spacing = 10.dp,
            cornerRadius = 18.dp,
            actionWidth = 88.dp,
            actionLabel = "删除",
            fallbackItemHeight = 72.dp,
            scrollState = listScroll,
            viewportCoordinates = viewportCoords,
            renderLimit = if (pendingPrewarm && prewarmCount < keys.size) prewarmCount else Int.MAX_VALUE,
            itemModifier = { templateId ->
                Modifier.fillMaxWidth().testTag("template-card-$templateId")
            },
            onItemPlaced = { templateId, bounds -> templateCardBounds[templateId] = bounds },
            actionModifier = { templateId -> Modifier.testTag("template-card-delete-$templateId") },
            onClick = { templateId ->
                ContainerSourceRegistry.record(
                    "template/$templateId",
                    templateCardBounds[templateId],
                    cardCornerPx,
                    cardColor,
                    templateCardLayers[templateId]
                )
                nav.navigate("template/${android.net.Uri.encode(templateId)}")
            }
        ) { templateId ->
            val template = byId[templateId] ?: return@SwipeDragReorderColumn
            val count = actionCounts[template.id] ?: 0
            val playEnter = remember(enterGate, templateId) { enterGate.takeForComposition() }
            StaggerEnterItem(play = playEnter, staggerIndex = indexById[templateId] ?: 0, enterGate = enterGate) {
                TemplateListCard(
                    template = template,
                    actionCount = count,
                    onLayer = { templateCardLayers[templateId] = it }
                )
            }
        }
        Spacer(Modifier.height(contentPadding.calculateBottomPadding()))
    }
}

@Composable
private fun TemplateListCard(
    template: TemplateEntity,
    actionCount: Int,
    modifier: Modifier = Modifier,
    onLayer: ((GraphicsLayer) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    val cardLayer = rememberGraphicsLayer()
    SideEffect { onLayer?.invoke(cardLayer) }
    Row(
        modifier
            .drawWithContent {
                cardLayer.record { this@drawWithContent.drawContent() }
                drawLayer(cardLayer)
            }
            .fillMaxWidth()
            .height(72.dp)
            .fitGlassCardSurface(shape)
            .clip(shape),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(6.dp)
                .fillMaxHeight()
                .background(colorFromHex(template.color))
        )
        Text(
            "⋮⋮",
            color = colors.onSurfaceVariant.copy(alpha = .6f),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(start = 12.dp, end = 10.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(template.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("$actionCount 个动作", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant, modifier = Modifier.padding(end = 16.dp))
    }
}

@Composable
private fun TemplateExchangeSheetContent(
    vm: FitNoteViewModel,
    nav: NavController,
    active: List<TemplateEntity>,
    deleted: List<TemplateEntity>,
    onDismiss: () -> Unit
) {
    val selected = remember { mutableStateListOf<String>() }
    val colors = MaterialTheme.colorScheme
    val pendingExchange by vm.pendingTemplateExchange.collectAsStateWithLifecycle()
    LaunchedEffect(active) {
        // Keep selection valid when templates change.
        selected.removeAll { id -> active.none { it.id == id } }
    }
    // 点「预览导入」后 VM 会挂起导入预览并弹出预览弹窗，此时导入导出弹窗播放 V2 收起动画。
    LaunchedEffect(pendingExchange) {
        if (pendingExchange != null) onDismiss()
    }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("template-exchange-dialog")
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "导入 / 导出模板",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            // 右上角 × 关闭（沿用原「关闭」按钮的 testTag）。
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("close-template-exchange"))
        }
        TemplateExchangeSection(vm, active, selected, onExported = onDismiss)
        if (deleted.isNotEmpty()) {
            Text(
                "已删除模板（仅保留定义）：${deleted.take(3).joinToString("、") { it.name }}" +
                    if (deleted.size > 3) " 等 ${deleted.size} 个" else "",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

/** Bottom-sheet content used when entering a workout day without a template snapshot. */
@Composable
fun TemplatePickerSheetContent(
    templates: List<TemplateEntity>,
    templateActions: List<TemplateActionEntity>,
    /** 选完模板后进入哪一天训练页：用于给每行挂 workout/{date} 容器变换来源。 */
    workoutDate: String? = null,
    onPick: (TemplateEntity) -> Unit,
    onOpenSquare: () -> Unit,
    /** 带原始文字位置的回调：日历→训练页共享元素转场用，从被点的模板名那一行起飞。 */
    onPickWithSource: ((TemplateEntity, ShareSource) -> Unit)? = null
) {
    val density = LocalDensity.current
    val nameFontPx = with(density) { MaterialTheme.typography.bodyLarge.fontSize.toPx() }
    val nameSources = remember { mutableMapOf<String, ShareSource>() }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 22.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("选择模板", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onOpenSquare, modifier = Modifier.testTag("picker-open-square")) { Text("去模板广场") }
        }
        Text("选择后应用到当天并进入训练页", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        if (templates.isEmpty()) {
            Text("还没有可用模板，先到模板中心新建一个。", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                templates.forEach { tpl ->
                    val count = templateActions.count { it.templateId == tpl.id }
                    val colors = MaterialTheme.colorScheme
                    val shape = RoundedCornerShape(16.dp)
                    val pickedWorkoutSource = if (workoutDate != null) {
                        rememberContainerSource(
                            "workout/$workoutDate",
                            ContainerSourceShape.Rounded(16.dp),
                            colors.surfaceVariant.copy(alpha = .4f)
                        )
                    } else null
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (pickedWorkoutSource != null) Modifier.containerSource(pickedWorkoutSource)
                                else Modifier
                            )
                            .clip(shape)
                            .background(colors.surfaceVariant.copy(alpha = .4f))
                            .clickable {
                                pickedWorkoutSource?.record()
                                val source = nameSources[tpl.id]
                                if (onPickWithSource != null && source != null) onPickWithSource(tpl, source)
                                else onPick(tpl)
                            }
                            .testTag("picker-template-${tpl.id}")
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(12.dp).background(colorFromHex(tpl.color), CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tpl.name,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    nameSources[tpl.id] = ShareSource(
                                        text = tpl.name,
                                        bounds = coords.boundsInRoot(),
                                        fontSizePx = nameFontPx,
                                        color = colors.onSurface
                                    )
                                }
                            )
                            Text("$count 个动作", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        }
                        Text("选择", color = colors.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** Full-screen template detail: rename, recolor, reorder, target sets, add/remove — instant save. */
@Composable
fun TemplateDetailScreen(vm: FitNoteViewModel, nav: NavController, id: String, onBack: () -> Unit = { nav.popBackStack() }) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val isNew = id == "_new"
    var templateId by remember(id) { mutableStateOf(id.takeIf { !isNew }) }
    var loaded by remember(id) { mutableStateOf(isNew) }
    var nameTouched by remember(id) { mutableStateOf(false) }
    var name by remember(id) { mutableStateOf(if (isNew) "新模板" else "") }
    var color by remember(id) { mutableStateOf("#378BFF") }
    val links = remember(id) { mutableStateListOf<Pair<String, Int>>() }
    var renameOpen by remember { mutableStateOf(false) }
    var colorOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var renamingDraft by remember { mutableStateOf("") }
    var revealedActionId by remember(id) { mutableStateOf<String?>(null) }
    val sheetHost = LocalGlassSheetHost.current
    val density = LocalDensity.current
    val ambientBackdrop = LocalSurfaceBackdrop.current

    LaunchedEffect(id) {
        if (!isNew) {
            val stored = vm.dao.templates().firstOrNull { it.id == id && it.deletedAt == null }
            if (stored != null) {
                name = stored.name
                color = stored.color
                links.clear()
                vm.dao.templateActions()
                    .filter { it.templateId == id }
                    .sortedBy { it.position }
                    .forEach { links += it.actionId to it.targetSets.coerceAtLeast(1) }
            }
            loaded = true
        }
    }
    val storedExists = templates.any { it.id == templateId && it.deletedAt == null }
    LaunchedEffect(templates, isNew) {
        if (isNew && !nameTouched && templateId == null) {
            name = uniqueNewTemplateName(templates)
        }
    }
    LaunchedEffect(templates, templateId) {
        if (templateId != null && templates.isNotEmpty() && !storedExists && loaded) {
            // only pop if it was actually removed (not just the initial empty emission before load)
        }
    }

    fun persist(showMessage: Boolean = false) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || links.isEmpty()) return
        vm.saveTemplate(templateId, cleanName, color, links.toList(), onSaved = { savedId ->
            if (savedId != null && templateId == null) templateId = savedId
        }, quiet = !showMessage)
    }

    val activeActions = actions.filter { !it.archived && it.deletedAt == null }.sortedBy { it.name }
    if (!loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (!isNew && templateId != null && templates.isNotEmpty() && templates.none { it.id == templateId && it.deletedAt == null } && loaded) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EmptyHint("模板不存在或已删除")
                GlassBackButton(onClick = { nav.popBackStack() }, modifier = Modifier.testTag("template-detail-back"))
            }
        }
        return
    }

    LaunchedEffect(addOpen, sheetHost) {
        if (addOpen && sheetHost != null) {
            // 模板详情「添加动作」：先弹半屏，用户向下拖再展开到最高档，列表内部滚动。
            sheetHost.show(onDismissRequest = { addOpen = false }, mode = SheetHeightMode.Detent) {
                AddActionSheetContent(
                    actions = activeActions,
                    selectedIds = links.map { it.first }.toSet(),
                    onToggle = { action ->
                        val index = links.indexOfFirst { it.first == action.id }
                        if (index >= 0) {
                            if (links.size <= 1) {
                                vm.reportMessage("模板至少保留一个动作")
                            } else {
                                links.removeAt(index)
                                persist()
                            }
                        } else {
                            links += action.id to 3
                            persist()
                        }
                    },
                    onDismiss = { addOpen = false }
                )
            }
        } else if (sheetHost != null) {
            sheetHost.hide()
        }
    }

    val linkKeys = links.map { it.first }
    // 动作卡片错峰入场闸门：进入详情页时首批卡片依次上浮淡入；之后通过“添加动作”新增或滚动出现的卡片直接终态。
    val cardsEnterGate = remember(id) { StaggerEnterGate() }
    LaunchedEffect(cardsEnterGate, loaded, links.size) {
        if (!loaded || links.isEmpty()) return@LaunchedEffect
        // 等首批卡片完成组合与布局后关闭闸门（两帧，避开首帧组合/测量本身）。
        withFrameNanos { }
        withFrameNanos { }
        cardsEnterGate.close()
    }
    val detailScroll = rememberScrollState()
    val detailOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    var detailViewport by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val contentBackdrop = rememberLayerBackdrop()
    val barBackdrop = if (ambientBackdrop != null) {
        rememberCombinedBackdrop(ambientBackdrop, contentBackdrop)
    } else {
        contentBackdrop
    }

    val detailColors = MaterialTheme.colorScheme
    val detailDark = detailColors.background.luminance() < 0.5f
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()
    val canSave = name.isNotBlank() && links.isNotEmpty()

    // 容器变换开场：从被点击的那张模板卡片展开到整页，返回时缩回同一张卡片。
    com.fitnote.app.ui.components.ContainerTransformPage(
        sourceKey = remember(id) { "template/${android.net.Uri.decode(id)}" },
        onPopBack = onBack,
        modifier = Modifier.testTag("template-detail")
    ) {
        // 必须在 content 内部读取容器返回入口，否则拿到 null 会直接出栈跳过收回动画。
        val containerBack = com.fitnote.app.ui.components.LocalContainerTransformBack.current
        val requestDetailBack: () -> Unit = { (containerBack ?: onBack)() }
        Box(Modifier.fillMaxSize().navigationBarsPadding().layerBackdrop(contentBackdrop)) {
        Column(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { detailViewport = it }
                .verticalScroll(detailScroll, overscrollEffect = detailOverscrollEffect)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                Spacer(Modifier.height(chromeHeight + 10.dp))
                Text(
                    "${links.size} 个动作 · ${links.sumOf { it.second }} 个目标组 · 长按卡片拖动排序，左滑移出",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (links.isEmpty()) {
                    EmptyHint("还没有动作。点击下方“添加动作”从动作库选择。")
                }
                SwipeDragReorderColumn(
                    keys = linkKeys,
                    onDragFinished = { newOrder ->
                        val byId = links.associateBy { it.first }
                        val reordered = newOrder.mapNotNull { byId[it] }
                        if (reordered.size == links.size && reordered != links.toList()) {
                            links.clear()
                            links.addAll(reordered)
                            persist()
                        }
                    },
                    onDeleteClick = { actionId ->
                        if (links.size <= 1) {
                            vm.reportMessage("模板至少保留一个动作")
                        } else {
                            links.removeAll { it.first == actionId }
                            persist()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    spacing = 10.dp,
                    cornerRadius = 24.dp,
                    actionWidth = 88.dp,
                    actionLabel = "移出",
                    fallbackItemHeight = 72.dp,
                    scrollState = detailScroll,
                    viewportCoordinates = detailViewport,
                    itemModifier = { actionId ->
                        Modifier.fillMaxWidth().testTag("template-detail-action-$actionId")
                    },
                    actionModifier = { actionId -> Modifier.testTag("template-action-remove-$actionId") }
                ) { actionId ->
                    val targetSets = links.firstOrNull { it.first == actionId }?.second
                        ?: return@SwipeDragReorderColumn
                    val action = actions.firstOrNull { it.id == actionId }
                    val actionName = action?.name ?: "归档动作"
                    val categoryText = action?.let { a ->
                        a.categoryName.ifBlank { a.categories.replace('|', '·') }.takeIf { it.isNotBlank() }
                    }
                    val actionIndex = linkKeys.indexOf(actionId).coerceAtLeast(0)
                    val playEnter = remember(cardsEnterGate, actionId) { cardsEnterGate.takeForComposition() }
                    var actionHistoryBounds by remember(actionId) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
                    val actionCardLayer = rememberGraphicsLayer()
                    val actionCardCornerPx = with(density) { 20.dp.toPx() }
                    val actionCardColor = MaterialTheme.colorScheme.surface
                    // 动作卡片错峰入场：进入详情页首批卡片按顺序每 50ms 一项上浮淡入；新增卡片直接终态。
                    StaggerEnterItem(
                        play = playEnter,
                        staggerIndex = actionIndex,
                        enterGate = cardsEnterGate
                    ) {
                    Panel(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { actionHistoryBounds = it.boundsInRoot() }
                            .drawWithContent {
                                actionCardLayer.record { this@drawWithContent.drawContent() }
                                drawLayer(actionCardLayer)
                            }
                    ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    "⋮⋮",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("template-action-drag-$actionId")
                                )
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        // 关闭点击水波纹：长按拖起卡片时会被按下态画出一条矩形高亮长条，
                                        // 看起来像卡片里多了一块底板；点击跳转本身保留。
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            ContainerSourceRegistry.record(
                                                "action-history/$actionId",
                                                actionHistoryBounds,
                                                actionCardCornerPx,
                                                actionCardColor,
                                                actionCardLayer
                                            )
                                            nav.navigate("action-history/${android.net.Uri.encode(actionId)}")
                                        }
                                        .onGloballyPositioned { it.boundsInRoot() }
                                        .padding(vertical = 2.dp)
                                        .testTag("template-action-history-$actionId")
                                ) {
                                    Text(
                                        actionName,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    categoryText?.let {
                                        Text(
                                            it,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                GlassStepper(
                                    value = targetSets,
                                    onValueChange = { next ->
                                        val i = links.indexOfFirst { it.first == actionId }
                                        if (i >= 0 && links[i].second != next) {
                                            links[i] = actionId to next
                                            persist()
                                        }
                                    },
                                    range = 1..20,
                                    step = 1,
                                    minusTag = "template-target-minus-$actionId",
                                    plusTag = "template-target-plus-$actionId",
                                    valueTag = "template-target-value-$actionId",
                                    content = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                        ) {
                                            RollingNumberText(
                                                value = it.toString(),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Spacer(Modifier.width(3.dp))
                                            Text(
                                                "组",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                    }
                Spacer(Modifier.height(96.dp))
            }
        }
        // 顶栏（返回 + 模板名 + 颜色 + 保存并返回）是悬浮渐变玻璃，动作卡片从下面滚过。
        ProgressiveBlurFade(
            backdrop = barBackdrop,
            tint = detailColors.background,
            tintIntensity = if (detailDark) 0.72f else 0.55f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(chromeHeight + 26.dp)
        )
        CompositionLocalProvider(LocalSurfaceBackdrop provides barBackdrop) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassBackButton(onClick = requestDetailBack, modifier = Modifier.testTag("template-detail-back"))
                    Row(
                        Modifier.weight(1f).padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = templateId != null || isNew) {
                                renamingDraft = name
                                renameOpen = true
                            }
                            .testTag("template-rename-open"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FitMarqueeText(
                            text = name.ifBlank { "未命名模板" },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("✎", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(colorFromHex(color))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            .clickable { colorOpen = true }
                            .testTag("template-color-open")
                            .semantics { contentDescription = "模板颜色" }
                    )
                    LiquidGlassButton(
                        text = "保存并返回",
                        onClick = { persist(showMessage = true); requestDetailBack() },
                        enabled = canSave,
                        tint = detailColors.primary,
                        compact = true,
                        modifier = Modifier.testTag("template-save-back")
                    )
                }
            }
        }
        // Floating liquid-glass add button directly over the scrolling list (no extra capsule
        // container behind it): it samples the list layer so cards refract underneath.
        CompositionLocalProvider(LocalSurfaceBackdrop provides barBackdrop) {
            LiquidGlassButton(
                text = "+  添加动作",
                onClick = { addOpen = true },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .height(50.dp)
                    .testTag("template-add-action")
            )
        }
    }

    if (renameOpen) {
        val colors = MaterialTheme.colorScheme
        GlassDialogV4(visible = true, onDismissRequest = { renameOpen = false }) {
            Column(
                Modifier.fillMaxWidth().testTag("template-rename-dialog").padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("重命名模板", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fitLiquidGlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            blurRadius = 4.dp,
                            refractionHeight = 16.dp,
                            refractionAmount = 24.dp,
                            shadowRadius = 8.dp,
                            shadowOffsetY = 2.dp
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    if (renamingDraft.isEmpty()) {
                        Text("模板名称", color = colors.onSurfaceVariant.copy(alpha = 0.8f))
                    }
                    BasicTextField(
                        value = renamingDraft,
                        onValueChange = { renamingDraft = it },
                        modifier = Modifier.fillMaxWidth().testTag("template-name"),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.primary)
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = { renameOpen = false },
                        modifier = Modifier.weight(1f).testTag("template-rename-cancel")
                    )
                    LiquidGlassButton(
                        text = "确定",
                        onClick = {
                            val clean = renamingDraft.trim()
                            when {
                                clean.isEmpty() -> vm.reportMessage("模板名称不能为空")
                                templates.any {
                                    it.deletedAt == null && it.id != templateId &&
                                        it.name.trim().equals(clean, ignoreCase = true)
                                } -> vm.reportMessage("已存在同名模板“$clean”，请换一个名称")
                                else -> {
                                    nameTouched = true
                                    name = clean
                                    persist(showMessage = templateId == null)
                                    renameOpen = false
                                }
                            }
                        },
                        tint = colors.primary,
                        modifier = Modifier.weight(1f).testTag("template-rename-confirm")
                    )
                }
            }
        }
    }
    if (colorOpen) {
        GlassDialogV4(visible = true, onDismissRequest = { colorOpen = false }) {
            Column(
                Modifier.fillMaxWidth().testTag("template-color-dialog").padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "模板颜色",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(onClick = { colorOpen = false }, modifier = Modifier.testTag("template-color-close"))
                }
                com.fitnote.app.ui.components.TemplateColorPicker(
                    selectedHex = color,
                    recommendedColors = TEMPLATE_COLORS,
                    onPick = { hex ->
                        color = hex
                        persist()
                        colorOpen = false
                    }
                )
            }
        }
    }
}
@Composable
private fun SetStepperButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val shape = CircleShape
    Box(
        modifier
            .size(32.dp)
            .clip(shape)
            .background(if (enabled) colors.surfaceVariant.copy(alpha = .60f) else Color.Transparent)
            .border(1.dp, colors.outlineVariant.copy(alpha = if (enabled) .9f else .4f), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = .35f)
        )
    }
}

@Composable
private fun AddActionSheetContent(
    actions: List<ActionEntity>,
    selectedIds: Set<String>,
    onToggle: (ActionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(actions, query) {
        val q = query.trim()
        if (q.isEmpty()) actions else actions.filter {
            it.name.contains(q, ignoreCase = true) || it.categories.replace('|', '·').contains(q, ignoreCase = true)
        }
    }
    Column(
        Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("添加动作", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            // 右上角 × 关闭弹层（原「完成」文字按钮）。
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("add-action-sheet-close"))
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().testTag("template-add-action-search"),
            label = { Text("搜索动作") },
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Text("没有匹配的动作", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                filtered.forEach { action ->
                    val selected = action.id in selectedIds
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggle(action) }
                            .testTag("template-add-action-item-${action.id}")
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FitCheckbox(checked = selected, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(action.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                action.categoryName.ifBlank { action.categories.replace('|', '·') }.ifBlank { "未分类" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}










