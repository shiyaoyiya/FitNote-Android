package com.fitnote.app.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.CategoryCommandResult
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.data.linkedActionIds
import com.fitnote.app.domain.ActionLibrary
import com.fitnote.app.domain.BodyweightMode

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActionsScreen(vm: FitNoteViewModel, nav: NavController) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var activeCategory by remember { mutableStateOf(ActionLibrary.ALL_CATEGORY_ID) }
    var collapsedGroups by remember { mutableStateOf(emptySet<String>()) }
    var editing by remember { mutableStateOf<ActionEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    var managingCategories by remember { mutableStateOf(false) }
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
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("动作库", "当前 $currentCount 个动作", action = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { managingCategories = true }) { Text("管理部位") }
                Button(onClick = { creating = true }) { Text("新增") }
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
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            library.categories.forEach { category ->
                FilterChip(
                    activeCategory == category.id,
                    { activeCategory = category.id },
                    modifier = Modifier.testTag("action-category-${category.id}"),
                    label = { Text("${category.name} ${category.count}") }
                )
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    .clickable { editing = action }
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
    if (creating || editing != null) {
        ActionEditor(
            vm, editing, categories, subcategories, actionCategories, actionSubcategories,
            onDismiss = { creating = false; editing = null }
        )
    }
    if (managingCategories) {
        CategoryManager(
            vm, actions, categories, subcategories, actionCategories, actionSubcategories,
            onDismiss = { managingCategories = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionEditor(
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
    var unilateral by remember { mutableStateOf(existing?.isUnilateral ?: false) }
    var mode by remember { mutableStateOf(existing?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL) }
    val canSave = name.trim().isNotEmpty() && chosenCategories.isNotEmpty()
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "新增动作" else "编辑动作") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.testTag("action-name"), label = { Text("动作名称") }, singleLine = true)
            Text("身体部位（可多选）", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                orderedCategories.forEach { category ->
                    FilterChip(category.id in chosenCategories, {
                        chosenCategories = if (category.id in chosenCategories) {
                            chosenSubcategories = chosenSubcategories.filterNot { it.first == category.id }.toSet()
                            chosenCategories - category.id
                        } else {
                            chosenCategories + category.id
                        }
                    }, label = { Text(category.name) }, modifier = Modifier.testTag("editor-category-${category.id}"))
                }
            }
            orderedCategories.filter { it.id in chosenCategories }.forEach { category ->
                val definitions = subcategories.filter { it.categoryId == category.id }
                    .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
                if (definitions.isNotEmpty()) {
                    Text("${category.name} · 细分部位", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        definitions.forEach { subcategory ->
                            val selection = category.id to subcategory.id
                            FilterChip(selection in chosenSubcategories, {
                                chosenSubcategories = if (selection in chosenSubcategories) {
                                    chosenSubcategories - selection
                                } else {
                                    chosenSubcategories + selection
                                }
                            }, label = { Text(subcategory.name) }, modifier = Modifier.testTag("editor-subcategory-${category.id}-${subcategory.id}"))
                        }
                    }
                }
            }
            if (!canSave) {
                Text("请输入动作名称并至少选择一个身体部位。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Text("动作模式", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BodyweightMode.entries.forEach { m -> FilterChip(m == mode, { mode = m }, label = { Text(m.label) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(unilateral, { unilateral = it }); Text("单侧动作（容量按两侧计算）") }
            if (existing?.archived == true) Text("归档动作不能重新启用。")
            if (existing != null && existing.deletedAt == null) TextButton(onClick = { vm.deleteAction(existing.id); onDismiss() }) { Text("软删除动作", color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = {
        Button(onClick = {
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
        }, Modifier.testTag("save-action"), enabled = canSave) { Text("保存") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}

@Composable
private fun CategoryManager(
    vm: FitNoteViewModel,
    actions: List<ActionEntity>,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>,
    onDismiss: () -> Unit
) {
    var addingCategory by remember { mutableStateOf(false) }
    var renamingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<Pair<CategoryEntity, Int>?>(null) }
    var addingSubcategoryTo by remember { mutableStateOf<CategoryEntity?>(null) }
    var renamingSubcategory by remember { mutableStateOf<Pair<String, SubcategoryEntity>?>(null) }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("管理身体部位") },
        text = {
            Column(
                Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                feedback?.let { Text(it, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold) }
                Text("部位和子部位会随备份保存。删除仍有动作的部位前必须先选择迁移目标。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { addingCategory = true }, Modifier.fillMaxWidth()) { Text("新增部位") }
                categories.sortedBy { it.position }.forEach { category ->
                    val linkedActions = linkedActionIds(category.id, actions, actionCategories, actionSubcategories)
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(category.name + if (category.isDefault) " · 默认" else "", fontWeight = FontWeight.Bold)
                            Text("${linkedActions.size} 个动作", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(
                            onClick = { renamingCategory = category },
                            modifier = Modifier.testTag("rename-category-${category.id}")
                        ) { Text("重命名") }
                        TextButton(
                            onClick = {
                                vm.deleteCategory(category.id) { result ->
                                    feedback = result.message
                                    if (result.needsMigration) pendingDelete = category to result.affectedActions
                                }
                            },
                            modifier = Modifier.testTag("delete-category-${category.id}")
                        ) { Text("删除", color = MaterialTheme.colorScheme.error) }
                    }
                    subcategories.filter { it.categoryId == category.id }.sortedBy { it.position }.forEach { sub ->
                        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("· ${sub.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                            TextButton(
                                onClick = { renamingSubcategory = category.id to sub },
                                modifier = Modifier.testTag("rename-subcategory-${category.id}-${sub.id}")
                            ) { Text("改名", style = MaterialTheme.typography.bodySmall) }
                            TextButton(onClick = {
                                vm.deleteSubcategory(category.id, sub.id) { result -> feedback = result.message }
                            }, modifier = Modifier.testTag("delete-subcategory-${category.id}-${sub.id}")) {
                                Text("删除", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    TextButton(
                        onClick = { addingSubcategoryTo = category },
                        modifier = Modifier.testTag("add-subcategory-${category.id}")
                    ) { Text("＋ 添加子部位") }
                }
                Text("至少保留一个部位；名称不能为空，也不能与同级名称重复。", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("完成") } }
    )

    addingCategory.takeIf { it }?.let {
        NameEditorDialog("新增部位", "", onDismiss = { addingCategory = false }, onConfirm = { name, done ->
            vm.addCategory(name, done)
        })
    }
    renamingCategory?.let { category ->
        NameEditorDialog("重命名 ${category.name}", category.name, onDismiss = { renamingCategory = null }, onConfirm = { name, done ->
            vm.renameCategory(category.id, name, done)
        })
    }
    addingSubcategoryTo?.let { category ->
        NameEditorDialog("为 ${category.name} 添加子部位", "", onDismiss = { addingSubcategoryTo = null }, onConfirm = { name, done ->
            vm.addSubcategory(category.id, name, done)
        })
    }
    renamingSubcategory?.let { (categoryId, sub) ->
        NameEditorDialog("重命名 ${sub.name}", sub.name, onDismiss = { renamingSubcategory = null }, onConfirm = { name, done ->
            vm.renameSubcategory(categoryId, sub.id, name, done)
        })
    }
    pendingDelete?.let { (category, actionCount) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("迁移动作后删除 ${category.name}？") },
            text = {
                Column(
                    Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("仍有 $actionCount 个动作使用这个部位。请选择接收全部动作的目标部位，或取消删除。动作及历史记录的身份不会改变。")
                    categories.filter { it.id != category.id }.sortedBy { it.position }.forEach { target ->
                        OutlinedButton(
                            onClick = {
                                vm.deleteCategory(category.id, target.id) { result ->
                                    feedback = result.message
                                    if (result.ok) pendingDelete = null
                                }
                            },
                            Modifier.fillMaxWidth().testTag("migrate-${category.id}-to-${target.id}")
                        ) { Text("迁移到 ${target.name} 并删除") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消删除") } }
        )
    }
}

@Composable
private fun NameEditorDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String, (CategoryCommandResult) -> Unit) -> Unit
) {
    var value by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value, { value = it; error = null }, Modifier.fillMaxWidth().testTag("category-name-input"),
                    label = { Text("名称") }, singleLine = true
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(value) { result ->
                    if (result.ok) onDismiss() else error = result.message
                }
            }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
