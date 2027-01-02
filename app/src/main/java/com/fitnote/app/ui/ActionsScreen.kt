package com.fitnote.app.ui

import com.fitnote.app.ui.components.LocalBottomContentInset

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryCommandResult
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.data.linkedActionIds
import com.fitnote.app.domain.ActionLibrary
import com.fitnote.app.domain.ActionLibraryGroup
import com.fitnote.app.domain.ActionRecordMode
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.resolvedRecordMode
import com.fitnote.app.ui.components.MochiDropdownSelector
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.GlassSearchField
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.ResetListOnTabEnter
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.fitFlatCardSurface
import com.fitnote.app.ui.components.fitGlassEdgeHighlight
import com.fitnote.app.ui.components.fitGlassHighlight
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.InnerShadow
import kotlinx.coroutines.flow.collect

private val ACTION_LIST_TOP_GAP = 12.dp
private val ACTION_PIN_GAP = 4.dp
private val ACTION_PIN_HEADER_HEIGHT = 42.dp

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActionsScreen(vm: FitNoteViewModel, nav: NavController, header: @Composable () -> Unit = {}) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    // 筛选、搜索词、折叠分组都跨标签切换保留：切走再回来不会被重置回“全部”。
    var query by rememberSaveable { mutableStateOf("") }
    var activeCategory by rememberSaveable { mutableStateOf(ActionLibrary.ALL_CATEGORY_ID) }
    // 用 List 而不是 Set 存折叠分组：Set 不能被 Bundle 保存，rememberSaveable 会失败。
    var collapsedGroups by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var sheet by remember { mutableStateOf<ActionLibrarySheet?>(null) }
    var categoryFeedback by remember { mutableStateOf<String?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    // 动作库筛选/分组放到后台线程：点进动作库的第一帧只出顶部框架，列表算完再补上。
    val library = rememberBackgroundResult(
        "actions-library",
        actions, categories, subcategories, actionCategories, actionSubcategories, activeCategory, query
    ) {
        ActionLibrary.browse(
            actions, categories, subcategories, actionCategories, actionSubcategories,
            selectedCategoryId = activeCategory, query = query
        )
    }
    LaunchedEffect(activeCategory, library?.categories) {
        val tabs = library?.categories ?: return@LaunchedEffect
        if (tabs.none { it.id == activeCategory }) {
            activeCategory = ActionLibrary.ALL_CATEGORY_ID
        }
    }
    val categoryLabels = remember(categories) { categories.associate { it.id to it.name } }
    val currentCount = library?.totalCount

    // Sheet content is hosted above the recorded page layer so the glass samples the page.
    // Live state holders keep an open sheet in sync with Room flows (e.g. after a migration).
    val sheetHost = LocalGlassSheetHost.current
    val liveActions = rememberUpdatedState(actions)
    val liveCategories = rememberUpdatedState(categories)
    val liveSubcategories = rememberUpdatedState(subcategories)
    val liveActionCategories = rememberUpdatedState(actionCategories)
    val liveActionSubcategories = rememberUpdatedState(actionSubcategories)
    val liveCategoryFeedback = rememberUpdatedState(categoryFeedback)
    DisposableEffect(sheetHost) {
        onDispose { sheetHost?.hide() }
    }
    LaunchedEffect(sheet, sheetHost) {
        val host = sheetHost ?: return@LaunchedEffect
        val current = sheet
        if (current == null) {
            host.hide()
            return@LaunchedEffect
        }
        val closeSheet = { sheet = null }
        val backToManager = { sheet = ActionLibrarySheet.ManageCategories }
        when (current) {
            ActionLibrarySheet.Create, is ActionLibrarySheet.Edit -> {
                val existing = (current as? ActionLibrarySheet.Edit)?.action
                host.show(onDismissRequest = closeSheet) {
                    ActionEditorSheetContent(
                        vm = vm,
                        existing = existing,
                        categories = liveCategories.value,
                        subcategories = liveSubcategories.value,
                        actionCategories = liveActionCategories.value,
                        actionSubcategories = liveActionSubcategories.value,
                        onDismiss = closeSheet
                    )
                }
            }
            ActionLibrarySheet.ManageCategories -> host.show(onDismissRequest = closeSheet) {
                CategoryManagerSheetContent(
                    actions = liveActions.value,
                    categories = liveCategories.value,
                    subcategories = liveSubcategories.value,
                    actionCategories = liveActionCategories.value,
                    actionSubcategories = liveActionSubcategories.value,
                    feedback = liveCategoryFeedback.value,
                    onAddCategory = { sheet = ActionLibrarySheet.CategoryName(CategoryNameRequest.AddCategory) },
                    onRenameCategory = { category ->
                        sheet = ActionLibrarySheet.CategoryName(CategoryNameRequest.RenameCategory(category.id, category.name))
                    },
                    onAddSubcategory = { category ->
                        sheet = ActionLibrarySheet.CategoryName(CategoryNameRequest.AddSubcategory(category.id, category.name))
                    },
                    onRenameSubcategory = { categoryId, sub ->
                        sheet = ActionLibrarySheet.CategoryName(
                            CategoryNameRequest.RenameSubcategory(categoryId, sub.id, sub.name)
                        )
                    },
                    onDeleteCategory = { category ->
                        vm.deleteCategory(category.id) { result ->
                            if (result.needsMigration) {
                                sheet = ActionLibrarySheet.MigrateDelete(category.id, result.affectedActions)
                            } else {
                                categoryFeedback = result.message
                            }
                        }
                    },
                    onDeleteSubcategory = { categoryId, sub ->
                        vm.deleteSubcategory(categoryId, sub.id) { result -> categoryFeedback = result.message }
                    },
                    onDismiss = closeSheet
                )
            }
            is ActionLibrarySheet.CategoryName -> {
                val request = current.request
                host.show(onDismissRequest = backToManager) {
                    CategoryNameSheetContent(
                        title = request.title,
                        initial = request.initial,
                        onDismiss = backToManager,
                        onConfirm = { name, done ->
                            when (request) {
                                CategoryNameRequest.AddCategory -> vm.addCategory(name, done)
                                is CategoryNameRequest.RenameCategory -> vm.renameCategory(request.categoryId, name, done)
                                is CategoryNameRequest.AddSubcategory -> vm.addSubcategory(request.categoryId, name, done)
                                is CategoryNameRequest.RenameSubcategory ->
                                    vm.renameSubcategory(request.categoryId, request.subcategoryId, name, done)
                            }
                        }
                    )
                }
            }
            is ActionLibrarySheet.MigrateDelete -> host.show(onDismissRequest = backToManager) {
                val category = liveCategories.value.firstOrNull { it.id == current.categoryId }
                if (category != null) {
                    CategoryMigrationSheetContent(
                        category = category,
                        actionCount = current.actionCount,
                        categories = liveCategories.value,
                        feedback = liveCategoryFeedback.value,
                        onCancel = backToManager,
                        onMigrate = { target ->
                            vm.deleteCategory(category.id, target.id) { result ->
                                categoryFeedback = result.message
                                if (result.ok) sheet = ActionLibrarySheet.ManageCategories
                            }
                        }
                    )
                }
            }
        }
    }

    val categoryTabs = library?.categories.orEmpty()
    val selectedCategoryLabel = categoryTabs.firstOrNull { it.id == activeCategory }
        ?.let { "${it.name} ${it.count}" } ?: "全部"
    val categoryOptions = remember(categoryTabs) {
        categoryTabs.map { tab ->
            GlassDropdownOption(value = tab.id, label = "${tab.name} ${tab.count}", testTag = "action-category-${tab.id}")
        }
    }

    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val visual = LocalVisualEffects.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    // 顶部悬浮栏高度必须跨标签切换保留：切走时整页组合被销毁，普通 remember 会归零，
    // 切回来第一帧列表就按 padding≈0 从屏幕最顶端画出来、下一帧再跳回顶栏下方（闪一帧）。
    var headerHeightPx by rememberSaveable { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val bottomInset = LocalBottomContentInset.current
    val focusManager = LocalFocusManager.current
    // 动作库纵向列表专用的弹簧越界效果：只替换这一个 LazyColumn 的系统 stretch；
    // 部位 chips 行和卡片内标签横滚保持原生。
    val listOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    // 吸顶组头：LazyColumn 的 stickyHeader 只会钉在视口最顶端（也就是顶栏背后，看不见），
    // 这里改用列表状态自行推算「当前应钉在搜索框下方的大部位」，用固定浮层展示。
    val listState = rememberLazyListState()
    ResetListOnTabEnter(listState)
    // visibleItemsInfo 的 offset 不含 contentPadding：吸顶线（顶栏下 4dp）相对内容起点的阈值恒为 4dp - 12dp。
    val pinnedTopPx = with(density) { (headerHeight + ACTION_PIN_GAP).roundToPx() }
    val pinThresholdPx = with(density) { (ACTION_PIN_GAP - ACTION_LIST_TOP_GAP).roundToPx() }
    val groupsForPin = library?.groups.orEmpty()
    val groupIdByKey = remember(groupsForPin) {
        buildMap<String, String> {
            groupsForPin.forEach { group ->
                put("group-${group.categoryId}", group.categoryId)
                group.subgroups.forEach { subgroup ->
                    put("sub-${group.categoryId}-${subgroup.id}", group.categoryId)
                    subgroup.actions.forEach { action ->
                        put("action-${group.categoryId}-${subgroup.id}-${action.id}", group.categoryId)
                    }
                }
            }
        }
    }
    val pinnedGroupId by remember(listState, groupIdByKey, pinThresholdPx) {
        derivedStateOf {
            if (activeCategory != ActionLibrary.ALL_CATEGORY_ID) return@derivedStateOf null
            var resolved: String? = null
            for (item in listState.layoutInfo.visibleItemsInfo) {
                if (item.offset <= pinThresholdPx) {
                    val mapped = groupIdByKey[item.key as? String ?: ""]
                    if (mapped != null) resolved = mapped
                }
            }
            resolved
        }
    }
    // 冲撞推挤：下一个大部位的真实组头从下方滚上来、顶到当前吸顶组头底部时（屏幕顶部位于
    // 吸顶线 ～ 吸顶线+组头高度之间），按侵入量把当前吸顶组头往上顶，等把当前组头顶出吸顶线再交接。
    val pinHeaderHeightPx = with(density) { ACTION_PIN_HEADER_HEIGHT.roundToPx() }
    val pinBottomPx = pinnedTopPx + pinHeaderHeightPx
    val contentPaddingTopPx = headerHeightPx + with(density) { ACTION_LIST_TOP_GAP.roundToPx() }
    // 已经滚到吸顶线及以上的真实大部位组头：由吸顶浮层接管展示，列表里的本体隐藏，
    // 否则浮层做回弹位移/半透明入场时，底下真实组头会透出来形成“双份标题”重影。
    val dockedGroupIds by remember(listState, activeCategory, pinnedTopPx, contentPaddingTopPx) {
        derivedStateOf {
            if (activeCategory != ActionLibrary.ALL_CATEGORY_ID) return@derivedStateOf emptySet<String>()
            val docked = mutableSetOf<String>()
            for (item in listState.layoutInfo.visibleItemsInfo) {
                val key = item.key as? String ?: continue
                if (!key.startsWith("group-")) continue
                if (item.offset + contentPaddingTopPx <= pinnedTopPx) {
                    docked += key.removePrefix("group-")
                }
            }
            docked
        }
    }
    val headerPushPx by remember(listState, activeCategory, pinnedTopPx, pinBottomPx, contentPaddingTopPx) {
        derivedStateOf {
            if (activeCategory != ActionLibrary.ALL_CATEGORY_ID) return@derivedStateOf 0f
            var nextTop = Int.MAX_VALUE
            for (item in listState.layoutInfo.visibleItemsInfo) {
                val key = item.key as? String ?: continue
                if (!key.startsWith("group-")) continue
                val screenTop = item.offset + contentPaddingTopPx
                if (screenTop > pinnedTopPx && screenTop < pinBottomPx && screenTop < nextTop) {
                    nextTop = screenTop
                }
            }
            if (nextTop == Int.MAX_VALUE) 0f
            else (pinBottomPx - nextTop).coerceIn(0, pinHeaderHeightPx).toFloat()
        }
    }

    // 动作库列表错峰入场：动作库筛选/分组在后台线程算完才铺到 LazyColumn，
    // 闸门等首批分组真正出现并布局一帧后再关闭；之后切部位/搜索/滚动/展开归档都不重播。
    // 顶部页常驻保活后，从其他顶部页切回本页时重新打开闸门并递增纪元，当前可见条目重播一次错峰入场。
    val actionEnterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(actionEnterGate)
    val hasActionGroups = !library?.groups.isNullOrEmpty()
    LaunchedEffect(actionEnterGate, hasActionGroups) {
        if (!hasActionGroups) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { actionEnterGate.epoch }.collect {
            withFrameNanos { }
            actionEnterGate.close()
        }
    }

    // 首屏后台预组合时把整页拆成多帧：背景壳 → 小视口列表 → 中视口列表 → 整屏列表 → 顶栏/悬浮按钮。
    // 每帧只做一小块，避免待机一帧集中组合整页造成 20ms+ 长帧；预组合结束信号置 false 后恢复常态。
    val prewarm = LocalTopTabPrewarmSignal.current
    val pendingPrewarm = remember { prewarm.active }
    var prewarmStage by remember { mutableIntStateOf(if (pendingPrewarm) 0 else 4) }
    LaunchedEffect(pendingPrewarm) {
        if (!pendingPrewarm) {
            prewarmStage = 4
            prewarm.active = false
            return@LaunchedEffect
        }
        withFrameNanos { }
        withFrameNanos { }
        prewarmStage = 1
        withFrameNanos { }
        withFrameNanos { }
        prewarmStage = 2
        withFrameNanos { }
        withFrameNanos { }
        prewarmStage = 3
        withFrameNanos { }
        withFrameNanos { }
        prewarmStage = 4
        prewarm.active = false
    }
    val listSizeModifier = when (prewarmStage) {
        1 -> Modifier.fillMaxWidth().height(320.dp)
        2 -> Modifier.fillMaxWidth().height(760.dp)
        else -> Modifier.fillMaxSize()
    }
    Box(Modifier.fillMaxSize()) {
        // blur it as cards slide underneath, mirroring the glass bottom tab bar.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
// 用 LazyColumn 只组合屏幕内可见的动作卡片：动作多时进入页面/切部位/搜索不会再把全部
            // Panel 一次性组合+布局，消除进入动作库后的那一下卡顿。
            if (prewarmStage > 0) {
            LazyColumn(
                Modifier
                    .then(listSizeModifier)
                    .testTag("action-library-list"),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = headerHeight + ACTION_LIST_TOP_GAP,
                    bottom = bottomInset + 84.dp
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                overscrollEffect = listOverscrollEffect
            ) {
                val groups = library?.groups.orEmpty()
                // 视觉顺序索引：分组头、子分组头与动作卡片统一按从上到下每 50ms 递增错开。
                var enterIndex = 0
                if (library == null) {
                    // 首帧留白：等后台把动作库筛选/分组算完再出列表。
                } else if (groups.isEmpty()) {
                    item(key = "empty") {
                        EmptyHint(
                            when {
                                currentCount == 0 -> "动作库为空。可以导入旧备份，或新增一个动作。"
                                query.isNotBlank() -> "未找到包含“${query.trim()}”的动作"
                                else -> "这个部位还没有动作。"
                            }
                        )
                    }
                }
                groups.forEach { group ->
                    val collapsed = activeCategory == ActionLibrary.ALL_CATEGORY_ID &&
                        group.categoryId in collapsedGroups
                    if (activeCategory == ActionLibrary.ALL_CATEGORY_ID) {
                        val headerKey = "group-${group.categoryId}"
                        val headerIndex = enterIndex++
                        item(key = headerKey) {
                            val playEnter = remember(actionEnterGate, headerKey) {
                                actionEnterGate.takeForComposition()
                            }
                            StaggerEnterItem(play = playEnter, staggerIndex = headerIndex, enterGate = actionEnterGate) {
                                val docked = group.categoryId in dockedGroupIds
                                CategoryGroupHeader(
                                    name = group.categoryName,
                                    count = group.totalCount,
                                    collapsed = collapsed,
                                    onToggle = {
                                        collapsedGroups = if (collapsed) collapsedGroups - group.categoryId
                                        else collapsedGroups + group.categoryId
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 6.dp)
                                        .graphicsLayer { alpha = if (docked) 0f else 1f }
                                        .testTag("action-group-${group.categoryId}")
                                )
                            }
                        }
                    }
                    if (!collapsed) {
                        group.subgroups.forEach { subgroup ->
                            val subKey = "sub-${group.categoryId}-${subgroup.id}"
                            val subIndex = enterIndex++
                            item(key = subKey) {
                                val playEnter = remember(actionEnterGate, subKey) {
                                    actionEnterGate.takeForComposition()
                                }
                                StaggerEnterItem(play = playEnter, staggerIndex = subIndex, enterGate = actionEnterGate) {
                                    SubgroupHeader(name = subgroup.name, count = subgroup.actions.size)
                                }
                            }
                            val baseIndex = enterIndex
                            enterIndex += subgroup.actions.size
                            itemsIndexed(
                                items = subgroup.actions,
                                // 同一个动作可以同时属于同部位下的多个子分类，会在多个分组里各出现一次；
                                // key 必须带上分组前缀，否则 LazyColumn 遇到重复 key 会直接抛异常闪退。
                                key = { _, action -> "action-${group.categoryId}-${subgroup.id}-${action.id}" }
                            ) { itemIndex, action ->
                                val actionKey = "action-${group.categoryId}-${subgroup.id}-${action.id}"
                                val playEnter = remember(actionEnterGate, actionKey) {
                                    actionEnterGate.takeForComposition()
                                }
                                StaggerEnterItem(play = playEnter, staggerIndex = baseIndex + itemIndex, enterGate = actionEnterGate) {
                                    ActionLibraryCard(
                                        action = action,
                                        categoryLabels = categoryLabels,
                                        actionCategories = actionCategories,
                                        onCategoryClick = { activeCategory = it },
                                        onHistoryClick = { nav.navigate("action-history/${Uri.encode(action.id)}") },
                                        onClick = { sheet = ActionLibrarySheet.Edit(action) }
                                    )
                                }
                            }
                        }
                    }
                }
                if (library != null) {
                    // 只在动作库算完后再放入归档开关：否则它会在首帧成为 LazyColumn 唯一的 keyed item，
                    // 等分组动作插到它前面时 LazyColumn 会把滚动锚点保持在它身上，一进页面就落到列表底部。
                    item(key = "archived-toggle") {
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            LightGlassCapsuleButton(
                                text = if (showArchived) "收起归档动作" else "查看归档动作（${actions.count { it.archived }}）",
                                onClick = { showArchived = !showArchived },
                                modifier = Modifier.testTag("action-archived-toggle")
                            )
                        }
                    }
                    if (showArchived) {
                        val archivedActions = actions.filter { it.archived }
                        items(
                            items = archivedActions,
                            key = { a -> "archived-${a.id}" }
                        ) { a ->
                            ArchivedActionLibraryCard(
                                action = a,
                                onHistoryClick = { nav.navigate("action-history/${Uri.encode(a.id)}") }
                            )
                        }
                    }
                }
            }
            }
        }
        if (prewarmStage >= 4) {
        // Mirrored progressive blur behind the top chrome: strongest at the top edge and fading
        // to clear toward the chips row, so the action list reads clearly as it scrolls under.
        if (visual.useOpaqueFallback) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(headerHeight)
                    .background(colors.background)
            )
        } else {
            // 单层镜像渐变模糊（与其他标签页一致）：三层叠加重模糊在滚动时每帧要做三次全宽模糊，掉帧明显。
            ProgressiveBlurFade(
                backdrop = combined,
                tint = colors.background,
                tintIntensity = if (dark) 0.78f else 0.66f,
                fromTop = true,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerHeight + 24.dp)
            )
        }
        // 吸顶组头浮层：钉在搜索框正下方，随滚动态切换；吸顶时实时采样并模糊下方滚过的动作卡片（液态玻璃）。
        // 越界替换完全由滚动驱动（不使用时间动画）：下一个部位组头滚上来多少，当前吸顶组头就被同步
        // 顶出多少并轻微变淡，直到下一个组头抵达吸顶线完成交接；反向回滑时完全逆向落回。
        val pinnedGroup = pinnedGroupId?.let { id -> groupsForPin.firstOrNull { it.categoryId == id } }
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            PinnedGroupHeaderOverlay(
                group = pinnedGroup,
                collapsedGroupIds = collapsedGroups,
                onToggle = { categoryId ->
                    collapsedGroups = if (categoryId in collapsedGroups) collapsedGroups - categoryId
                    else collapsedGroups + categoryId
                },
                pushOffsetPx = { headerPushPx },
                pinHeaderHeightPx = pinHeaderHeightPx.toFloat(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 16.dp, end = 16.dp)
                    .padding(top = headerHeight + ACTION_PIN_GAP)
                    .fillMaxWidth()
            )
        }
        // Floating top chrome: global header → single row with glass search field + category selector.
        // It stays transparent and samples the combined backdrop so the blurred list shows through.
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height }
                    .statusBarsPadding()
            ) {
                header()
                // 搜索框 + 部位选择器合并成一行：选择器占用原“新增”的位置，新增下沉为右下角悬浮玻璃圆钮。
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassSearchField(
                        value = query,
                        onValueChange = {
                            query = it
                            activeCategory = ActionLibrary.ALL_CATEGORY_ID
                        },
                        placeholder = "搜索动作名称",
                        onSearch = { focusManager.clearFocus() },
                        modifier = Modifier.weight(1f),
                        inputModifier = Modifier.testTag("action-library-search"),
                        height = 42.dp
                    )
                    MochiDropdownSelector(
                        label = "",
                        selectedLabel = selectedCategoryLabel,
                        selectedValue = activeCategory,
                        options = categoryOptions,
                        onSelect = { activeCategory = it },
                        modifier = Modifier.width(120.dp).testTag("action-category-dropdown"),
                        triggerHeight = 42.dp,
                        textStyle = MaterialTheme.typography.bodyMedium,
                        actionLabel = "管理身体部位",
                        actionIconRes = R.drawable.ic_tune,
                        onAction = {
                            categoryFeedback = null
                            sheet = ActionLibrarySheet.ManageCategories
                        }
                    )
                }
            }
        }
        // 新增动作：与模板中心“新建模板”一致的右下角主色悬浮玻璃圆钮。
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            LiquidGlassIconButton(
                iconRes = R.drawable.ic_add,
                contentDescription = "新增动作",
                onClick = { sheet = ActionLibrarySheet.Create },
                tint = colors.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = bottomInset + 10.dp)
                    .testTag("action-create-fab")
            )
        }
        }
    }
}

/**
 * 吸顶组头的顶推式替换（纯滚动驱动，无任何时间动画）：
 * pushOffsetPx = 下一个大部位真实组头从吸顶线下方顶进来的距离（0..组头高度），
 * 当前吸顶组头同步向上位移完全相同的距离并轻微变淡；下一个组头刚好抵达吸顶线时位移满一个组头高度，
 * 交接为下一组并回到 0；反向滚动时 pushOffsetPx 逐像素减小，被顶出的标题完全逆向落回。
 * 手指停在交界处时位移保持当前滚动量，两个标题各露一部分，松手后不会有任何自动播放的动画。
 */
@Composable
private fun PinnedGroupHeaderOverlay(
    group: ActionLibraryGroup?,
    collapsedGroupIds: List<String>,
    onToggle: (String) -> Unit,
    pushOffsetPx: () -> Float,
    pinHeaderHeightPx: Float,
    modifier: Modifier = Modifier
) {
    if (group == null) return
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = LocalVisualEffects.current.useOpaqueFallback
    val pinnedShadowAlpha = if (dark) 0.36f else 0.14f
    val pinnedShadowElevation = when {
        opaque -> 0.dp
        dark -> 16.dp
        else -> 10.dp
    }
    val headerShape = RoundedCornerShape(18.dp)
    // 在组合阶段读取 push：顶推只影响这一颗小 Row，不触发整页重组。
    val push = pushOffsetPx().coerceIn(0f, pinHeaderHeightPx)
    val progress = if (pinHeaderHeightPx > 0f) push / pinHeaderHeightPx else 0f
    val fade = 1f - 0.35f * progress
    Box(modifier) {
        CategoryGroupHeader(
            name = group.categoryName,
            count = group.totalCount,
            collapsed = group.categoryId in collapsedGroupIds,
            onToggle = { onToggle(group.categoryId) },
            pinned = true,
            drawShadow = false,
            fade = fade,
            modifier = Modifier
                .fillMaxWidth()
                // 位移与阴影放在同一层且这一层 alpha 恒为 1：真机实测（120Hz）对吸顶标题逐帧
                // 改 graphicsLayer.alpha 会让 HWUI 走离屏合成/重画，跨组顶推时每帧 RT 从
                // ~12ms 飙到 ~33ms；拆成兄弟阴影层同样会退回 ~35ms。因此淡出改为只预混前景色，
                // 位移/阴影保持单层缓存，跨组不再出现连续长帧。
                .graphicsLayer {
                    this.shape = headerShape
                    shadowElevation = pinnedShadowElevation.toPx()
                    ambientShadowColor = Color.Black.copy(alpha = pinnedShadowAlpha)
                    spotShadowColor = Color.Black.copy(alpha = pinnedShadowAlpha)
                    translationY = -push
                }
                .testTag("action-pinned-group-${group.categoryId}")
        )
    }
}

/**
 * 部位组头：主色染色的不透明玻璃胶囊条（与白色动作卡片明确拉开层次），
 * chevron 旋转表示折叠/展开，右侧主色计数胶囊。吸顶时同样使用实底，保证盖在卡片上依然清晰。
 */
@Composable
private fun CategoryGroupHeader(
    name: String,
    count: Int,
    collapsed: Boolean,
    onToggle: (() -> Unit)?,
    modifier: Modifier = Modifier,
    pinned: Boolean = false,
    drawShadow: Boolean = true,
    fade: Float = 1f
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = LocalVisualEffects.current.useOpaqueFallback
    val shape = RoundedCornerShape(18.dp)
    val topColor: Color
    val bottomColor: Color
    val rimColor: Color
    if (opaque) {
        topColor = colors.surface
        bottomColor = colors.surface
        rimColor = colors.outlineVariant
    } else if (dark) {
        topColor = lerp(colors.surface, colors.primary, 0.30f)
        bottomColor = lerp(colors.surface, colors.primary, 0.22f)
        rimColor = Color.White.copy(alpha = 0.18f)
    } else {
        topColor = lerp(colors.surface, colors.primary, 0.18f)
        bottomColor = lerp(colors.surface, colors.primary, 0.12f)
        rimColor = colors.primary.copy(alpha = 0.28f)
    }
    val shadowAlpha = if (dark) 0.36f else 0.14f
    val elevation = when {
        opaque -> 0.dp
        pinned -> if (dark) 16.dp else 10.dp
        else -> if (dark) 8.dp else 4.dp
    }
    // 顶推淡出不用图层 alpha（真机会触发每帧离屏合成）；底色用真实半透明叠加，
    // 前景色则向底色预混成不透明色，避免文字被“双重变淡”。视觉与整层 65% 透明度基本一致。
    val backgroundColorTop = topColor.copy(alpha = topColor.alpha * fade)
    val backgroundColorBottom = bottomColor.copy(alpha = bottomColor.alpha * fade)
    val borderColor = rimColor.copy(alpha = rimColor.alpha * fade)
    val fadedPrimary = if (fade >= 0.999f) colors.primary else lerp(colors.surface, colors.primary, fade)
    val fadedWhite = if (fade >= 0.999f) Color.White else lerp(colors.surface, Color.White, fade)
    // 吸顶悬浮时实时采样并模糊下方滚过的动作卡片（真液态玻璃）；跟随列表滚动的普通组头仍用染色实底。
    val backdrop = LocalSurfaceBackdrop.current
    val useGlass = pinned && backdrop != null && !opaque
    Row(
        modifier
            .then(
                if (useGlass) {
                    val tint = if (dark) {
                        lerp(Color(0xFF222225), colors.primary, 0.30f).copy(alpha = 0.58f)
                    } else {
                        lerp(Color.White, colors.primary, 0.16f).copy(alpha = 0.62f)
                    }
                    Modifier
                        .then(
                            if (drawShadow) {
                                Modifier.shadow(
                                    elevation = elevation,
                                    shape = shape,
                                    clip = false,
                                    ambientColor = Color.Black.copy(alpha = shadowAlpha),
                                    spotColor = Color.Black.copy(alpha = shadowAlpha)
                                )
                            } else Modifier
                        )
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                vibrancy()
                                blur(4.dp.toPx())
                                lens(
                                    refractionHeight = 16.dp.toPx(),
                                    refractionAmount = 26.dp.toPx(),
                                    depthEffect = true
                                )
                            },
                            highlight = { if (dark) null else fitGlassHighlight() },
                            shadow = null,
                            innerShadow = {
                                InnerShadow(
                                    radius = 8.dp,
                                    offset = DpOffset(0.dp, 1.dp),
                                    color = Color.White.copy(alpha = (if (dark) 0.16f else 0.5f) * fade)
                                )
                            },
                            onDrawSurface = {
                                drawRect(tint.copy(alpha = tint.alpha * fade))
                            }
                        )
                        // 深色分组标题沿用全站统一的极浅内收高光环（不再用整圈高光描边）
                        .then(if (dark) Modifier.fitGlassEdgeHighlight(shape, alpha = 0.30f) else Modifier)
                } else {
                    Modifier
                        .then(
                            if (drawShadow) {
                                Modifier.shadow(
                                    elevation = elevation,
                                    shape = shape,
                                    clip = false,
                                    ambientColor = Color.Black.copy(alpha = shadowAlpha),
                                    spotColor = Color.Black.copy(alpha = shadowAlpha)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .background(Brush.verticalGradient(listOf(backgroundColorTop, backgroundColorBottom)), shape)
                        .then(
                            // 深色改用上下/圆角内收高光，去掉整圈 1dp 亮边；浅色保持原样
                            if (dark) Modifier.fitGlassEdgeHighlight(shape, alpha = 0.30f)
                            else Modifier.border(1.dp, borderColor, shape)
                        )
                }
            )
            .clip(shape)
            .then(
                if (onToggle != null) Modifier.clickable(role = Role.Button, onClick = onToggle)
                else Modifier
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right),
            contentDescription = if (collapsed) "展开$name" else "折叠$name",
            tint = fadedPrimary,
            modifier = Modifier.size(18.dp).rotate(if (collapsed) 0f else 90f)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            name,
            Modifier.weight(1f),
            color = fadedPrimary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(percent = 50))
                .background(fadedPrimary)
                .padding(horizontal = 9.dp, vertical = 3.dp)
        ) {
            Text("$count 个动作", color = fadedWhite, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** 子部位小标题：主色短竖条 + 名称 + 右侧计数 + 细分隔线，跟随滚动不吸顶。 */
@Composable
private fun SubgroupHeader(name: String, count: Int) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                name,
                Modifier.weight(1f),
                color = colors.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium
            )
            Text("$count 个动作", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        HorizontalDivider(color = colors.onSurface.copy(alpha = 0.08f))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionLibraryCard(
    action: ActionEntity,
    categoryLabels: Map<String, String>,
    actionCategories: List<ActionCategoryEntity>,
    onCategoryClick: (String) -> Unit,
    onHistoryClick: () -> Unit,
    onClick: () -> Unit
) {
    val mode = remember(action.bodyweightMode) {
        runCatching { BodyweightMode.valueOf(action.bodyweightMode) }.getOrDefault(BodyweightMode.EXTERNAL)
    }
    val memberships = remember(action.id, actionCategories, categoryLabels) {
        ActionLibrary.categoryIdsFor(action, actionCategories).filter { it in categoryLabels }
    }
    val shape = RoundedCornerShape(20.dp)
    val density = LocalDensity.current
    val cardCornerPx = with(density) { 20.dp.toPx() }
    val cardColor = MaterialTheme.colorScheme.surface
    val cardLayer = rememberGraphicsLayer()
    var cardBounds by remember(action.id) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("action-library-action-${action.id}")
            .onGloballyPositioned { cardBounds = it.boundsInRoot() }
            .drawWithContent {
                cardLayer.record { this@drawWithContent.drawContent() }
                drawLayer(cardLayer)
            }
            .fitActionCardSurface(shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(action.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (memberships.isEmpty()) {
                        MetaCapsule(text = "未分类")
                    } else {
                        memberships.forEach { categoryId ->
                            MetaCapsule(
                                text = categoryLabels.getValue(categoryId),
                                accent = true,
                                onClick = { onCategoryClick(categoryId) }
                            )
                        }
                    }
                    MetaCapsule(text = mode.label)
                    val recordCapsule = action.resolvedRecordMode().capsule
                    if (recordCapsule.isNotEmpty()) MetaCapsule(text = recordCapsule)
                }
            }
            LightGlassCapsuleButton(
                text = "历史",
                onClick = {
                    com.fitnote.app.ui.components.ContainerSourceRegistry.record("action-history/${action.id}", cardBounds, cardCornerPx, cardColor, cardLayer)
                    onHistoryClick()
                },
                modifier = Modifier.testTag("action-history-${action.id}")
            )
        }
    }
}

@Composable
private fun ArchivedActionLibraryCard(action: ActionEntity, onHistoryClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val density = LocalDensity.current
    val cardCornerPx = with(density) { 20.dp.toPx() }
    val cardColor = MaterialTheme.colorScheme.surface
    val cardLayer = rememberGraphicsLayer()
    var cardBounds by remember(action.id) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("archived-action-${action.id}")
            .onGloballyPositioned { cardBounds = it.boundsInRoot() }
            .drawWithContent {
                cardLayer.record { this@drawWithContent.drawContent() }
                drawLayer(cardLayer)
            }
            .fitActionCardSurface(shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                action.name,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            LightGlassCapsuleButton(
                text = "历史",
                onClick = {
                    com.fitnote.app.ui.components.ContainerSourceRegistry.record("action-history/${action.id}", cardBounds, cardCornerPx, cardColor, cardLayer)
                    onHistoryClick()
                },
                modifier = Modifier.testTag("archived-action-history-${action.id}")
            )
        }
        Text(
            "旧版本缺失动作，仅供历史解释，不能用于新模板。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * 动作库卡片：扁平纯色卡（浅 #FFFFFF / 深 #1C1C1C），保留原来的柔和投影，去掉高亮描边与渐变。
 * 动作卡贴在列表里随内容滚动，玻璃没有可采样的背景，扁平更干净。
 */
@Composable
private fun Modifier.fitActionCardSurface(shape: Shape): Modifier =
    fitFlatCardSurface(shape = shape, shadowElevation = 8.dp, shadowAlpha = if (isDarkBackground()) 0.42f else 0.14f)

/** 卡片元信息小胶囊：部位为可点主色浅底，动作模式 / 单侧为中性底纯展示。 */
@Composable
private fun MetaCapsule(
    text: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
    val background = if (accent) colors.primary.copy(alpha = 0.12f) else colors.onSurface.copy(alpha = 0.07f)
    val foreground = if (accent) colors.primary else colors.onSurfaceVariant
    val base = modifier
        .clip(shape)
        .background(background, shape)
        .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .padding(horizontal = 9.dp, vertical = 4.dp)
    Text(
        text = text,
        modifier = base,
        color = foreground,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (accent) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1
    )
}

/**
 * 列表层内的扁平小胶囊：纯色填充（浅 #FFFFFF / 深 #1C1C1C）+ 轻阴影，无渐变无高光边。
 * 用于动作卡内的「历史」小胶囊与列表底部的归档开关。
 */
@Composable
private fun Modifier.fitLightGlassCapsule(shape: Shape): Modifier {
    val dark = isDarkBackground()
    return fitFlatCardSurface(shape = shape, shadowElevation = 4.dp, shadowAlpha = if (dark) 0.26f else 0.08f)
}

@Composable
private fun isDarkBackground(): Boolean =
    MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
private fun LightGlassCapsuleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier
            .fitLightGlassCapsule(shape)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = contentColor, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionEditorSheetContent(
    vm: FitNoteViewModel,
    existing: ActionEntity?,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>,
    onDismiss: () -> Unit
) {
    val orderedCategories = categories.sortedWith(compareBy<CategoryEntity> { it.position }.thenBy { it.id })
    val initialCategories = if (existing == null) emptyList() else {
        ActionLibrary.categoryIdsFor(existing, actionCategories).filter { id ->
            orderedCategories.any { it.id == id }
        }
    }
    val initialSubcategories = if (existing == null) emptySet() else {
        initialCategories.flatMap { categoryId ->
            ActionLibrary.subcategoryIdsFor(existing, categoryId, subcategories, actionSubcategories)
                .map { categoryId to it }
        }.toSet()
    }
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var chosenCategories by remember(existing?.id) { mutableStateOf(initialCategories.toSet()) }
    var chosenSubcategories by remember(existing?.id) { mutableStateOf(initialSubcategories) }
    var recordMode by remember(existing?.id) { mutableStateOf(existing.resolvedRecordMode()) }
    var mode by remember(existing?.id) { mutableStateOf(existing?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL) }
    val canSave = name.trim().isNotEmpty() && chosenCategories.isNotEmpty()
    Column(
        Modifier
            .fillMaxWidth()
            // 抽屉按内容自然高度展开；选部位后新增细分部位会撑高内容，宿主自动抬高抽屉；超过最高档时内部滚动。
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp)
            .testTag("action-editor-sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                if (existing == null) "新增动作" else "编辑动作",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (existing == null) "填写动作名称并选择训练部位，保存后即可在模板中使用。"
                else "修改名称、部位或动作模式，历史记录与统计口径不变。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("action-name"), label = { Text("动作名称") }, singleLine = true)
        Text("身体部位（可多选）", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            orderedCategories.forEach { category ->
                LiquidGlassFilterChip(
                    selected = category.id in chosenCategories,
                    onClick = {
                        chosenCategories = if (category.id in chosenCategories) {
                            chosenSubcategories = chosenSubcategories.filterNot { it.first == category.id }.toSet()
                            chosenCategories - category.id
                        } else {
                            chosenCategories + category.id
                        }
                    },
                    label = category.name,
                    role = Role.Checkbox,
                    modifier = Modifier.testTag("editor-category-${category.id}")
                )
            }
        }
        orderedCategories.filter { it.id in chosenCategories }.forEach { category ->
            val definitions = subcategories.filter { it.categoryId == category.id }
                .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
            if (definitions.isNotEmpty()) {
                Text("${category.name} · 细分部位", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    definitions.forEach { subcategory ->
                        val selection = category.id to subcategory.id
                        LiquidGlassFilterChip(
                            selected = selection in chosenSubcategories,
                            onClick = {
                                chosenSubcategories = if (selection in chosenSubcategories) {
                                    chosenSubcategories - selection
                                } else {
                                    chosenSubcategories + selection
                                }
                            },
                            label = subcategory.name,
                            role = Role.Checkbox,
                            modifier = Modifier.testTag("editor-subcategory-${category.id}-${subcategory.id}")
                        )
                    }
                }
            }
        }
        if (!canSave) {
            Text("请输入动作名称并至少选择一个身体部位。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        Text("动作模式", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BodyweightMode.entries.forEach { m ->
                LiquidGlassFilterChip(
                    selected = m == mode,
                    onClick = { mode = m },
                    label = m.label,
                    role = Role.RadioButton
                )
            }
        }
        Text("记录方式", fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionRecordMode.entries.forEach { m ->
                LiquidGlassFilterChip(
                    selected = m == recordMode,
                    onClick = { recordMode = m },
                    label = m.label,
                    role = Role.RadioButton,
                    modifier = Modifier.weight(1f).testTag("editor-record-mode-${m.key}")
                )
            }
        }
        if (existing?.archived == true) Text("归档动作不能重新启用。")
        if (existing != null && existing.deletedAt == null) {
            TextButton(onClick = { vm.deleteAction(existing.id); onDismiss() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("软删除动作", color = MaterialTheme.colorScheme.error)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            LiquidGlassButton(
                text = "保存",
                onClick = {
                    val categoryValue = orderedCategories.filter { it.id in chosenCategories }
                        .joinToString("|") { it.id }
                    val subcategoryValue = orderedCategories.filter { it.id in chosenCategories }.flatMap { category ->
                        subcategories.filter { it.categoryId == category.id }
                            .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
                            .filter { (category.id to it.id) in chosenSubcategories }
                            .map { "${category.id}:${it.id}" }
                    }.joinToString("|")
                    vm.addOrUpdateAction(
                        existing?.id, name, categoryValue, subcategoryValue,
                        recordMode, mode, existing?.createdAt ?: System.currentTimeMillis()
                    )
                    onDismiss()
                },
                enabled = canSave,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("save-action")
            )
        }
    }
}

@Composable
private fun CategoryManagerSheetContent(
    actions: List<ActionEntity>,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>,
    feedback: String?,
    onAddCategory: () -> Unit,
    onRenameCategory: (CategoryEntity) -> Unit,
    onAddSubcategory: (CategoryEntity) -> Unit,
    onRenameSubcategory: (String, SubcategoryEntity) -> Unit,
    onDeleteCategory: (CategoryEntity) -> Unit,
    onDeleteSubcategory: (String, SubcategoryEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val dividerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp)
            .testTag("category-manager-sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("管理身体部位", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "部位和子部位会随备份保存。删除仍有动作的部位前必须先选择迁移目标。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            // 右上角 × 关闭弹层（原底部「完成」文字按钮不再保留）。
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("category-manager-close"))
        }
        feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
        LiquidGlassButton(
            text = "新增部位",
            onClick = onAddCategory,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth().testTag("add-category")
        )
        categories.sortedBy { it.position }.forEach { category ->
            val linkedActions = linkedActionIds(category.id, actions, actionCategories, actionSubcategories)
            HorizontalDivider(color = dividerColor)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(category.name + if (category.isDefault) " · 默认" else "", fontWeight = FontWeight.Bold)
                    Text("${linkedActions.size} 个动作", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(
                    onClick = { onRenameCategory(category) },
                    modifier = Modifier.testTag("rename-category-${category.id}")
                ) { Text("重命名") }
                TextButton(
                    onClick = { onDeleteCategory(category) },
                    modifier = Modifier.testTag("delete-category-${category.id}")
                ) { Text("删除", color = MaterialTheme.colorScheme.error) }
            }
            subcategories.filter { it.categoryId == category.id }.sortedBy { it.position }.forEach { sub ->
                Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("· ${sub.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        onClick = { onRenameSubcategory(category.id, sub) },
                        modifier = Modifier.testTag("rename-subcategory-${category.id}-${sub.id}")
                    ) { Text("改名", style = MaterialTheme.typography.bodySmall) }
                    TextButton(
                        onClick = { onDeleteSubcategory(category.id, sub) },
                        modifier = Modifier.testTag("delete-subcategory-${category.id}-${sub.id}")
                    ) {
                        Text("删除", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            TextButton(
                onClick = { onAddSubcategory(category) },
                modifier = Modifier.testTag("add-subcategory-${category.id}")
            ) { Text("＋ 添加子部位") }
        }
        Text("至少保留一个部位；名称不能为空，也不能与同级名称重复。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CategoryNameSheetContent(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String, (CategoryCommandResult) -> Unit) -> Unit
) {
    var value by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value, { value = it; error = null }, Modifier.fillMaxWidth().testTag("category-name-input"),
            label = { Text("名称") }, singleLine = true
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            LiquidGlassButton(
                text = "保存",
                onClick = {
                    onConfirm(value) { result ->
                        if (result.ok) onDismiss() else error = result.message
                    }
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("category-name-save")
            )
        }
    }
}

@Composable
private fun CategoryMigrationSheetContent(
    category: CategoryEntity,
    actionCount: Int,
    categories: List<CategoryEntity>,
    feedback: String?,
    onCancel: () -> Unit,
    onMigrate: (CategoryEntity) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("迁移动作后删除 ${category.name}？", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "仍有 $actionCount 个动作使用这个部位。请选择接收全部动作的目标部位，或取消删除。动作及历史记录的身份不会改变。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        feedback?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
        }
        categories.filter { it.id != category.id }.sortedBy { it.position }.forEach { target ->
            LiquidGlassButton(
                text = "迁移到 ${target.name} 并删除",
                onClick = { onMigrate(target) },
                contentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().testTag("migrate-${category.id}-to-${target.id}")
            )
        }
        LiquidGlassButton(
            text = "取消删除",
            onClick = onCancel,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private sealed interface ActionLibrarySheet {
    data object Create : ActionLibrarySheet
    data class Edit(val action: ActionEntity) : ActionLibrarySheet
    data object ManageCategories : ActionLibrarySheet
    data class CategoryName(val request: CategoryNameRequest) : ActionLibrarySheet
    data class MigrateDelete(val categoryId: String, val actionCount: Int) : ActionLibrarySheet
}

private sealed interface CategoryNameRequest {
    val title: String
    val initial: String

    data object AddCategory : CategoryNameRequest {
        override val title: String = "新增部位"
        override val initial: String = ""
    }

    data class RenameCategory(val categoryId: String, val name: String) : CategoryNameRequest {
        override val title: String get() = "重命名 $name"
        override val initial: String get() = name
    }

    data class AddSubcategory(val categoryId: String, val categoryName: String) : CategoryNameRequest {
        override val title: String get() = "为 $categoryName 添加子部位"
        override val initial: String = ""
    }

    data class RenameSubcategory(val categoryId: String, val subcategoryId: String, val name: String) : CategoryNameRequest {
        override val title: String get() = "重命名 $name"
        override val initial: String get() = name
    }
}

