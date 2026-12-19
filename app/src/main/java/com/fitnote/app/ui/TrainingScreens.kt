package com.fitnote.app.ui

import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassDialogHost
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassSlider
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.TopChromeFade
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.platform.playRestFinishedAlert
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.layout.onSizeChanged

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt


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
    val categories by vm.categories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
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
    var complexSeed by remember { mutableStateOf<Pair<String, String>?>(null) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    var restOverlayOpen by remember { mutableStateOf(false) }
    var confirmFinish by remember(date) { mutableStateOf(false) }
    var dayActionEditorOpen by remember(date) { mutableStateOf(false) }
    var pendingDayActionRemoval by remember(date) { mutableStateOf<Pair<String, Int>?>(null) }
    val sheetHost = LocalGlassSheetHost.current
    LaunchedEffect(draft?.scrollOffset) { draft?.scrollOffset?.let { if (it > 0) scroll.scrollTo(it) } }
    val colors = MaterialTheme.colorScheme
    val pageDark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val topChrome = rememberTopChromeState()
    val topBarHeight = topChrome.chromeHeight()
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
        if (snapshot == null) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = topBarHeight + 12.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("选择今天要用的模板", fontWeight = FontWeight.SemiBold)
                templates.filter { it.deletedAt == null }.forEach { tpl ->
                    Panel(Modifier.fillMaxWidth().clickable { vm.applyTemplate(date, tpl.id) }) { Text(tpl.name, fontWeight = FontWeight.Bold); Text("点击应用；之后可返回日历查看", style = MaterialTheme.typography.bodySmall) }
                }
                if (templates.none { it.deletedAt == null }) EmptyHint("没有可用模板。请先导入备份或创建模板。")
            }
        } else Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(horizontal = 14.dp)
                .padding(top = topBarHeight + 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RestTimerPanel(
                vm = vm,
                overlayOpen = restOverlayOpen,
                onOverlayOpenChange = { restOverlayOpen = it }
            )
            val snapshotActions = dayActions.filter { it.date == date && it.templateId == snapshot.id }
            val controlledActionIds = snapshotActions.mapTo(mutableSetOf()) { it.actionId }
            val planned = snapshotActions.filter { it.included }.sortedBy { it.position }
            val extra = entries.filter {
                it.date == date && it.actionId !in controlledActionIds
            }.map { it.actionId }.distinct()
            (planned.map { it.actionId to it.targetSets } + extra.map { it to 0 }).forEach { (actionId, target) ->
                val action = actions.firstOrNull { it.id == actionId }
                val actionEntries = entries.filter { it.date == date && it.actionId == actionId }.sortedBy { it.position }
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
                    initialWeight = matchingDraft?.weightInput.orEmpty(),
                    initialReps = matchingDraft?.repsInput.orEmpty(),
                    settings = settings,
                    onHistory = { nav.navigate("action-history/${Uri.encode(actionId)}") },
                    onAdd = { w, r ->
                        val reps = r.toIntOrNull()?.takeIf { it > 0 }
                        val weightValue = w.toDoubleOrNull() ?: 0.0
                        if (reps == null) {
                            false
                        } else {
                            vm.saveEntry(date, actionId, SetType.NORMAL, listOf(reps to weightValue))
                            vm.clearDraft(date)
                            autoStartRestAfterSet(vm, actionId) { restOverlayOpen = true }
                            true
                        }
                    },
                    onComplex = { w, r ->
                        complexSeed = r to w
                        complexActionId = actionId
                        editingEntryId = null
                    },
                    onEdit = { entry ->
                        complexSeed = null
                        complexActionId = actionId
                        editingEntryId = entry.id
                    },
                    onDelete = { entry -> vm.deleteEntry(entry.id) },
                    onDraft = { w, r -> vm.saveDraft(date, snapshot.id, scroll.value, w, r, actionId) }
                )
            }
            if (date == today && validSets > 0 && resolution.state in setOf(SessionState.ACTIVE, SessionState.COMPLETED)) {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if (resolution.state == SessionState.ACTIVE) "训练进行中" else "本次训练已完成", fontWeight = FontWeight.SemiBold)
                            Text(
                                if (resolution.state == SessionState.ACTIVE) "可手动结束；计划动作全部练满目标组数后自动标记完成，组间休息计时中也保持训练中。"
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
            Spacer(Modifier.height(80.dp))
        }
        }
        TopChromeFade(
            state = topChrome,
            backdrop = combined,
            tintIntensity = if (pageDark) 0.74f else 0.62f,
            modifier = Modifier.align(Alignment.TopCenter),
            extraHeight = 26.dp
        )
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(
                state = topChrome,
                modifier = Modifier.align(Alignment.TopCenter).testTag("workout-top-bar")
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassButton(text = "返回", onClick = { nav.popBackStack() }, compact = true)
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        Text(snapshot?.name ?: "安排训练", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("$date · ${stateLabel(resolution.state)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (snapshot != null) {
                        LiquidGlassButton(
                            text = "调整动作",
                            onClick = { dayActionEditorOpen = true },
                            compact = true,
                            modifier = Modifier.testTag("adjust-day-actions")
                        )
                    }
                }
            }
        }
    }
    val daySheetOpen = dayActionEditorOpen && snapshot != null
    LaunchedEffect(daySheetOpen, snapshot?.id, sheetHost) {
        val snap = snapshot
        if (daySheetOpen && snap != null && sheetHost != null) {
            sheetHost.show(
                onDismissRequest = { if (pendingDayActionRemoval == null) dayActionEditorOpen = false }
            ) {
                DayActionEditorSheet(
                    date = date,
                    snapshotId = snap.id,
                    dayActions = dayActions,
                    entries = entries,
                    actions = actions,
                    onDismiss = { if (pendingDayActionRemoval == null) dayActionEditorOpen = false },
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
        } else if (sheetHost != null && complexActionId == null) {
            sheetHost.hide()
        }
    }
    val editingSheetOpen = complexActionId != null
    LaunchedEffect(editingSheetOpen, editingEntryId, sheetHost) {
        val actionId = complexActionId
        if (actionId != null && sheetHost != null) {
            val editing = entries.firstOrNull { it.id == editingEntryId }
            val editingPlaceholder = editing?.isPlaceholder == true
            val seeded = complexSeed?.let { (r, w) ->
                if (r.isNotBlank() || w.isNotBlank()) listOf(r.ifBlank { "8" } to w.ifBlank { "20" }) else null
            }
            val initialStages = if (editingPlaceholder) listOf("" to "")
                else if (editing != null) stages.filter { it.entryId == editing.id }.sortedBy { it.position }.map { it.reps.toString() to formatNumber(it.weightKg) }
                else seeded ?: listOf("8" to "20")
            sheetHost.show(
                onDismissRequest = { complexActionId = null; editingEntryId = null; complexSeed = null }
            ) {
                SetEditorSheet(
                    actionName = actions.firstOrNull { it.id == actionId }?.name ?: "动作",
                    initialIsPlaceholder = editingPlaceholder,
                    initialStages = initialStages,
                    onSave = { values ->
                        val input = values.map { (r, w) -> (r.toIntOrNull() ?: 0) to (w.toDoubleOrNull() ?: Double.NaN) }
                        val type = TrainingRules.classifySetType(input.map { it.second })
                        val isNewSet = editing == null || editingPlaceholder
                        if (editingPlaceholder) vm.convertPlaceholder(requireNotNull(editing).id, type, input)
                        else vm.saveEntry(date, actionId, type, input, editing?.id)
                        vm.clearDraft(date)
                        if (isNewSet) autoStartRestAfterSet(vm, actionId) { restOverlayOpen = true }
                        complexSeed = null; complexActionId = null; editingEntryId = null
                    }
                )
            }
        } else if (sheetHost != null && !dayActionEditorOpen) {
            sheetHost.hide()
        }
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
    var dragOffsetY by remember(date, snapshotId) { mutableFloatStateOf(0f) }
    val cardHeights = remember(date, snapshotId) { mutableStateMapOf<String, Int>() }
    var searchQuery by remember(date, snapshotId) { mutableStateOf("") }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(activeIds) {
        if (orderState.value.toSet() != activeIds.toSet() || orderState.value.size != activeIds.size) {
            orderState.value = activeIds
        }
    }
    val density = LocalDensity.current
    val spacingPx = with(density) { 10.dp.toPx() }
    val fallbackCardHeightPx = with(density) { 56.dp.toPx() }
    val byId = actions.associateBy { it.id }
    val addable = actions.filter {
        it.deletedAt == null && !it.archived && it.id !in activeIds
    }
    val query = searchQuery.trim()
    val filteredAddable = if (query.isEmpty()) addable else addable.filter { it.name.contains(query, ignoreCase = true) }

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 636.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp)
            .testTag("day-action-editor"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("调整当天动作", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("只改变 $date；模板定义和其他日期不变。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                LiquidGlassButton(
                    text = "完成",
                    onClick = onDismiss,
                    compact = true,
                    modifier = Modifier.testTag("day-action-close")
                )
            }
            Text("长按动作卡片或左侧手柄拖动排序。移除动作不会删除已记录的组。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (orderState.value.isEmpty()) {
                Text("当天当前没有动作，请从下方动作库加入。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            orderState.value.forEachIndexed { index, actionId ->
                val actionName = byId[actionId]?.name ?: "已删除动作（历史保留）"
                val isDragging = draggedActionId == actionId
                key(actionId) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(
                        alpha = if (isDragging) .95f else .58f
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(if (isDragging) 1f else 0f)
                        .onGloballyPositioned { coordinates ->
                            if (coordinates.size.height > 0) cardHeights[actionId] = coordinates.size.height
                        }
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffsetY else 0f
                            if (isDragging) {
                                scaleX = 1.02f
                                scaleY = 1.02f
                            }
                        }
                        .testTag("day-action-row-$actionId")
                        .pointerInput(actionId, activeIds) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    dragOffsetY = 0f
                                    draggedActionId = actionId
                                },
                                onDragEnd = {
                                    draggedActionId = null
                                    dragOffsetY = 0f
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
                                    draggedActionId = null
                                    dragOffsetY = 0f
                                    orderState.value = activeIds
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetY += dragAmount.y
                                    while (true) {
                                        val current = orderState.value
                                        val from = current.indexOf(actionId)
                                        if (from < 0) break
                                        val draggedHeight = (cardHeights[actionId] ?: fallbackCardHeightPx.toInt()).toFloat()
                                        if (dragOffsetY > 0f && from < current.lastIndex) {
                                            val nextId = current[from + 1]
                                            val nextHeight = (cardHeights[nextId] ?: fallbackCardHeightPx.toInt()).toFloat()
                                            val threshold = draggedHeight / 2f + spacingPx + nextHeight / 2f
                                            if (dragOffsetY > threshold) {
                                                orderState.value = current.toMutableList().apply {
                                                    val moved = removeAt(from)
                                                    add(from + 1, moved)
                                                }
                                                dragOffsetY -= draggedHeight + spacingPx
                                                continue
                                            }
                                        }
                                        if (dragOffsetY < 0f && from > 0) {
                                            val prevId = current[from - 1]
                                            val prevHeight = (cardHeights[prevId] ?: fallbackCardHeightPx.toInt()).toFloat()
                                            val threshold = draggedHeight / 2f + spacingPx + prevHeight / 2f
                                            if (dragOffsetY < -threshold) {
                                                orderState.value = current.toMutableList().apply {
                                                    val moved = removeAt(from)
                                                    add(from - 1, moved)
                                                }
                                                dragOffsetY += prevHeight + spacingPx
                                                continue
                                            }
                                        }
                                        break
                                    }
                                }
                            )
                        }
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .testTag("day-action-drag-$actionId")
                                .semantics { contentDescription = "长按拖动排序 $actionName" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_drag_handle),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text("${index + 1}", Modifier.padding(horizontal = 6.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(actionName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        IconButton(
                            onClick = { onRemove(actionId) },
                            modifier = Modifier.size(40.dp).testTag("day-action-remove-$actionId")
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_close),
                                contentDescription = "移除 $actionName",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                }
            }
            HorizontalDivider()
            Text("加入动作库中的其他动作", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("day-action-search"),
                placeholder = { Text("搜索动作") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(com.fitnote.app.R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("day-action-search-clear")
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_close),
                                contentDescription = "清空搜索",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            if (addable.isEmpty()) {
                Text("动作库中的可用动作都已加入当天。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (filteredAddable.isEmpty()) {
                Text("没有找到匹配“$query”的动作。", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("day-action-search-empty"))
            }
            filteredAddable.forEach { action ->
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

@Composable
private fun RestTimerPanel(
    vm: FitNoteViewModel,
    overlayOpen: Boolean,
    onOverlayOpenChange: (Boolean) -> Unit
) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val now by produceState(System.currentTimeMillis(), timer?.endAt) {
        while (true) { value = System.currentTimeMillis(); delay(1000) }
    }
    val running = timer?.running == true
    val remaining = if (running) (((timer?.endAt ?: 0) - now).coerceAtLeast(0) / 1000).toInt() else 0
    var restDraft by remember(settings.defaultRestSeconds) { mutableStateOf(settings.defaultRestSeconds.toFloat()) }
    var wasRunning by remember { mutableStateOf(false) }
    var restFinished by rememberSaveable { mutableStateOf(false) }
    var lastDuration by remember { mutableIntStateOf(settings.defaultRestSeconds) }
    var lastRemaining by remember { mutableIntStateOf(0) }
    var lastEndAt by remember { mutableStateOf(0L) }
    LaunchedEffect(running, remaining) {
        if (running) {
            wasRunning = true
            lastDuration = timer?.durationSeconds ?: lastDuration
            lastEndAt = timer?.endAt ?: lastEndAt
            lastRemaining = remaining
            if (restFinished && remaining > 0) restFinished = false
            if (remaining <= 0) {
                restFinished = true
                vm.completeRest()
                playRestFinishedAlert(context)
            }
        } else if (wasRunning) {
            wasRunning = false
            val endedNaturally = lastRemaining <= 0 ||
                (lastEndAt > 0 && System.currentTimeMillis() >= lastEndAt - 50)
            if (endedNaturally) {
                restFinished = true
            } else {
                restFinished = false
                onOverlayOpenChange(false)
            }
        }
    }
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text("组间休息", fontWeight = FontWeight.SemiBold)
                if (running) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "%02d:%02d".format(remaining / 60, remaining % 60),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("rest-timer-mini")
                        )
                        TextButton(
                            onClick = { onOverlayOpenChange(true) },
                            modifier = Modifier.testTag("rest-timer-reopen")
                        ) { Text("展开计时") }
                    }
                } else {
                    Text("${restDraft.roundToInt()} 秒 · 可随时开始", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            if (running) OutlinedButton(
                onClick = { restFinished = false; wasRunning = false; onOverlayOpenChange(false); vm.stopRest() },
                modifier = Modifier.testTag("rest-timer-stop")
            ) { Text("停止") }
            LiquidGlassButton(
                text = if (running) "重新计时" else "开始休息",
                onClick = {
                    restFinished = false
                    vm.startRest()
                    onOverlayOpenChange(true)
                    if (!granted) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (!running) Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("休息时长", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("${restDraft.roundToInt()} 秒", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            LiquidGlassSlider(
                value = restDraft,
                onValueChange = { restDraft = it },
                valueRange = 15f..300f,
                onValueChangeFinished = {
                    val seconds = ((restDraft / 5f).roundToInt() * 5).coerceIn(15, 300)
                    restDraft = seconds.toFloat()
                    vm.updateSettings { it.copy(defaultRestSeconds = seconds) }
                },
                modifier = Modifier.fillMaxWidth().testTag("rest-duration-slider")
            )
        }
        if (!granted) Text("未授予通知权限：训练仍会保存，但应用被系统暂停或回收后无法保证到点提醒。", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
    }
    if (overlayOpen && (running || restFinished)) {
        RestCountdownDialog(
            remainingSeconds = if (running) remaining else 0,
            totalSeconds = (timer?.durationSeconds ?: lastDuration).coerceAtLeast(1),
            finished = restFinished,
            onMinus10 = { vm.adjustRest(-10) },
            onPlus10 = { vm.adjustRest(10) },
            onAgain = {
                restFinished = false
                vm.startRest(lastDuration)
            },
            onFinish = {
                restFinished = false
                vm.stopRest()
                onOverlayOpenChange(false)
            },
            onDismiss = {
                restFinished = false
                onOverlayOpenChange(false)
            }
        )
    }
}

@Composable
private fun RestCountdownDialog(
    remainingSeconds: Int,
    totalSeconds: Int,
    finished: Boolean,
    onMinus10: () -> Unit,
    onPlus10: () -> Unit,
    onAgain: () -> Unit,
    onFinish: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dialogContent: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
                .testTag("rest-countdown-dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(if (finished) "休息结束" else "组间休息", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 11.dp.toPx()
                    val inset = stroke / 2
                    val diameter = size.minDimension - stroke
                    val radius = diameter / 2
                    val center = Offset(size.width / 2, size.height / 2)
                    val fraction = if (finished) 0f else (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
                    drawCircle(
                        color = colors.primary.copy(alpha = 0.07f),
                        radius = (radius - stroke).coerceAtLeast(0f),
                        center = center
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(colors.primary.copy(alpha = 0.10f), Color.Transparent),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center
                    )
                    drawArc(
                        color = colors.outlineVariant.copy(alpha = .55f),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = Size(diameter, diameter),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    if (fraction > 0f) {
                        drawArc(
                            color = colors.primary,
                            startAngle = -90f,
                            sweepAngle = 360f * fraction,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(diameter, diameter),
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (finished) colors.primary else colors.onSurface,
                        modifier = Modifier.testTag("rest-countdown-time")
                    )
                    Text(
                        if (finished) "休息结束" else "剩余时间",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("rest-countdown-status")
                    )
                }
            }
            if (finished) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onAgain,
                        modifier = Modifier.weight(1f).testTag("rest-again"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("再来一组") }
                    OutlinedButton(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f).testTag("rest-finish"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("完成") }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onMinus10,
                        modifier = Modifier.weight(1f).testTag("rest-minus-10"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("-10s") }
                    OutlinedButton(
                        onClick = onPlus10,
                        modifier = Modifier.weight(1f).testTag("rest-plus-10"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("+10s") }
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f).testTag("rest-finish"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("完成") }
                }
            }
        }
    }
    if (LocalGlassDialogHost.current != null) {
        GlassDialog(visible = true, onDismissRequest = onDismiss, maxWidth = 304.dp) { dialogContent() }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = colors.surface,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.width(304.dp)
            ) { dialogContent() }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionEntryCard(
    action: ActionEntity?, actionId: String, target: Int, entries: List<EntryEntity>, stages: List<StageEntity>,
    comparison: TrainingCardComparison,
    initialWeight: String, initialReps: String, settings: ThemeSettings,
    onHistory: () -> Unit,
    onAdd: (String, String) -> Boolean, onComplex: (String, String) -> Unit, onEdit: (EntryEntity) -> Unit,
    onDelete: (EntryEntity) -> Unit, onDraft: (String, String) -> Unit
) {
    var weight by remember(actionId) { mutableStateOf(initialWeight) }
    var reps by remember(actionId) { mutableStateOf(initialReps) }
    var touched by remember(actionId) { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<EntryEntity?>(null) }
    var expanded by rememberSaveable(actionId) { mutableStateOf(true) }
    val weightFocus = remember { FocusRequester() }
    val repsFocus = remember { FocusRequester() }
    val mode = action?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL
    if (touched) LaunchedEffect(weight, reps) { onDraft(weight, reps) }
    val effectiveCount = entries.count { !it.isPlaceholder }
    val entryVolumes = entries.filter { !it.isPlaceholder }.associate { entry ->
        val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
        val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
        val domain = Entry(entry.id, entry.actionId, type, false, ss.map { Stage(it.id, it.position, it.reps, it.weightKg) })
        entry.id to TrainingRules.entryTotal(domain, mode, action?.isUnilateral == true)
    }
    val actionTotalVolume = entryVolumes.values.sum()
    val volumeText = "总容量 ${formatNumber(actionTotalVolume)} kg"
    val submitSet = {
        val saved = onAdd(weight, reps)
        if (saved) {
            touched = false
            if (!settings.autoFill) {
                weight = ""
                reps = ""
            }
        }
        saved
    }
    Panel(Modifier.fillMaxWidth().testTag("workout-action-card-$actionId")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                action?.name ?: "已删除动作（历史保留）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onHistory)
                    .testTag("workout-action-history-$actionId")
            )
            TextButton(
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("workout-action-toggle-$actionId")
            ) { Text(if (expanded) "收起" else "展开") }
        }
        if (!expanded) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "已记录 $effectiveCount/${target.coerceAtLeast(effectiveCount)} 组",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-total-volume-$actionId")
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    volumeText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-volume-$actionId")
                )
            }
        } else {
            var effectiveIndex = 0
            var placeholderIndex = 0
            entries.forEach { entry ->
                if (entry.isPlaceholder) {
                    placeholderIndex++
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("placeholder-row-$actionId-$placeholderIndex")
                            .combinedClickable(
                                onClick = { onEdit(entry) },
                                onLongClick = { pendingDelete = entry }
                            )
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
                        }
                    }
                } else {
                    effectiveIndex++
                    val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
                    val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
                    val domain = Entry(entry.id, entry.actionId, type, false, ss.map { Stage(it.id, it.position, it.reps, it.weightKg) })
                    val setComparison = comparison.sets.firstOrNull { it.entryId == entry.id }
                    val stageSummary = ss.joinToString(" + ") { "${it.reps}×${formatNumber(it.weightKg)}kg" }
                    val recordSummary = if (type == SetType.NORMAL) stageSummary else "${type.label} · $stageSummary"
                    val deltaText = comparisonDeltaText(setComparison)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onEdit(entry) },
                                onLongClick = { pendingDelete = entry }
                            )
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("第${chineseNumber(effectiveIndex)}组：", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    recordSummary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f, fill = false).testTag("workout-set-summary-$actionId-$effectiveIndex")
                                )
                                if (deltaText != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        deltaText,
                                        color = comparisonColor(setComparison?.outcome),
                                        fontWeight = if (setComparison?.outcome == SetComparisonOutcome.IMPROVED ||
                                            setComparison?.outcome == SetComparisonOutcome.REGRESSED
                                        ) FontWeight.SemiBold else FontWeight.Normal,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("workout-comparison-$actionId-$effectiveIndex")
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 只提示“下一组”的建议值：这次已经做满（或超过）上次组数时，不再回退显示最后一组。
            val bubbleSet = comparison.latestSets.getOrNull(effectiveCount)
            if (settings.bubbleFill && bubbleSet != null) {
                val bubbleNumber = effectiveCount + 1
                val bubbleStage = bubbleSet.stages.firstOrNull()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .62f),
                        modifier = Modifier
                            .testTag("history-bubble-$actionId")
                            .clickable {
                                if (bubbleStage != null) {
                                    weight = formatNumber(abs(bubbleStage.weightKg))
                                    reps = bubbleStage.reps.toString()
                                    touched = true
                                }
                            }
                    ) {
                        Text(
                            "上次第${bubbleNumber}组 ${historicalSetText(bubbleSet, mode)}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val firstIsWeight = settings.entryOrder != "repsFirst"
                if (firstIsWeight) {
                    SetValueField(
                        value = weight,
                        onValueChange = { weight = it; touched = true },
                        placeholder = "重量",
                        unit = "kg",
                        modifier = Modifier.weight(1f),
                        focusRequester = weightFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "weight-$actionId",
                        filled = settings.bubbleFill
                    )
                    SetValueField(
                        value = reps,
                        onValueChange = { reps = it; touched = true },
                        placeholder = "次数",
                        unit = "次",
                        modifier = Modifier.weight(1f),
                        focusRequester = repsFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }, onNext = { weightFocus.requestFocus() }),
                        testTag = "reps-$actionId",
                        filled = settings.bubbleFill
                    )
                } else {
                    SetValueField(
                        value = reps,
                        onValueChange = { reps = it; touched = true },
                        placeholder = "次数",
                        unit = "次",
                        modifier = Modifier.weight(1f),
                        focusRequester = repsFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { weightFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "reps-$actionId",
                        filled = settings.bubbleFill
                    )
                    SetValueField(
                        value = weight,
                        onValueChange = { weight = it; touched = true },
                        placeholder = "重量",
                        unit = "kg",
                        modifier = Modifier.weight(1f),
                        focusRequester = weightFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "weight-$actionId",
                        filled = settings.bubbleFill
                    )
                }
                Button(
                    onClick = { submitSet() },
                    modifier = Modifier.size(48.dp).testTag("confirm-$actionId"),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        painter = painterResource(com.fitnote.app.R.drawable.ic_check),
                        contentDescription = "确认本组",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "已记录 $effectiveCount/${target.coerceAtLeast(effectiveCount)} 组",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-progress-$actionId")
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    volumeText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-volume-$actionId")
                )
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = { onComplex(weight, reps) },
                    modifier = Modifier.testTag("complex-$actionId"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) { Text("复合组", style = MaterialTheme.typography.labelMedium) }
            }
            LatestTrainingSummary(actionId, mode, comparison)
        }
    }
    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            modifier = Modifier.testTag("set-delete-dialog-$actionId"),
            title = { Text(if (entry.isPlaceholder) "删除这个占位组？" else "删除这组记录？") },
            text = {
                Text(
                    if (entry.isPlaceholder) "删除占位组不会影响训练进度和统计。"
                    else "删除后本组记录、容量与变化会自动重新计算，且无法恢复。"
                )
            },
            confirmButton = {
                Button(
                    onClick = { pendingDelete = null; onDelete(entry) },
                    modifier = Modifier.testTag("confirm-delete-set-$actionId")
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.testTag("cancel-delete-set-$actionId")
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SetValueField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    unit: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    testTag: String,
    filled: Boolean
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    val container = when {
        filled -> if (focused) colors.primaryContainer.copy(alpha = .85f) else colors.primaryContainer.copy(alpha = .5f)
        focused -> colors.surface
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> colors.primary
        filled -> Color.Transparent
        else -> colors.outlineVariant.copy(alpha = .7f)
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(48.dp).focusRequester(focusRequester).testTag(testTag),
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interaction,
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .fillMaxSize()
                    .background(container, shape)
                    .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    )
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

private fun comparisonDeltaText(comparison: TrainingSetComparison?): String? {
    if (comparison == null) return null
    val unit = when (comparison.unit) {
        ComparisonUnit.LOAD_KG -> "kg"
        ComparisonUnit.REPS -> "次"
    }
    return when (comparison.outcome) {
        SetComparisonOutcome.NO_HISTORY, SetComparisonOutcome.NO_CORRESPONDING_SET -> null
        SetComparisonOutcome.UNCHANGED -> "±0$unit"
        SetComparisonOutcome.IMPROVED, SetComparisonOutcome.REGRESSED -> {
            val previous = comparison.previousAmount ?: return null
            val delta = TrainingRules.roundWeight(comparison.currentAmount - previous)
            when {
                delta > 0 -> "+${formatNumber(abs(delta))}$unit"
                delta < 0 -> "-${formatNumber(abs(delta))}$unit"
                else -> "±0$unit"
            }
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
    actionName: String, initialIsPlaceholder: Boolean, initialStages: List<Pair<String, String>>,
    onSave: (List<Pair<String, String>>) -> Unit
) {
    var rows by remember { mutableStateOf(initialStages.ifEmpty { listOf("" to "") }) }
    var error by remember { mutableStateOf<String?>(null) }
    val allFilled = rows.all { it.first.isNotBlank() && it.second.isNotBlank() }
    val detectedType = if (allFilled) TrainingRules.classifySetType(rows.map { it.second.toDoubleOrNull() ?: 0.0 }) else null
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(if (initialIsPlaceholder) "转换为正式组" else "编辑组记录", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(actionName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "不再手动选择组类型：比第一组轻→递减组，比第一组重→递增组，与第一组相同→暂停组，有轻有重→复合组。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            rows.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("阶段 ${index + 1}", Modifier.width(52.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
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
            if (detectedType != null) {
                Text(
                    "自动识别：${detectedType.label}组",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("set-detected-type")
                )
            }
            LiquidGlassButton(
                text = "增加阶段",
                onClick = {
                    val next = rows.lastOrNull()?.takeIf { it.first.isNotBlank() || it.second.isNotBlank() }
                        ?: (rows.lastOrNull()?.takeIf { it.first.isNotBlank() && it.second.isNotBlank() } ?: ("8" to "20"))
                    rows = rows + next
                    error = null
                },
                enabled = true,
                modifier = Modifier.fillMaxWidth().testTag("add-stage")
            )
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("set-editor-error")
                )
            }
            LiquidGlassButton(
                text = if (initialIsPlaceholder) "转换为正式组" else "保存本组",
                onClick = {
                    val valid = rows.isNotEmpty() && rows.all { (reps, weight) ->
                        (reps.toIntOrNull() ?: 0) > 0 && (weight.toDoubleOrNull() ?: Double.NaN).let { it.isFinite() && it >= 0 }
                    }
                    if (!valid) {
                        error = "请至少填写一个有效阶段；次数需为正整数，重量需为有效数字。"
                    } else {
                        error = null
                        onSave(rows)
                    }
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("save-set")
            )
    }
}

@Composable
private fun WorkoutTopGlassBackground(modifier: Modifier = Modifier) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val surface = MaterialTheme.colorScheme.surface
    val glassAvailable = backdrop != null && !visual.useOpaqueFallback &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    Box(modifier) {
        if (glassAvailable && backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawPlainBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = {
                            blur(18.dp.toPx())
                            runtimeShaderEffect(
                                key = "FitNoteWorkoutTopGlass",
                                shaderString = """
uniform shader content;

uniform float2 size;
layout(color) uniform half4 tint;

half4 main(float2 coord) {
 float t = clamp(coord.y / max(size.y, 1.0), 0.0, 1.0);
 float mask = 1.0 - smoothstep(0.0, 1.0, t);
 mask = mask * mask;
 half4 blurred = content.eval(coord);
 half4 glass = mix(blurred, tint, 0.58);
 return glass * mask;
}""",
                                uniformShaderName = "content"
                            ) {
                                setFloatUniform("size", size.width, size.height)
                                setColorUniform("tint", surface)
                            }
                        }
                    )
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(surface, surface.copy(alpha = 0.72f), surface.copy(alpha = 0f))
                        )
                    )
            )
        }
    }
}

private fun chineseNumber(n: Int): String {
    if (n <= 0) return n.toString()
    val units = "零一二三四五六七八九"
    return when {
        n < 10 -> units[n].toString()
        n < 20 -> "十" + if (n == 10) "" else units[n - 10].toString()
        n < 100 -> units[n / 10].toString() + "十" + if (n % 10 == 0) "" else units[n % 10].toString()
        else -> n.toString()
    }
}

private fun categoryTokensFor(vm: FitNoteViewModel, actionId: String): List<String> {
    val links = vm.actionCategories.value.filter { it.actionId == actionId }
    val categories = vm.categories.value.associateBy { it.id }
    return links.flatMap { link ->
        val category = categories[link.categoryId] ?: return@flatMap emptyList()
        listOf(category.id, category.name, category.name.lowercase())
    }
}

private fun autoStartRestAfterSet(vm: FitNoteViewModel, actionId: String, onOpen: () -> Unit) {
    val settings = vm.settings.value
    if (!settings.autoStartRest) return
    val seconds = TrainingRestRules.secondsFor(categoryTokensFor(vm, actionId), settings)
    vm.startRest(seconds)
    onOpen()
}
