package com.fitnote.app.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun TrainingHubScreen(vm: FitNoteViewModel, nav: NavController) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val today = LocalDate.now().toString()
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("训练", "选择模板开始，或整理你的计划")
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(tab == 0, { tab = 0 }, text = { Text("开始训练") })
            Tab(tab == 1, { tab = 1 }, text = { Text("训练模板") })
        }
        if (tab == 0) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (days.any { it.date == today }) {
                    Panel(Modifier.fillMaxWidth().clickable { nav.navigate("workout/$today") }) {
                        Text("今天已有训练安排", fontWeight = FontWeight.Bold)
                        Text("继续录入，或查看当前状态。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val active = templates.filter { it.deletedAt == null }
                if (active.isEmpty()) EmptyHint("还没有可用模板。导入旧备份，或到“训练模板”新建一个。")
                active.forEach { tpl ->
                    val count = templateActions.filter { it.templateId == tpl.id }.size
                    Panel(Modifier.fillMaxWidth().clickable {
                        if (days.none { it.date == today }) vm.applyTemplate(today, tpl.id)
                        nav.navigate("workout/$today")
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(14.dp).background(colorFromHex(tpl.color), CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) { Text(tpl.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold); Text("$count 个动作") }
                            Text("开始", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { nav.navigate("template/_new") }, Modifier.fillMaxWidth()) { Text("新建模板") }
                val all = templates.sortedWith(compareBy<TemplateEntity> { it.deletedAt != null }.thenBy { it.position })
                if (all.isEmpty()) EmptyHint("暂无模板。模板保存动作、目标组数和颜色，历史训练日会保留自己的快照。")
                all.forEach { tpl ->
                    val links = templateActions.filter { it.templateId == tpl.id }.sortedBy { it.position }
                    Panel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(13.dp).background(colorFromHex(tpl.color), CircleShape)); Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tpl.name, fontWeight = FontWeight.Bold)
                                Text(if (tpl.deletedAt != null) "已删除 · 仅供历史保留" else links.joinToString(" · ") { l -> actions.firstOrNull { it.id == l.actionId }?.name ?: "归档动作" }.take(70),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (tpl.deletedAt == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { nav.navigate("template/${tpl.id}") }) { Text("编辑") }
                            TextButton(onClick = { vm.deleteTemplate(tpl.id) }) { Text("删除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TemplateEditorScreen(vm: FitNoteViewModel, nav: NavController, id: String) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val existing = templates.firstOrNull { it.id == id }
    var name by remember(id) { mutableStateOf(existing?.name.orEmpty()) }
    var color by remember(id) { mutableStateOf(existing?.color ?: "#378BFF") }
    val selected = remember(id) { mutableStateListOf<String>() }
    val targets = remember(id) { mutableStateMapOf<String, Int>() }
    LaunchedEffect(id, templateActions.size) {
        if (selected.isEmpty()) templateActions.filter { it.templateId == id }.sortedBy { it.position }.forEach { selected += it.actionId; targets[it.actionId] = it.targetSets.coerceAtLeast(1) }
    }
    val activeActions = actions.filter { !it.archived && it.deletedAt == null }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.popBackStack() }) { Text("返回") }; Text(if (existing == null) "新建模板" else "编辑模板", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("template-name"), label = { Text("模板名称") }, singleLine = true)
        Text("模板颜色", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8").forEach { c ->
                Box(Modifier.size(34.dp).background(colorFromHex(c), CircleShape).clickable { color = c }, contentAlignment = Alignment.Center) { if (color == c) Text("✓", color = Color.White) }
            }
        }
        Text("已选动作与目标组数", fontWeight = FontWeight.SemiBold)
        if (selected.isEmpty()) Text("在下方选择动作。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        selected.forEachIndexed { index, actionId ->
            val action = actions.firstOrNull { it.id == actionId }
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(action?.name ?: "归档动作", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { if (index > 0) { val prev = selected[index - 1]; selected[index] = prev; selected[index - 1] = actionId } }) { Text("↑") }
                    TextButton(onClick = { if (index < selected.lastIndex) { val next = selected[index + 1]; selected[index] = next; selected[index + 1] = actionId } }) { Text("↓") }
                    OutlinedButton(onClick = { targets[actionId] = (targets[actionId] ?: 1).minus(1).coerceAtLeast(1) }) { Text("−") }
                    Text(" ${targets[actionId] ?: 1} 组 ")
                    OutlinedButton(onClick = { targets[actionId] = (targets[actionId] ?: 1).plus(1).coerceAtMost(20) }) { Text("+") }
                    TextButton(onClick = { selected.remove(actionId); targets.remove(actionId) }) { Text("移出") }
                }
            }
        }
        Button(onClick = { vm.saveTemplate(existing?.id, name, color, selected.map { it to (targets[it] ?: 1) }); nav.popBackStack() }, Modifier.fillMaxWidth().testTag("save-template")) { Text("保存模板") }
        Text("从动作库选择", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        activeActions.forEach { action ->
            Row(Modifier.fillMaxWidth().clickable {
                if (action.id in selected) { selected.remove(action.id); targets.remove(action.id) } else { selected += action.id; targets[action.id] = 3 }
            }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(action.id in selected, onCheckedChange = null)
                Column { Text(action.name); Text(action.categories.replace('|', '·').ifBlank { "未分类" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        Spacer(Modifier.height(30.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(vm: FitNoteViewModel, nav: NavController, date: String) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val dayActions by vm.dayActions.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val draft by vm.dao.observeDraft(date).collectAsState(initial = null)
    val scroll = rememberScrollState()
    val day = days.firstOrNull { it.date == date }
    val snapshot = snapshots.firstOrNull { it.date == date }
    var complexActionId by remember { mutableStateOf<String?>(null) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(draft?.scrollOffset) { draft?.scrollOffset?.let { if (it > 0) scroll.scrollTo(it) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.popBackStack() }) { Text("返回") }
            Column(Modifier.weight(1f)) {
                Text(snapshot?.name ?: "安排训练", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("$date · ${stateLabel(vm.resolve(date, day).state)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (snapshot == null) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("选择今天要用的模板", fontWeight = FontWeight.SemiBold)
                templates.filter { it.deletedAt == null }.forEach { tpl ->
                    Panel(Modifier.fillMaxWidth().clickable { vm.applyTemplate(date, tpl.id) }) { Text(tpl.name, fontWeight = FontWeight.Bold); Text("点击应用；之后可返回日历查看", style = MaterialTheme.typography.bodySmall) }
                }
                if (templates.none { it.deletedAt == null }) EmptyHint("没有可用模板。请先导入备份或创建模板。")
            }
            return@Column
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RestTimerPanel(vm)
            val planned = dayActions.filter { it.date == date && it.templateId == snapshot.id }.sortedBy { it.position }
            val extra = entries.filter { it.date == date && planned.none { p -> p.actionId == it.actionId } }.map { it.actionId }.distinct()
            (planned.map { it.actionId to it.targetSets } + extra.map { it to 0 }).forEach { (actionId, target) ->
                val action = actions.firstOrNull { it.id == actionId }
                val actionEntries = entries.filter { it.date == date && it.actionId == actionId && !it.isPlaceholder }
                val prior = actionEntries.lastOrNull()?.let { e -> stages.firstOrNull { it.entryId == e.id } }
                val matchingDraft = draft?.takeIf { it.selectedActionId == actionId }
                ActionEntryCard(
                    action = action, actionId = actionId, target = target, entries = actionEntries, stages = stages,
                    initialWeight = matchingDraft?.weightInput ?: prior?.weightKg?.let { formatNumber(it) }.orEmpty(),
                    initialReps = matchingDraft?.repsInput ?: prior?.reps?.toString().orEmpty(),
                    settings = settings,
                    onAdd = { w, r ->
                        val reps = r.toIntOrNull() ?: return@ActionEntryCard
                        val weight = w.toDoubleOrNull() ?: 0.0
                        vm.saveEntry(date, actionId, SetType.NORMAL, listOf(reps to weight))
                        vm.clearDraft(date)
                    },
                    onComplex = { complexActionId = actionId; editingEntryId = null },
                    onEdit = { entry -> complexActionId = actionId; editingEntryId = entry.id },
                    onDelete = { entry -> vm.deleteEntry(entry.id) },
                    onDraft = { w, r -> vm.saveDraft(date, snapshot.id, scroll.value, w, r, actionId) }
                )
            }
            Spacer(Modifier.height(80.dp))
        }
    }
    if (complexActionId != null) {
        val actionId = complexActionId!!
        val editing = entries.firstOrNull { it.id == editingEntryId }
        val initialStages = if (editing != null) stages.filter { it.entryId == editing.id }.sortedBy { it.position }.map { it.reps.toString() to formatNumber(it.weightKg) }
            else draft?.takeIf { it.selectedActionId == actionId }?.let { listOf(it.repsInput to it.weightInput) }?.takeIf { it.first().first.isNotBlank() } ?: listOf("8" to "20")
        SetEditorSheet(
            actionName = actions.firstOrNull { it.id == actionId }?.name ?: "动作",
            initialType = editing?.type?.let { runCatching { SetType.valueOf(it) }.getOrNull() } ?: SetType.DROP,
            initialStages = initialStages,
            onDismiss = { complexActionId = null; editingEntryId = null },
            onSave = { type, values ->
                vm.saveEntry(date, actionId, type, values.map { (r, w) -> (r.toIntOrNull() ?: 0) to (w.toDoubleOrNull() ?: 0.0) }, editing?.id)
                vm.clearDraft(date); complexActionId = null; editingEntryId = null
            },
            onDelete = editing?.let { { vm.deleteEntry(it.id); complexActionId = null; editingEntryId = null } }
        )
    }
}

@Composable
private fun RestTimerPanel(vm: FitNoteViewModel) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val now by produceState(System.currentTimeMillis(), timer?.endAt) {
        while (true) { value = System.currentTimeMillis(); delay(1000) }
    }
    val remaining = ((timer?.endAt ?: 0) - now).coerceAtLeast(0) / 1000
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("组间休息", fontWeight = FontWeight.SemiBold)
                Text(if (timer?.running == true && remaining > 0) "%02d:%02d".format(remaining / 60, remaining % 60) else "${settings.defaultRestSeconds} 秒 · 可随时开始",
                    style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            if (timer?.running == true) OutlinedButton(onClick = vm::stopRest) { Text("停止") }
            Button(onClick = {
                vm.startRest()
                if (!granted) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }) { Text(if (timer?.running == true) "重新计时" else "开始休息") }
        }
        if (!granted) Text("未授予通知权限：训练仍会保存，但应用被系统暂停或回收后无法保证到点提醒。", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ActionEntryCard(
    action: ActionEntity?, actionId: String, target: Int, entries: List<EntryEntity>, stages: List<StageEntity>,
    initialWeight: String, initialReps: String, settings: ThemeSettings,
    onAdd: (String, String) -> Unit, onComplex: () -> Unit, onEdit: (EntryEntity) -> Unit,
    onDelete: (EntryEntity) -> Unit, onDraft: (String, String) -> Unit
) {
    var weight by remember(actionId) { mutableStateOf(initialWeight) }
    var reps by remember(actionId) { mutableStateOf(initialReps) }
    val weightFocus = remember { FocusRequester() }
    val repsFocus = remember { FocusRequester() }
    val mode = action?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL
    if (weight.isNotBlank() || reps.isNotBlank()) LaunchedEffect(weight, reps) { onDraft(weight, reps) }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(action?.name ?: "已删除动作（历史保留）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${mode.label}${if (action?.isUnilateral == true) " · 单侧 ×2" else ""}${if (target > 0) " · 计划 $target 组" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${entries.size}/${target.coerceAtLeast(entries.size)}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        entries.forEachIndexed { index, entry ->
            val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
            val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
            val domain = Entry(entry.id, entry.actionId, type, false, ss.map { Stage(it.id, it.position, it.reps, it.weightKg) })
            val total = TrainingRules.entryTotal(domain, mode, action?.isUnilateral == true)
            Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .65f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { onEdit(entry) }) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${index + 1}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${type.label} · " + ss.joinToString(" + ") { "${it.reps}×${formatNumber(it.weightKg)}kg" })
                        Text("容量 ${formatNumber(total)} kg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onDelete(entry) }) { Text("删") }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val firstIsWeight = settings.entryOrder != "repsFirst"
            OutlinedTextField(weight, { weight = it }, Modifier.weight(1f).focusRequester(weightFocus).testTag("weight-$actionId"), label = { Text("重量 kg") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (firstIsWeight) ImeAction.Next else ImeAction.Done),
                keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { onAdd(weight, reps) }))
            OutlinedTextField(reps, { reps = it }, Modifier.weight(1f).focusRequester(repsFocus).testTag("reps-$actionId"), label = { Text("次数") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (firstIsWeight) ImeAction.Done else ImeAction.Next),
                keyboardActions = KeyboardActions(onDone = { onAdd(weight, reps) }, onNext = { weightFocus.requestFocus() }))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onAdd(weight, reps); if (settings.autoFill) { reps = reps }; weight = if (settings.autoFill) weight else "" }, Modifier.weight(1f).testTag("confirm-$actionId")) { Text("确认本组") }
            OutlinedButton(onClick = onComplex, Modifier.weight(1f).testTag("complex-$actionId")) { Text("复杂组 / 面板") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetEditorSheet(
    actionName: String, initialType: SetType, initialStages: List<Pair<String, String>>,
    onDismiss: () -> Unit, onSave: (SetType, List<Pair<String, String>>) -> Unit, onDelete: (() -> Unit)?
) {
    var type by remember { mutableStateOf(initialType) }
    var rows by remember { mutableStateOf(initialStages) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(actionName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text("选择组类型与阶段；每个阶段分别记录次数和重量。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(SetType.NORMAL, SetType.DROP, SetType.REST_PAUSE, SetType.COMPOUND).forEach { t ->
                    FilterChip(t == type, { type = t }, label = { Text(t.label) })
                }
            }
            rows.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${index + 1}", Modifier.width(22.dp), fontWeight = FontWeight.Bold)
                    OutlinedTextField(row.first, { value -> rows = rows.toMutableList().also { list -> list[index] = value to list[index].second } }, Modifier.weight(1f), label = { Text("次数") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(row.second, { value -> rows = rows.toMutableList().also { list -> list[index] = list[index].first to value } }, Modifier.weight(1f), label = { Text("重量 kg") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    if (rows.size > 1) TextButton(onClick = { rows = rows.filterIndexed { i, _ -> i != index } }) { Text("删") }
                }
            }
            OutlinedButton(onClick = { rows = rows + (rows.lastOrNull() ?: ("8" to "20")) }, Modifier.fillMaxWidth().testTag("add-stage")) { Text("增加阶段") }
            Button(onClick = { onSave(type, rows) }, Modifier.fillMaxWidth().testTag("save-set")) { Text("保存本组") }
            if (onDelete != null) TextButton(onClick = onDelete, Modifier.align(Alignment.CenterHorizontally)) { Text("删除整条组记录", color = MaterialTheme.colorScheme.error) }
        }
    }
}
