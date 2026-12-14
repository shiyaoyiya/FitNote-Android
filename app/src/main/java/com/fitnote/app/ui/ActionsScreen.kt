package com.fitnote.app.ui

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
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.Analytics

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActionsScreen(vm: FitNoteViewModel) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("全部") }
    var editing by remember { mutableStateOf<ActionEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var showArchived by remember { mutableStateOf(false) }
    val current = actions.filter { !it.archived && it.deletedAt == null }
    val categoryIds = (categories.sortedBy { it.position }.map { it.id } + Analytics.partNames.keys).distinct()
    val categoryLabels = Analytics.partNames + categories.associate { it.id to it.name }
    val shown = current.filter { a ->
        (category == "全部" || a.categories.split('|').contains(category) ||
            actionCategories.any { it.actionId == a.id && it.categoryId == category }) &&
            (query.isBlank() || a.name.contains(query.trim(), ignoreCase = true) || a.categoryName.contains(query.trim(), ignoreCase = true))
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("动作库", "当前 ${current.size} 个动作", action = {
            Button(onClick = { creating = true }) { Text("新增") }
        })
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), label = { Text("搜索动作或部位") }, singleLine = true)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            (listOf("全部") + categoryIds).forEach { c ->
                FilterChip(category == c, { category = c }, label = { Text(if (c == "全部") c else categoryLabels[c] ?: c) })
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (shown.isEmpty()) EmptyHint(if (current.isEmpty()) "动作库为空。可以导入旧备份，或新增一个动作。" else "没有符合条件的动作。")
            shown.forEach { action ->
                Panel(Modifier.fillMaxWidth().clickable { editing = action }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(action.name, fontWeight = FontWeight.Bold)
                            val categoryText = action.categories.split('|').filter { it.isNotBlank() }.joinToString(" · ") { categoryLabels[it] ?: it }.ifBlank { "未分类" }
                            val selectedSubcategoryIds = actionSubcategories.filter { it.actionId == action.id }.map { it.subcategoryId }.toSet()
                            val subcategoryText = subcategories.filter { it.id in selectedSubcategoryIds }.joinToString(" · ") { it.name }
                            Text(categoryText + (if (subcategoryText.isNotBlank()) " / $subcategoryText" else "") +
                                " · ${runCatching { BodyweightMode.valueOf(action.bodyweightMode) }.getOrDefault(BodyweightMode.EXTERNAL).label}" +
                                if (action.isUnilateral) " · 单侧" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("编辑", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            TextButton(onClick = { showArchived = !showArchived }) { Text(if (showArchived) "收起归档动作" else "查看归档动作（${actions.count { it.archived }})") }
            if (showArchived) actions.filter { it.archived }.forEach { a ->
                Panel(Modifier.fillMaxWidth()) { Text(a.name, fontWeight = FontWeight.SemiBold); Text("旧版本缺失动作，仅供历史解释，不能用于新模板。", style = MaterialTheme.typography.bodySmall) }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
    if (creating || editing != null) {
        ActionEditor(vm, editing, onDismiss = { creating = false; editing = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionEditor(vm: FitNoteViewModel, existing: ActionEntity?, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var categories by remember { mutableStateOf(existing?.categories.orEmpty()) }
    var subcategories by remember { mutableStateOf(existing?.subcategories.orEmpty()) }
    var unilateral by remember { mutableStateOf(existing?.isUnilateral ?: false) }
    var mode by remember { mutableStateOf(existing?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(if (existing == null) "新增动作" else "编辑动作") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(name, { name = it }, Modifier.testTag("action-name"), label = { Text("动作名称") }, singleLine = true)
            Text("部位（可多选）", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val chosen = categories.split('|').filter { it.isNotBlank() }.toSet()
                Analytics.partNames.forEach { (key, label) ->
                    FilterChip(key in chosen, {
                        val next = if (key in chosen) chosen - key else chosen + key
                        categories = Analytics.partNames.keys.filter { it in next }.joinToString("|")
                    }, label = { Text(label) })
                }
            }
            OutlinedTextField(subcategories, { subcategories = it }, label = { Text("子分类，用逗号分隔（可选）") }, singleLine = true)
            Text("动作模式", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BodyweightMode.entries.forEach { m -> FilterChip(m == mode, { mode = m }, label = { Text(m.label) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(unilateral, { unilateral = it }); Text("单侧动作（容量按两侧计算）") }
            if (existing?.archived == true) Text("归档动作不能重新启用。")
            if (existing != null && existing.deletedAt == null) TextButton(onClick = { vm.deleteAction(existing.id); onDismiss() }) { Text("软删除动作", color = MaterialTheme.colorScheme.error) }
        }
    }, confirmButton = {
        Button(onClick = { vm.addOrUpdateAction(existing?.id, name, categories, subcategories, unilateral, mode, existing?.createdAt ?: System.currentTimeMillis()); onDismiss() }, Modifier.testTag("save-action")) { Text("保存") }
    }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
