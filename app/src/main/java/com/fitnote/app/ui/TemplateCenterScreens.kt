package com.fitnote.app.ui

import com.fitnote.app.R
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassOnGlass
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.TopChromeFade
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.SwipeRevealDraggableCard
import com.fitnote.app.ui.components.fitGlassCardSurface
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.fitnote.app.ui.components.rememberDragReorderState

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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

private val TEMPLATE_COLORS = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")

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
    val pendingExchange by vm.pendingTemplateExchange.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var exchangeOpen by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    val active = remember(templates) { templates.filter { it.deletedAt == null }.sortedBy { it.position } }
    LaunchedEffect(pendingExchange) {
        if (pendingExchange != null) exchangeOpen = false
    }
    // 两个子页共用同一块 backdrop：切换时不会出现“新的一帧 backdrop 还是空的”，
    // 顶栏的模糊渐变也因此不再闪一下。
    val sharedBackdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        if (tab == 0) {
            LocalTemplatesPane(
                vm = vm,
                nav = nav,
                active = active,
                templateActions = templateActions,
                onRequestDelete = { pendingDelete = it },
                onExchangeOpen = { exchangeOpen = true },
                onCreate = { nav.navigate("template/_new") },
                onSelectTab = { tab = it },
                header = header,
                contentBackdrop = sharedBackdrop
            )
        } else {
            TemplateSquareRoute(
                accountState = accountState,
                onBack = {},
                onManageSharing = { nav.navigate("template-sharing") { launchSingleTop = true } },
                onLogin = { nav.navigate("account") { launchSingleTop = true } },
                embedded = true,
                selectedTab = tab,
                onSelectTab = { tab = it },
                header = header,
                contentBackdrop = sharedBackdrop
            )
        }
    }
    if (exchangeOpen) {
        TemplateExchangeSheet(vm, nav, active, templates.filter { it.deletedAt != null }.sortedBy { it.position }, onDismiss = { exchangeOpen = false })
    }
    TemplateExchangePreviewDialog(vm)
    pendingDelete?.let { target ->
        val colors = MaterialTheme.colorScheme
        GlassDialog(visible = true, onDismissRequest = { pendingDelete = null }) {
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
                            vm.deleteTemplate(target.id)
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
    templateActions: List<TemplateActionEntity>,
    onRequestDelete: (TemplateEntity) -> Unit,
    onExchangeOpen: () -> Unit,
    onCreate: () -> Unit,
    onSelectTab: (Int) -> Unit,
    header: @Composable () -> Unit = {},
    contentBackdrop: LayerBackdrop = rememberLayerBackdrop()
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val ambient = LocalSurfaceBackdrop.current
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val headerHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            LocalTemplateList(
                vm = vm,
                nav = nav,
                active = active,
                templateActions = templateActions,
                onRequestDelete = onRequestDelete,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeight + 16.dp,
                    bottom = bottomInset + 84.dp
                )
            )
        }
        // Mirrored progressive blur: opaque near the top edge, crystal clear at the bottom so the
        // template cards visibly scroll up underneath the transparent tab bar.
        TopChromeFade(
            state = chromeState,
            backdrop = combined,
            tintIntensity = if (dark) 0.72f else 0.55f,
            modifier = Modifier.align(Alignment.TopCenter)
        )
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                header()
                GlassSegmentedTabs(
                    options = listOf("本地模板", "模板广场"),
                    selectedIndex = 0,
                    onSelect = { if (it != 0) onSelectTab(it) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
                )
            }
        }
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
                LiquidGlassIconButton(
                    iconRes = R.drawable.ic_share,
                    contentDescription = "导入 / 导出模板",
                    onClick = onExchangeOpen,
                    modifier = Modifier.testTag("template-exchange-open")
                )
                LiquidGlassIconButton(
                    iconRes = R.drawable.ic_add,
                    contentDescription = "新建模板",
                    onClick = onCreate,
                    tint = colors.primary,
                    modifier = Modifier.testTag("create-template")
                )
            }
        }
    }
}

@Composable
internal fun GlassSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "template-tab",
    barHeight: Dp = 44.dp
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val selectedBlue = if (dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val barSurface = if (dark) Color(0xFF121212).copy(alpha = 0.40f) else Color(0xFFFAFAFA).copy(alpha = 0.40f)
    val pillSurface = if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.42f)
    val capsuleShape = RoundedCornerShape(percent = 50)
    val useGlass = LocalSurfaceBackdrop.current != null && !LocalVisualEffects.current.useOpaqueFallback
    val pos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        pos.animateTo(
            selectedIndex.toFloat(),
            spring(dampingRatio = 0.72f, stiffness = 360f, visibilityThreshold = 0.001f)
        )
    }
    BoxWithConstraints(
        modifier
            .height(barHeight)
            .semantics { stateDescription = if (useGlass) "液态玻璃已启用" else "实体表面降级" }
    ) {
        val inset = 4.dp
        val insetPx = with(density) { inset.roundToPx() }
        val tabWidth = (maxWidth - inset * 2) / options.size
        val tabWidthPx = with(density) { tabWidth.toPx() }
        // Outer glass capsule bar (same recipe as the floating bottom tab bar).
        Box(
            Modifier
                .matchParentSize()
                .fitLiquidGlassSurface(
                    shape = capsuleShape,
                    blurRadius = 6.dp,
                    refractionHeight = 22.dp,
                    refractionAmount = 26.dp,
                    depthEffect = true,
                    chromaticAberration = true,
                    surfaceColor = barSurface,
                    shadowRadius = 16.dp,
                    shadowOffsetY = 4.dp
                )
        )
        // Sliding glass pill following the selected segment.
        if (useGlass) {
            Box(
                Modifier
                    .offset { IntOffset((tabWidthPx * pos.value).roundToInt() + insetPx, insetPx) }
                    .width(tabWidth)
                    .height(barHeight - inset * 2)
                    .fitLiquidGlassSurface(
                        shape = capsuleShape,
                        blurRadius = 2.dp,
                        refractionHeight = 12.dp,
                        refractionAmount = 20.dp,
                        depthEffect = true,
                        chromaticAberration = true,
                        surfaceColor = pillSurface,
                        shadowRadius = 6.dp,
                        shadowOffsetY = 1.5.dp,
                        innerLight = if (dark) 0.20f else 0.60f
                    )
            )
        } else {
            Box(
                Modifier
                    .offset { IntOffset((tabWidthPx * pos.value).roundToInt() + insetPx, insetPx) }
                    .width(tabWidth)
                    .height(barHeight - inset * 2)
                    .clip(capsuleShape)
                    .background(colors.primary)
            )
        }
        Row(Modifier.matchParentSize().padding(inset), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interaction = remember { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val labelScale by animateFloatAsState(
                    targetValue = if (pressed) 0.90f else 1f,
                    animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f, visibilityThreshold = 0.001f),
                    label = "segmentedTabPressScale"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Tab,
                            onClick = { if (index != selectedIndex) onSelect(index) }
                        )
                        .testTag("$testTagPrefix-$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) {
                            if (useGlass) selectedBlue else colors.onPrimary
                        } else {
                            colors.onSurfaceVariant
                        },
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.graphicsLayer {
                            scaleX = labelScale
                            scaleY = labelScale
                        }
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
    templateActions: List<TemplateActionEntity>,
    onRequestDelete: (TemplateEntity) -> Unit,
    contentPadding: PaddingValues
) {
    val density = LocalDensity.current
    val keys = remember(active) { active.map { it.id } }
    val dragState = rememberDragReorderState(
        keys = keys,
        spacingPx = with(density) { 10.dp.toPx() },
        fallbackItemHeightPx = with(density) { 72.dp.toPx() }
    )
    var revealedId by remember { mutableStateOf<String?>(null) }
    val byId = remember(active) { active.associateBy { it.id } }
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
    // 用普通 Column（不是 LazyColumn）：长按拖起的卡片需要盖在相邻卡片之上，
    // 而 LazyColumn 的每一项是独立子布局，zIndex 无法跨项生效，卡片会被下面的项压住。
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("template-local-list")
            .padding(start = contentPadding.calculateStartPadding(LocalLayoutDirection.current))
            .padding(end = contentPadding.calculateEndPadding(LocalLayoutDirection.current)),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Spacer(Modifier.height(contentPadding.calculateTopPadding()))
        dragState.order.forEach { templateId ->
            val template = byId[templateId] ?: return@forEach
            val count = templateActions.count { it.templateId == template.id }
            SwipeRevealDraggableCard(
                id = templateId,
                dragState = dragState,
                revealed = revealedId == templateId,
                onRevealChange = { open ->
                    revealedId = if (open) templateId else if (revealedId == templateId) null else revealedId
                },
                onSwipeStart = { if (revealedId != null && revealedId != templateId) revealedId = null },
                onDragStart = { revealedId = null },
                onDeleteClick = {
                    revealedId = null
                    onRequestDelete(template)
                },
                onDragFinished = { order -> vm.reorderTemplates(order) },
                cornerRadius = 18.dp,
                actionLabel = "删除",
                actionModifier = Modifier.testTag("template-card-delete-${template.id}"),
                onClick = { nav.navigate("template/${android.net.Uri.encode(template.id)}") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("template-card-${template.id}")
            ) {
                TemplateListCard(template = template, actionCount = count)
            }
        }
        Spacer(Modifier.height(contentPadding.calculateBottomPadding()))
    }
}

@Composable
private fun TemplateListCard(template: TemplateEntity, actionCount: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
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
private fun TemplateExchangeSheet(
    vm: FitNoteViewModel,
    nav: NavController,
    active: List<TemplateEntity>,
    deleted: List<TemplateEntity>,
    onDismiss: () -> Unit
) {
    val selected = remember { mutableStateListOf<String>() }
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(active) {
        // Keep selection valid when templates change.
        selected.removeAll { id -> active.none { it.id == id } }
    }
    GlassDialog(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("template-exchange-dialog")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "导入 / 导出模板",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                LiquidGlassButton(
                    text = "关闭",
                    onClick = onDismiss,
                    compact = true,
                    modifier = Modifier.testTag("close-template-exchange")
                )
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
}

/** Bottom-sheet content used when entering a workout day without a template snapshot. */
@Composable
fun TemplatePickerSheetContent(
    templates: List<TemplateEntity>,
    templateActions: List<TemplateActionEntity>,
    onPick: (TemplateEntity) -> Unit,
    onOpenSquare: () -> Unit
) {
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
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                templates.forEach { tpl ->
                    val count = templateActions.count { it.templateId == tpl.id }
                    val colors = MaterialTheme.colorScheme
                    val shape = RoundedCornerShape(16.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(colors.surfaceVariant.copy(alpha = .4f))
                            .clickable { onPick(tpl) }
                            .testTag("picker-template-${tpl.id}")
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.size(12.dp).background(colorFromHex(tpl.color), CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tpl.name, fontWeight = FontWeight.Bold)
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
fun TemplateDetailScreen(vm: FitNoteViewModel, nav: NavController, id: String) {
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
                LiquidGlassButton(text = "返回", onClick = { nav.popBackStack() })
            }
        }
        return
    }

    LaunchedEffect(addOpen, sheetHost) {
        if (addOpen && sheetHost != null) {
            sheetHost.show(onDismissRequest = { addOpen = false }) {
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
    val dragState = rememberDragReorderState(
        keys = linkKeys,
        spacingPx = with(density) { 10.dp.toPx() },
        fallbackItemHeightPx = with(density) { 72.dp.toPx() }
    )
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

    Box(Modifier.fillMaxSize().testTag("template-detail")) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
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
                dragState.order.forEach { actionId ->
                    val targetSets = links.firstOrNull { it.first == actionId }?.second ?: return@forEach
                    val action = actions.firstOrNull { it.id == actionId }
                    val actionName = action?.name ?: "归档动作"
                    val categoryText = action?.let { a ->
                        a.categoryName.ifBlank { a.categories.replace('|', '·') }.takeIf { it.isNotBlank() }
                    }
                    SwipeRevealDraggableCard(
                        id = actionId,
                        dragState = dragState,
                        revealed = revealedActionId == actionId,
                        onRevealChange = { open ->
                            revealedActionId = if (open) actionId else if (revealedActionId == actionId) null else revealedActionId
                        },
                        onSwipeStart = { if (revealedActionId != null && revealedActionId != actionId) revealedActionId = null },
                        onDragStart = { revealedActionId = null },
                        onDeleteClick = {
                            revealedActionId = null
                            if (links.size <= 1) {
                                vm.reportMessage("模板至少保留一个动作")
                            } else {
                                links.removeAll { it.first == actionId }
                                persist()
                            }
                        },
                        onDragFinished = { newOrder ->
                            val byId = links.associateBy { it.first }
                            val reordered = newOrder.mapNotNull { byId[it] }
                            if (reordered.size == links.size && reordered != links.toList()) {
                                links.clear()
                                links.addAll(reordered)
                                persist()
                            }
                        },
                        cornerRadius = 24.dp,
                        actionLabel = "移出",
                        actionModifier = Modifier.testTag("template-action-remove-$actionId"),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("template-detail-action-$actionId")
                    ) {
                        Panel(Modifier.fillMaxWidth()) {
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
                                        .clickable { nav.navigate("action-history/${android.net.Uri.encode(actionId)}") }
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
                                SetStepperButton(
                                    label = "−",
                                    enabled = targetSets > 1,
                                    onClick = {
                                        val i = links.indexOfFirst { it.first == actionId }
                                        if (i >= 0 && links[i].second > 1) {
                                            links[i] = actionId to (links[i].second - 1)
                                            persist()
                                        }
                                    },
                                    modifier = Modifier.testTag("template-target-minus-$actionId")
                                )
                                Text(
                                    "$targetSets 组",
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.widthIn(min = 36.dp)
                                )
                                SetStepperButton(
                                    label = "+",
                                    enabled = targetSets < 20,
                                    onClick = {
                                        val i = links.indexOfFirst { it.first == actionId }
                                        if (i >= 0 && links[i].second < 20) {
                                            links[i] = actionId to (links[i].second + 1)
                                            persist()
                                        }
                                    },
                                    modifier = Modifier.testTag("template-target-plus-$actionId")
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
                    LiquidGlassButton(text = "返回", onClick = { nav.popBackStack() }, compact = true)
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
                        Text(
                            name.ifBlank { "未命名模板" },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                        onClick = { persist(showMessage = true); nav.popBackStack() },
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
        GlassDialog(visible = true, onDismissRequest = { renameOpen = false }) {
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
        val colors = MaterialTheme.colorScheme
        GlassDialog(visible = true, onDismissRequest = { colorOpen = false }) {
            Column(
                Modifier.fillMaxWidth().testTag("template-color-dialog").padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("模板颜色", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "选择模板在列表与训练日中的标识色。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TEMPLATE_COLORS.forEach { c ->
                        val selected = color == c
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .then(
                                    if (selected) Modifier.border(2.dp, colors.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable {
                                    color = c
                                    persist()
                                    colorOpen = false
                                }
                                .testTag("template-color-${c.removePrefix("#")}")
                                .semantics { contentDescription = "模板颜色 $c" },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .size(if (selected) 34.dp else 38.dp)
                                    .background(colorFromHex(c), CircleShape)
                            )
                            if (selected) Text("✓", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                LiquidGlassButton(
                    text = "关闭",
                    onClick = { colorOpen = false },
                    modifier = Modifier.fillMaxWidth().testTag("template-color-close")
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
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 22.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("添加动作", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("完成") }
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
                Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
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
                        Checkbox(checked = selected, onCheckedChange = null)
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