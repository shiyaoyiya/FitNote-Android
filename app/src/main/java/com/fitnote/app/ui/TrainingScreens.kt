package com.fitnote.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
fun TrainingHubScreen(vm: FitNoteViewModel, nav: NavController, initialTab: Int = 0) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    var tab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var pendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    val selectedForExport = remember { mutableStateListOf<String>() }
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
                Button(
                    onClick = { nav.navigate("template/_new") },
                    modifier = Modifier.fillMaxWidth().testTag("create-template")
                ) { Text("新建模板") }
                val active = templates.filter { it.deletedAt == null }.sortedBy { it.position }
                val deleted = templates.filter { it.deletedAt != null }.sortedBy { it.position }
                if (active.isEmpty()) EmptyHint("暂无可用模板。模板保存动作、目标组数和颜色，历史训练日会保留自己的快照。")
                active.forEach { tpl ->
                    val links = templateActions.filter { it.templateId == tpl.id }.sortedBy { it.position }
                    Panel(Modifier.fillMaxWidth().testTag("template-card-${tpl.id}")) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = tpl.id in selectedForExport,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        if (tpl.id !in selectedForExport) selectedForExport += tpl.id
                                    } else {
                                        selectedForExport.remove(tpl.id)
                                    }
                                },
                                modifier = Modifier
                                    .testTag("select-template-${tpl.id}")
                                    .semantics { contentDescription = "选择导出 ${tpl.name}" }
                            )
                            Box(Modifier.size(13.dp).background(colorFromHex(tpl.color), CircleShape)); Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                                Text(tpl.name, fontWeight = FontWeight.Bold)
                                Text(
                                    "${links.size} 个动作 · ${links.sumOf { it.targetSets }} 个目标组",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(
                                onClick = { nav.navigate("template-preview/${tpl.id}") },
                                modifier = Modifier.testTag("preview-template-${tpl.id}")
                            ) { Text("预览") }
                            TextButton(
                                onClick = { nav.navigate("template/${tpl.id}") },
                                modifier = Modifier.testTag("edit-template-${tpl.id}")
                            ) { Text("编辑") }
                            TextButton(
                                onClick = { vm.duplicateTemplate(tpl.id) },
                                modifier = Modifier.testTag("duplicate-template-${tpl.id}")
                            ) { Text("复制") }
                            TextButton(
                                onClick = { pendingDelete = tpl },
                                modifier = Modifier.testTag("delete-template-${tpl.id}")
                            ) { Text("删除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
                TemplateExchangeSection(vm, active, selectedForExport)
                if (deleted.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("已删除模板", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("仅保留定义供备份与追溯，不会出现在新训练选择中。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    deleted.forEach { tpl ->
                        Panel(Modifier.fillMaxWidth().testTag("deleted-template-${tpl.id}")) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(13.dp).background(colorFromHex(tpl.color), CircleShape)); Spacer(Modifier.width(9.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(tpl.name, fontWeight = FontWeight.Bold)
                                    Text("已删除 · 已有训练日快照保持不变", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { template ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除模板？") },
            text = { Text("“${template.name}”会从新训练选择中移除，已有训练日的模板快照不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.deleteTemplate(template.id)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm-delete-template")
                ) { Text("确认删除", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
    TemplateExchangePreviewDialog(vm)
}

@Composable
fun TemplateEditorScreen(vm: FitNoteViewModel, nav: NavController, id: String) {
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val existing = templates.firstOrNull { it.id == id }
    val isNew = id == "_new"
    var loaded by remember(id) { mutableStateOf(isNew) }
    var name by remember(id) { mutableStateOf("") }
    var color by remember(id) { mutableStateOf("#378BFF") }
    val selected = remember(id) { mutableStateListOf<String>() }
    val targets = remember(id) { mutableStateMapOf<String, Int>() }
    LaunchedEffect(id) {
        if (!isNew) {
            val stored = vm.dao.templates().firstOrNull { it.id == id && it.deletedAt == null }
            if (stored != null) {
                name = stored.name
                color = stored.color
                selected.clear()
                targets.clear()
                vm.dao.templateActions()
                    .filter { it.templateId == id }
                    .sortedBy { it.position }
                    .forEach {
                        selected += it.actionId
                        targets[it.actionId] = it.targetSets.coerceAtLeast(1)
                    }
            }
            loaded = true
        }
    }
    val activeActions = actions.filter { !it.archived && it.deletedAt == null }
    if (!loaded || (!isNew && existing == null)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.popBackStack() }) { Text("返回") }; Text(if (isNew) "新建模板" else "编辑模板", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().testTag("template-name"), label = { Text("模板名称") }, singleLine = true)
        Text("模板颜色", fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8").forEach { c ->
                Box(
                    Modifier.size(38.dp)
                        .background(colorFromHex(c), CircleShape)
                        .selectable(selected = color == c, onClick = { color = c }, role = Role.RadioButton)
                        .semantics { contentDescription = "模板颜色 $c" },
                    contentAlignment = Alignment.Center
                ) { if (color == c) Text("✓", color = Color.White) }
            }
        }
        Text("已选动作、顺序与目标组数", fontWeight = FontWeight.SemiBold)
        Text("长按拖动排序，也可使用每项的“上移”“下移”按钮。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (selected.isEmpty()) Text("在下方选择动作。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        selected.forEachIndexed { index, actionId ->
            key(actionId) {
                val action = actions.firstOrNull { it.id == actionId }
                val actionName = action?.name ?: "归档动作"
                val density = LocalDensity.current
                val moveThreshold = with(density) { 48.dp.toPx() }
                var dragDistance by remember(actionId) { mutableFloatStateOf(0f) }
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .testTag("template-action-drag-$actionId")
                                .semantics { contentDescription = "拖动排序 $actionName" }
                                .pointerInput(actionId) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { dragDistance = 0f },
                                        onDragEnd = { dragDistance = 0f },
                                        onDragCancel = { dragDistance = 0f },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragDistance += dragAmount.y
                                            while (dragDistance >= moveThreshold) {
                                                val from = selected.indexOf(actionId)
                                                if (from < 0 || from >= selected.lastIndex) {
                                                    dragDistance = 0f
                                                    break
                                                }
                                                val moved = selected.removeAt(from)
                                                selected.add(from + 1, moved)
                                                dragDistance -= moveThreshold
                                            }
                                            while (dragDistance <= -moveThreshold) {
                                                val from = selected.indexOf(actionId)
                                                if (from <= 0) {
                                                    dragDistance = 0f
                                                    break
                                                }
                                                val moved = selected.removeAt(from)
                                                selected.add(from - 1, moved)
                                                dragDistance += moveThreshold
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) { Text("⋮⋮", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text(actionName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { selected.remove(actionId); targets.remove(actionId) }) { Text("移出") }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(
                            onClick = {
                                if (index > 0) {
                                    val previous = selected.removeAt(index)
                                    selected.add(index - 1, previous)
                                }
                            },
                            enabled = index > 0,
                            modifier = Modifier.semantics { contentDescription = "上移 $actionName" }
                        ) { Text("上移") }
                        TextButton(
                            onClick = {
                                if (index < selected.lastIndex) {
                                    val next = selected.removeAt(index)
                                    selected.add(index + 1, next)
                                }
                            },
                            enabled = index < selected.lastIndex,
                            modifier = Modifier.semantics { contentDescription = "下移 $actionName" }
                        ) { Text("下移") }
                        OutlinedButton(
                            onClick = { targets[actionId] = (targets[actionId] ?: 1).minus(1).coerceAtLeast(1) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.testTag("template-target-minus-$actionId")
                        ) { Text("−") }
                        Text("${targets[actionId] ?: 1} 组", fontWeight = FontWeight.SemiBold)
                        OutlinedButton(
                            onClick = { targets[actionId] = (targets[actionId] ?: 1).plus(1).coerceAtMost(20) },
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.testTag("template-target-plus-$actionId")
                        ) { Text("+") }
                    }
                }
            }
        }
        Button(
            onClick = {
                vm.saveTemplate(
                    id.takeUnless { isNew },
                    name,
                    color,
                    selected.map { it to (targets[it] ?: 1) }
                )
                nav.popBackStack()
            },
            enabled = name.isNotBlank() && selected.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().testTag("save-template")
        ) { Text("保存模板") }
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

@Composable
fun TemplatePreviewScreen(vm: FitNoteViewModel, nav: NavController, id: String) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val template = templates.firstOrNull { it.id == id && it.deletedAt == null }
    val links = templateActions.filter { it.templateId == id }.sortedBy { it.position }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { nav.popBackStack() }) { Text("返回") }
            Text("模板详情", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        if (template == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyHint("模板不存在或已删除")
            }
            return@Column
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("template-preview-content"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Panel(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).background(colorFromHex(template.color), CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(template.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "模板颜色 ${template.color}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text("${links.size} 个动作 · ${links.sumOf { it.targetSets }} 个目标组")
            }
            Text("完整动作列表", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (links.isEmpty()) EmptyHint("这个模板还没有动作。")
            links.forEachIndexed { index, link ->
                val action = actions.firstOrNull { it.id == link.actionId }
                Panel(Modifier.fillMaxWidth().testTag("preview-action-${link.actionId}")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(28.dp)
                        )
                        Column(Modifier.weight(1f)) {
                            Text(action?.name ?: "归档动作", fontWeight = FontWeight.SemiBold)
                            action?.categories?.replace('|', '·')?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text("${link.targetSets} 组", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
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
    val snapshot = snapshots.firstOrNull { it.date == date && !it.isAerobic }
    val today = LocalDate.now().toString()
    val resolution = vm.resolve(date, day)
    val validSets = entries.count { entry ->
        entry.date == date && !entry.isPlaceholder && stages.any { it.entryId == entry.id }
    }
    var complexActionId by remember { mutableStateOf<String?>(null) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    var confirmFinish by remember(date) { mutableStateOf(false) }
    var dayActionEditorOpen by remember(date) { mutableStateOf(false) }
    var pendingDayActionRemoval by remember(date) { mutableStateOf<Pair<String, Int>?>(null) }
    LaunchedEffect(draft?.scrollOffset) { draft?.scrollOffset?.let { if (it > 0) scroll.scrollTo(it) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { nav.popBackStack() }) { Text("返回") }
            Column(Modifier.weight(1f)) {
                Text(snapshot?.name ?: "安排训练", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("$date · ${stateLabel(resolution.state)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (snapshot != null) {
                TextButton(
                    onClick = { dayActionEditorOpen = true },
                    modifier = Modifier.testTag("adjust-day-actions")
                ) { Text("调整动作") }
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
            if (date == today && validSets > 0 && resolution.state in setOf(SessionState.ACTIVE, SessionState.COMPLETED)) {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if (resolution.state == SessionState.ACTIVE) "训练进行中" else "本次训练已完成", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (resolution.state == SessionState.ACTIVE) "可手动结束；静默 ${settings.idleMinutes} 分钟后也会自动完成。"
                                else "继续录入、修改或删除有效组会重新进入训练中。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { confirmFinish = true },
                            enabled = resolution.state == SessionState.ACTIVE,
                            modifier = Modifier.testTag("finish-training")
                        ) { Text(if (resolution.state == SessionState.ACTIVE) "结束训练" else "已结束") }
                    }
                }
            }
            RestTimerPanel(vm)
            val snapshotActions = dayActions.filter { it.date == date && it.templateId == snapshot.id }
            val controlledActionIds = snapshotActions.mapTo(mutableSetOf()) { it.actionId }
            val planned = snapshotActions.filter { it.included }.sortedBy { it.position }
            val extra = entries.filter {
                it.date == date && it.actionId !in controlledActionIds
            }.map { it.actionId }.distinct()
            (planned.map { it.actionId to it.targetSets } + extra.map { it to 0 }).forEach { (actionId, target) ->
                val action = actions.firstOrNull { it.id == actionId }
                val actionEntries = entries.filter { it.date == date && it.actionId == actionId }.sortedBy { it.position }
                val prior = actionEntries.lastOrNull { !it.isPlaceholder }?.let { e -> stages.firstOrNull { it.entryId == e.id } }
                val matchingDraft = draft?.takeIf { it.selectedActionId == actionId }
                val comparison = remember(actionId, date, entries, stages, actions, days, snapshots) {
                    TrainingCardComparisonRules.calculate(
                        action = action,
                        trainingDate = date,
                        entries = entries,
                        stages = stages,
                        days = days,
                        dayTemplates = snapshots,
                        actionId = actionId
                    )
                }
                ActionEntryCard(
                    action = action, actionId = actionId, target = target, entries = actionEntries, stages = stages,
                    comparison = comparison,
                    initialWeight = matchingDraft?.weightInput ?: prior?.weightKg?.let { formatNumber(it) }.orEmpty(),
                    initialReps = matchingDraft?.repsInput ?: prior?.reps?.toString().orEmpty(),
                    settings = settings,
                    onHistory = { nav.navigate("action-history/${Uri.encode(actionId)}") },
                    onAdd = { w, r ->
                        val reps = r.toIntOrNull() ?: return@ActionEntryCard
                        val weight = w.toDoubleOrNull() ?: 0.0
                        vm.saveEntry(date, actionId, SetType.NORMAL, listOf(reps to weight))
                        vm.clearDraft(date)
                    },
                    onComplex = { complexActionId = actionId; editingEntryId = null },
                    onPlaceholder = { vm.addPlaceholder(date, actionId) },
                    onEdit = { entry -> complexActionId = actionId; editingEntryId = entry.id },
                    onDelete = { entry -> vm.deleteEntry(entry.id) },
                    onDraft = { w, r -> vm.saveDraft(date, snapshot.id, scroll.value, w, r, actionId) }
                )
            }
            Spacer(Modifier.height(80.dp))
        }
    }
    if (dayActionEditorOpen && snapshot != null) {
        DayActionEditorSheet(
            date = date,
            snapshotId = snapshot.id,
            dayActions = dayActions,
            entries = entries,
            actions = actions,
            onDismiss = {
                if (pendingDayActionRemoval == null) dayActionEditorOpen = false
            },
            onAdd = { actionId -> vm.addDayAction(date, actionId) },
            onReorder = { orderedIds, onResult ->
                vm.reorderDayActions(date, orderedIds, onResult)
            },
            onRemove = { actionId ->
                vm.removeDayAction(date, actionId) { result ->
                    if (result is DayActionChangeResult.NeedsConfirmation) {
                        pendingDayActionRemoval = actionId to result.validSetCount
                    }
                }
            }
        )
    }
    pendingDayActionRemoval?.let { (actionId, validSetCount) ->
        val actionName = actions.firstOrNull { it.id == actionId }?.name ?: "该动作"
        AlertDialog(
            onDismissRequest = { pendingDayActionRemoval = null },
            modifier = Modifier.testTag("day-action-remove-dialog"),
            title = { Text("从当天移除“$actionName”？") },
            text = {
                Text(
                    "该动作已有 $validSetCount 组有效记录。移除只会调整当天动作顺序，已记录的组仍会保留在历史、比较和统计中；以后重新加入时会继续使用同一动作。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.removeDayAction(date, actionId, confirmed = true) {
                            pendingDayActionRemoval = null
                        }
                    },
                    modifier = Modifier.testTag("confirm-remove-day-action")
                ) { Text("移除动作，保留记录") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDayActionRemoval = null },
                    modifier = Modifier.testTag("cancel-remove-day-action")
                ) { Text("取消") }
            }
        )
    }
    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("结束今天的训练？") },
            text = { Text("结束后训练状态立即变为“已完成”；再录入、修改或删除有效组会重新进入训练中。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmFinish = false
                        vm.finishTraining(date)
                    },
                    modifier = Modifier.testTag("confirm-finish-training")
                ) { Text("确认结束") }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("取消") } }
        )
    }
    if (complexActionId != null) {
        val actionId = complexActionId!!
        val editing = entries.firstOrNull { it.id == editingEntryId }
        val editingPlaceholder = editing?.isPlaceholder == true
        val initialStages = if (editingPlaceholder) listOf("" to "")
            else if (editing != null) stages.filter { it.entryId == editing.id }.sortedBy { it.position }.map { it.reps.toString() to formatNumber(it.weightKg) }
            else draft?.takeIf { it.selectedActionId == actionId }?.let { listOf(it.repsInput to it.weightInput) }?.takeIf { it.first().first.isNotBlank() } ?: listOf("8" to "20")
        SetEditorSheet(
            actionName = actions.firstOrNull { it.id == actionId }?.name ?: "动作",
            initialType = editing?.type?.let { runCatching { SetType.valueOf(it) }.getOrNull() } ?: SetType.DROP,
            initialIsPlaceholder = editingPlaceholder,
            initialStages = initialStages,
            onDismiss = { complexActionId = null; editingEntryId = null },
            onSave = { type, values ->
                val input = values.map { (r, w) -> (r.toIntOrNull() ?: 0) to (w.toDoubleOrNull() ?: Double.NaN) }
                if (editingPlaceholder) vm.convertPlaceholder(requireNotNull(editing).id, type, input)
                else vm.saveEntry(date, actionId, type, input, editing?.id)
                vm.clearDraft(date); complexActionId = null; editingEntryId = null
            },
            onDelete = editing?.let { { vm.deleteEntry(it.id); complexActionId = null; editingEntryId = null } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayActionEditorSheet(
    date: String,
    snapshotId: String,
    dayActions: List<DayActionEntity>,
    entries: List<EntryEntity>,
    actions: List<ActionEntity>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onReorder: (List<String>, (DayActionChangeResult) -> Unit) -> Unit,
    onRemove: (String) -> Unit
) {
    val rows = dayActions.filter { it.date == date && it.templateId == snapshotId }
    val controlledIds = rows.mapTo(mutableSetOf()) { it.actionId }
    val activeIds = rows.filter { it.included }.sortedBy { it.position }.map { it.actionId } +
        entries.asSequence()
            .filter { it.date == date && it.actionId !in controlledIds }
            .map { it.actionId }
            .distinct()
            .toList()
    val orderState = remember(date, snapshotId) { mutableStateOf(activeIds) }
    var draggedActionId by remember(date, snapshotId) { mutableStateOf<String?>(null) }
    LaunchedEffect(activeIds) {
        if (orderState.value.toSet() != activeIds.toSet() || orderState.value.size != activeIds.size) {
            orderState.value = activeIds
        }
    }
    val density = LocalDensity.current
    val moveThreshold = with(density) { 48.dp.toPx() }
    val byId = actions.associateBy { it.id }
    val addable = actions.filter {
        it.deletedAt == null && !it.archived && it.id !in activeIds
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("day-action-editor"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("调整当天动作", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("只改变 $date；模板定义和其他日期不变。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("day-action-close")
                ) { Text("完成") }
            }
            Text("长按拖动手柄排序，也可用每项的上移、下移按钮。移除动作不会删除已记录的组。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (orderState.value.isEmpty()) {
                Text("当天当前没有动作，请从下方动作库加入。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            orderState.value.forEachIndexed { index, actionId ->
                val actionName = byId[actionId]?.name ?: "已删除动作（历史保留）"
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = if (draggedActionId == actionId) .95f else .58f
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("day-action-row-$actionId")
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .testTag("day-action-drag-$actionId")
                                    .semantics { contentDescription = "长按拖动排序 $actionName" }
                                    .pointerInput(actionId) {
                                        var dragDistance = 0f
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                dragDistance = 0f
                                                draggedActionId = actionId
                                            },
                                            onDragEnd = {
                                                dragDistance = 0f
                                                draggedActionId = null
                                                val finalOrder = orderState.value
                                                if (finalOrder != activeIds) {
                                                    onReorder(finalOrder) { result ->
                                                        if (result is DayActionChangeResult.Rejected) {
                                                            orderState.value = activeIds
                                                        }
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                dragDistance = 0f
                                                draggedActionId = null
                                                orderState.value = activeIds
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragDistance += dragAmount.y
                                                while (dragDistance >= moveThreshold) {
                                                    val current = orderState.value
                                                    val from = current.indexOf(actionId)
                                                    if (from < 0 || from >= current.lastIndex) {
                                                        dragDistance = 0f
                                                        break
                                                    }
                                                    orderState.value = current.toMutableList().apply {
                                                        val moved = removeAt(from)
                                                        add(from + 1, moved)
                                                    }
                                                    dragDistance -= moveThreshold
                                                }
                                                while (dragDistance <= -moveThreshold) {
                                                    val current = orderState.value
                                                    val from = current.indexOf(actionId)
                                                    if (from <= 0) {
                                                        dragDistance = 0f
                                                        break
                                                    }
                                                    orderState.value = current.toMutableList().apply {
                                                        val moved = removeAt(from)
                                                        add(from - 1, moved)
                                                    }
                                                    dragDistance += moveThreshold
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) { Text("⋮⋮", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Text("${index + 1}", Modifier.padding(horizontal = 6.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(actionName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            fun moveBy(offset: Int) {
                                val current = orderState.value
                                val from = current.indexOf(actionId)
                                val to = from + offset
                                if (from >= 0 && to in current.indices) {
                                    val next = current.toMutableList().apply {
                                        val moved = removeAt(from)
                                        add(to, moved)
                                    }
                                    orderState.value = next
                                    onReorder(next) { result ->
                                        if (result is DayActionChangeResult.Rejected) {
                                            orderState.value = activeIds
                                        }
                                    }
                                }
                            }
                            TextButton(
                                onClick = { moveBy(-1) },
                                enabled = index > 0,
                                modifier = Modifier.testTag("day-action-up-$actionId")
                            ) { Text("上移") }
                            TextButton(
                                onClick = { moveBy(1) },
                                enabled = index < orderState.value.lastIndex,
                                modifier = Modifier.testTag("day-action-down-$actionId")
                            ) { Text("下移") }
                            TextButton(
                                onClick = { onRemove(actionId) },
                                modifier = Modifier.testTag("day-action-remove-$actionId")
                            ) { Text("移除", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            HorizontalDivider()
            Text("加入动作库中的其他动作", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (addable.isEmpty()) {
                Text("动作库中的可用动作都已加入当天。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            addable.forEach { action ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(action.name, Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { onAdd(action.id) },
                        modifier = Modifier.testTag("day-action-add-${action.id}")
                    ) { Text("加入当天") }
                }
            }
        }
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
    comparison: TrainingCardComparison,
    initialWeight: String, initialReps: String, settings: ThemeSettings,
    onHistory: () -> Unit,
    onAdd: (String, String) -> Unit, onComplex: () -> Unit, onPlaceholder: () -> Unit, onEdit: (EntryEntity) -> Unit,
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
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    onClick = onHistory,
                    modifier = Modifier.testTag("workout-action-history-$actionId")
                ) { Text("历史") }
                val effectiveCount = entries.count { !it.isPlaceholder }
                Text(
                    "$effectiveCount/${target.coerceAtLeast(effectiveCount)}",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("workout-action-progress-$actionId")
                )
            }
        }
        LatestTrainingSummary(actionId, mode, comparison)
        var effectiveIndex = 0
        var placeholderIndex = 0
        entries.forEach { entry ->
            if (entry.isPlaceholder) {
                placeholderIndex++
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("placeholder-row-$actionId-$placeholderIndex").clickable { onEdit(entry) }
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "占位组",
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.testTag("placeholder-label-$actionId-$placeholderIndex")
                            )
                            Text(
                                "尚未完成 · 不计入有效组、容量、训练进度或活跃时间",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onDelete(entry) },
                            modifier = Modifier.testTag("delete-placeholder-$actionId-$placeholderIndex")
                        ) { Text("删除") }
                    }
                }
            } else {
                effectiveIndex++
                val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
                val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
                val domain = Entry(entry.id, entry.actionId, type, false, ss.map { Stage(it.id, it.position, it.reps, it.weightKg) })
                val total = TrainingRules.entryTotal(domain, mode, action?.isUnilateral == true)
                val setComparison = comparison.sets.firstOrNull { it.entryId == entry.id }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .65f), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().clickable { onEdit(entry) }) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("$effectiveIndex", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${type.label} · " + ss.joinToString(" + ") { "${it.reps}×${formatNumber(it.weightKg)}kg" })
                            Text("容量 ${formatNumber(total)} kg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                comparisonText(setComparison, mode),
                                color = comparisonColor(setComparison?.outcome),
                                fontWeight = if (setComparison?.outcome == SetComparisonOutcome.IMPROVED ||
                                    setComparison?.outcome == SetComparisonOutcome.REGRESSED
                                ) FontWeight.SemiBold else FontWeight.Normal,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("workout-comparison-$actionId-$effectiveIndex")
                            )
                        }
                        TextButton(onClick = { onDelete(entry) }) { Text("删") }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val firstIsWeight = settings.entryOrder != "repsFirst"
            val bubble = if (settings.bubbleFill) {
                Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = .55f), RoundedCornerShape(28.dp))
            } else Modifier
            OutlinedTextField(weight, { weight = it }, Modifier.weight(1f).then(bubble).focusRequester(weightFocus).testTag("weight-$actionId"), label = { Text("重量 kg") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = if (firstIsWeight) ImeAction.Next else ImeAction.Done),
                keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { onAdd(weight, reps) }))
            OutlinedTextField(reps, { reps = it }, Modifier.weight(1f).then(bubble).focusRequester(repsFocus).testTag("reps-$actionId"), label = { Text("次数") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (firstIsWeight) ImeAction.Done else ImeAction.Next),
                keyboardActions = KeyboardActions(onDone = { onAdd(weight, reps) }, onNext = { weightFocus.requestFocus() }))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onAdd(weight, reps); if (settings.autoFill) { reps = reps }; weight = if (settings.autoFill) weight else "" }, Modifier.weight(1f).testTag("confirm-$actionId")) { Text("确认本组") }
            OutlinedButton(onClick = onComplex, Modifier.weight(1f).testTag("complex-$actionId")) { Text("复杂组 / 面板") }
        }
        OutlinedButton(
            onClick = onPlaceholder,
            modifier = Modifier.fillMaxWidth().testTag("add-placeholder-$actionId")
        ) { Text("添加占位组") }
    }
}

@Composable
private fun LatestTrainingSummary(
    actionId: String,
    mode: BodyweightMode,
    comparison: TrainingCardComparison
) {
    Column(
        Modifier.fillMaxWidth().testTag("workout-latest-$actionId"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            if (comparison.latestDate == null) "最近一次有效训练：暂无有效历史"
            else "最近一次有效训练：${comparison.latestDate}",
            color = if (comparison.latestDate == null) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodySmall
        )
        comparison.latestSets.forEachIndexed { index, set ->
            Text(
                "上次第${index + 1}组：${historicalSetText(set, mode)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("workout-last-set-$actionId-${index + 1}")
            )
        }
    }
}

private fun historicalSetText(set: HistoricalTrainingSet, mode: BodyweightMode): String {
    val stages = set.stages.joinToString(" + ") { stage ->
        val weight = formatNumber(kotlin.math.abs(stage.weightKg))
        when (mode) {
            BodyweightMode.BODYWEIGHT -> "${stage.reps}次"
            BodyweightMode.ASSISTED -> "${stage.reps}次(-${weight}kg)"
            BodyweightMode.WEIGHTED -> "${stage.reps}次(+${weight}kg)"
            BodyweightMode.EXTERNAL -> if (stage.weightKg > 0) "${stage.reps}×${formatNumber(stage.weightKg)}kg" else "${stage.reps}次"
        }
    }
    return stages + if (set.type != SetType.NORMAL) " · ${set.type.label}" else ""
}

private fun comparisonText(comparison: TrainingSetComparison?, mode: BodyweightMode): String {
    if (comparison == null) return "本次组：未计入有效比较"
    val previous = comparison.previousAmount
    return when (comparison.outcome) {
        SetComparisonOutcome.NO_HISTORY -> "与上次相比：暂无有效历史"
        SetComparisonOutcome.NO_CORRESPONDING_SET -> "与上次相比：上次无对应组"
        SetComparisonOutcome.UNCHANGED -> "与上次相比：持平"
        SetComparisonOutcome.IMPROVED, SetComparisonOutcome.REGRESSED -> {
            if (mode == BodyweightMode.ASSISTED) return "与上次相比：${comparison.outcome.label}"
            val delta = comparison.currentAmount - previous!!
            val sign = if (delta > 0) "+" else ""
            "与上次相比：${comparison.outcome.label} · $sign${formatNumber(delta)} ${comparison.unit.label}"
        }
    }
}

@Composable
private fun comparisonColor(outcome: SetComparisonOutcome?): Color = when (outcome) {
    SetComparisonOutcome.IMPROVED -> MaterialTheme.colorScheme.primary
    SetComparisonOutcome.REGRESSED -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetEditorSheet(
    actionName: String, initialType: SetType, initialIsPlaceholder: Boolean, initialStages: List<Pair<String, String>>,
    onDismiss: () -> Unit, onSave: (SetType, List<Pair<String, String>>) -> Unit, onDelete: (() -> Unit)?
) {
    var type by remember { mutableStateOf(initialType) }
    var rows by remember { mutableStateOf(initialStages) }
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(actionName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                if (initialIsPlaceholder) {
                    "选择正式组类型并填写有效阶段。转换并保存后才计入有效组、容量、训练进度和活跃时间；未保存时仍是占位组。"
                } else {
                    "选择组类型与阶段；每个阶段分别记录次数和重量。"
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(SetType.NORMAL, SetType.DROP, SetType.REST_PAUSE, SetType.COMPOUND).forEach { t ->
                    FilterChip(
                        selected = t == type,
                        onClick = { type = t; error = null },
                        label = { Text(t.label) },
                        modifier = Modifier.testTag("set-type-${t.name}")
                    )
                }
            }
            rows.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${index + 1}", Modifier.width(22.dp), fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        row.first,
                        { value ->
                            rows = rows.toMutableList().also { list -> list[index] = value to list[index].second }
                            error = null
                        },
                        Modifier.weight(1f).testTag("stage-reps-$index"),
                        label = { Text("次数") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        row.second,
                        { value ->
                            rows = rows.toMutableList().also { list -> list[index] = list[index].first to value }
                            error = null
                        },
                        Modifier.weight(1f).testTag("stage-weight-$index"),
                        label = { Text("重量 kg") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                    )
                    if (rows.size > 1) TextButton(onClick = { rows = rows.filterIndexed { i, _ -> i != index } }) { Text("删") }
                }
            }
            OutlinedButton(
                onClick = {
                    val next = rows.lastOrNull()?.takeIf { it.first.isNotBlank() || it.second.isNotBlank() } ?: ("8" to "20")
                    rows = rows + next
                    error = null
                },
                Modifier.fillMaxWidth().testTag("add-stage")
            ) { Text("增加阶段") }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("set-editor-error")
                )
            }
            Button(
                onClick = {
                    if (!initialIsPlaceholder) {
                        onSave(type, rows)
                    } else {
                        val valid = rows.isNotEmpty() && rows.all { (reps, weight) ->
                            (reps.toIntOrNull() ?: 0) > 0 && (weight.toDoubleOrNull() ?: Double.NaN).isFinite()
                        }
                        if (!valid) {
                            error = "请至少填写一个有效阶段；次数需为正整数，重量需为有效数字。"
                        } else {
                            error = null
                            onSave(type, rows)
                        }
                    }
                },
                Modifier.fillMaxWidth().testTag("save-set")
            ) { Text(if (initialIsPlaceholder) "转换为正式组" else "保存本组") }
            if (onDelete != null) TextButton(onClick = onDelete, Modifier.align(Alignment.CenterHorizontally)) { Text("删除整条组记录", color = MaterialTheme.colorScheme.error) }
        }
    }
}
