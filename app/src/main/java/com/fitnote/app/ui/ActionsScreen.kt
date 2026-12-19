package com.fitnote.app.ui

import com.fitnote.app.ui.components.LocalBottomContentInset

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryCommandResult
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.data.linkedActionIds
import com.fitnote.app.domain.ActionLibrary
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.ProgressiveTopBlur
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionsScreen(vm: FitNoteViewModel, nav: NavController, header: @Composable () -> Unit = {}) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var activeCategory by remember { mutableStateOf(ActionLibrary.ALL_CATEGORY_ID) }
    var collapsedGroups by remember { mutableStateOf(emptySet<String>()) }
    var sheet by remember { mutableStateOf<ActionLibrarySheet?>(null) }
    var categoryFeedback by remember { mutableStateOf<String?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    val library = remember(
        actions, categories, subcategories, actionCategories, actionSubcategories, activeCategory, query
    ) {
        ActionLibrary.browse(
            actions, categories, subcategories, actionCategories, actionSubcategories,
            selectedCategoryId = activeCategory, query = query
        )
    }
    LaunchedEffect(activeCategory, library.categories) {
        if (library.categories.none { it.id == activeCategory }) {
            activeCategory = ActionLibrary.ALL_CATEGORY_ID
        }
    }
    val categoryLabels = categories.associate { it.id to it.name }
    val currentCount = library.totalCount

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

    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val visual = LocalVisualEffects.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val bottomInset = LocalBottomContentInset.current

    Box(Modifier.fillMaxSize()) {
        // The scrolling action list is recorded on its own layer so the floating top chrome can
        // blur it as cards slide underneath, mirroring the glass bottom tab bar.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = headerHeight + 8.dp, bottom = bottomInset),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            if (library.groups.isEmpty()) {
                EmptyHint(
                    when {
                        currentCount == 0 -> "动作库为空。可以导入旧备份，或新增一个动作。"
                        query.isNotBlank() -> "未找到包含“${query.trim()}”的动作"
                        else -> "这个部位还没有动作。"
                    }
                )
            }
            library.groups.forEach { group ->
                val collapsed = activeCategory == ActionLibrary.ALL_CATEGORY_ID &&
                    group.categoryId in collapsedGroups
                if (activeCategory == ActionLibrary.ALL_CATEGORY_ID) {
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable {
                                collapsedGroups = if (collapsed) collapsedGroups - group.categoryId
                                else collapsedGroups + group.categoryId
                            }
                            .padding(vertical = 4.dp)
                            .testTag("action-group-${group.categoryId}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (collapsed) "▸" else "▾", color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(group.categoryName, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                        Text("${group.totalCount}个动作", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (!collapsed) {
                    group.subgroups.forEach { subgroup ->
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("●", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.width(7.dp))
                            Text(subgroup.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                            Text("${subgroup.actions.size}个动作", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        subgroup.actions.forEach { action ->
                            Panel(
                                Modifier.fillMaxWidth()
                                    .clickable { sheet = ActionLibrarySheet.Edit(action) }
                                    .testTag("action-library-action-${action.id}")
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Text(action.name, fontWeight = FontWeight.Bold)
                                        Row(
                                            Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            val memberships = ActionLibrary.categoryIdsFor(action, actionCategories)
                                                .filter { it in categoryLabels }
                                            if (memberships.isEmpty()) {
                                                Text("未分类", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                            }
                                            memberships.forEach { categoryId ->
                                                Text(
                                                    categoryLabels.getValue(categoryId),
                                                    Modifier.clickable { activeCategory = categoryId }
                                                        .padding(vertical = 1.dp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                        val mode = runCatching { BodyweightMode.valueOf(action.bodyweightMode) }
                                            .getOrDefault(BodyweightMode.EXTERNAL)
                                        Text(
                                            mode.label + if (action.isUnilateral) " · 单侧" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        TextButton(
                                            onClick = { nav.navigate("action-history/${Uri.encode(action.id)}") },
                                            modifier = Modifier.testTag("action-history-${action.id}")
                                        ) { Text("历史") }
                                        Text("编辑", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            TextButton(onClick = { showArchived = !showArchived }) { Text(if (showArchived) "收起归档动作" else "查看归档动作（${actions.count { it.archived }})") }
            if (showArchived) actions.filter { it.archived }.forEach { a ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(
                            onClick = { nav.navigate("action-history/${Uri.encode(a.id)}") },
                            modifier = Modifier.testTag("archived-action-history-${a.id}")
                        ) { Text("历史") }
                    }
                    Text("旧版本缺失动作，仅供历史解释，不能用于新模板。", style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(26.dp))
            }
        }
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
            ProgressiveTopBlur(
                backdrop = combined,
                tint = colors.background,
                tintIntensity = if (dark) 0.78f else 0.66f,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerHeight + 24.dp)
            )
        }
        // Floating top chrome: global header → page title → search field → category chips.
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
                ScreenTitle(subtitle = "当前 $currentCount 个动作", action = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            categoryFeedback = null
                            sheet = ActionLibrarySheet.ManageCategories
                        }) { Text("管理部位") }
                        Button(onClick = { sheet = ActionLibrarySheet.Create }) { Text("新增") }
                    }
                })
                OutlinedTextField(
                    query,
                    {
                        query = it
                        activeCategory = ActionLibrary.ALL_CATEGORY_ID
                    },
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("action-library-search"),
                    label = { Text("搜索动作名称") },
                    singleLine = true
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    library.categories.forEach { category ->
                        LiquidGlassFilterChip(
                            selected = activeCategory == category.id,
                            onClick = { activeCategory = category.id },
                            label = "${category.name} ${category.count}",
                            modifier = Modifier.testTag("action-category-${category.id}")
                        )
                    }
                }
            }
        }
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
    var unilateral by remember(existing?.id) { mutableStateOf(existing?.isUnilateral ?: false) }
    var mode by remember(existing?.id) { mutableStateOf(existing?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL) }
    val canSave = name.trim().isNotEmpty() && chosenCategories.isNotEmpty()
    Column(
        Modifier
            .fillMaxWidth()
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(unilateral, { unilateral = it })
            Text("单侧动作（容量按两侧计算）")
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
                        unilateral, mode, existing?.createdAt ?: System.currentTimeMillis()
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("管理身体部位", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "部位和子部位会随备份保存。删除仍有动作的部位前必须先选择迁移目标。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            LiquidGlassButton(text = "完成", onClick = onDismiss, compact = true)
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