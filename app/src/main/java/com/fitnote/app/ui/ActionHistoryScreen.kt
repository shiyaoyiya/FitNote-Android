package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.ActionHistoryViewModel
import com.fitnote.app.domain.ActionHistoryPoint
import com.fitnote.app.domain.ActionHistoryRange
import com.fitnote.app.domain.ActionHistoryRules
import com.fitnote.app.domain.ActionHistorySession
import com.fitnote.app.domain.ActionHistoryTrendMode
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActionHistoryScreen(actionId: String, onBack: () -> Unit) {
    val vm: ActionHistoryViewModel = viewModel(key = "action-history-$actionId")
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val action = actions.firstOrNull { it.id == actionId }
    val history = remember(action, entries, stages, days, dayTemplates) {
        action?.let { ActionHistoryRules.sessions(it, entries, stages, days, dayTemplates) }.orEmpty()
    }
    val actionName = action?.name ?: "历史动作"
    var editableName by remember(actionId) { mutableStateOf(action?.name.orEmpty()) }
    var renameOpen by rememberSaveable(actionId) { mutableStateOf(false) }
    LaunchedEffect(action?.name) {
        if (action != null) editableName = action.name
    }
    var selectionMode by remember(actionId) { mutableStateOf(false) }
    var selectedDates by remember(actionId) { mutableStateOf(emptySet<String>()) }
    var visibleCount by rememberSaveable(actionId) { mutableIntStateOf(10) }
    var copyMessage by remember(actionId) { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    val visible = history.take(visibleCount.coerceAtLeast(10))
    val hasMore = visible.size < history.size

    fun toggleSelection(date: String) {
        selectedDates = if (date in selectedDates) selectedDates - date else selectedDates + date
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("返回") }
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = action != null) { renameOpen = !renameOpen }
                    .padding(vertical = 4.dp)
                    .testTag("history-title-row")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$actionName 历史记录", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (action != null) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (renameOpen) "▴" else "▾",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
                Text("${history.size} 次有效训练", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (renameOpen && action != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = editableName,
                    onValueChange = {
                        editableName = it
                        vm.clearMessage()
                    },
                    modifier = Modifier.weight(1f).testTag("history-action-name"),
                    label = { Text("重命名动作") },
                    singleLine = true
                )
                Button(
                    onClick = {
                        vm.renameAction(actionId, editableName)
                        renameOpen = false
                    },
                    enabled = editableName.trim().isNotEmpty() &&
                        editableName.trim() != action.name,
                    modifier = Modifier.testTag("history-rename-save")
                ) { Text("保存") }
            }
        }
        message?.let {
            Text(
                it,
                Modifier.padding(horizontal = 18.dp, vertical = 3.dp).testTag("history-message"),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        copyMessage?.let {
            Text(
                it,
                Modifier.padding(horizontal = 18.dp, vertical = 3.dp).testTag("history-copy-message"),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (action == null) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyHint("这个动作不存在或尚未载入。已有历史记录不会因界面缺失而删除。")
            }
        } else if (history.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(16.dp)) {
                EmptyHint("暂无该动作历史记录")
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().testTag("history-list"),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "trend") {
                    ActionHistoryTrendPanel(action.name, history)
                }
                if (selectionMode) {
                    item(key = "selection") {
                        Panel(Modifier.fillMaxWidth().testTag("history-selection-bar")) {
                            Text("已选 ${selectedDates.size} 项", fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        selectedDates = if (selectedDates.size == visible.size) {
                                            emptySet()
                                        } else {
                                            visible.map { it.date }.toSet()
                                        }
                                    },
                                    modifier = Modifier.testTag("history-select-all")
                                ) {
                                    Text(if (selectedDates.size == visible.size) "取消全选" else "全选")
                                }
                                Button(
                                    onClick = {
                                        val output = ActionHistoryRules.copyText(action.name, history, selectedDates)
                                        clipboard.setText(AnnotatedString(output))
                                        copyMessage = "已复制到剪贴板：${selectedDates.size} 次训练"
                                        selectionMode = false
                                        selectedDates = emptySet()
                                    },
                                    enabled = selectedDates.isNotEmpty(),
                                    modifier = Modifier.testTag("history-copy-selected")
                                ) { Text("复制") }
                                TextButton(
                                    onClick = {
                                        selectionMode = false
                                        selectedDates = emptySet()
                                    },
                                    modifier = Modifier.testTag("history-cancel-selection")
                                ) { Text("取消") }
                            }
                        }
                    }
                } else {
                    item(key = "select-entry") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(
                                onClick = { selectionMode = true },
                                modifier = Modifier.testTag("history-start-selection")
                            ) { Text("选择记录") }
                        }
                    }
                }
                items(visible, key = { it.date }) { session ->
                    ActionHistoryRow(
                        session = session,
                        selecting = selectionMode,
                        selected = session.date in selectedDates,
                        onLongClick = {
                            selectionMode = true
                            if (session.date !in selectedDates) toggleSelection(session.date)
                        },
                        onClick = { if (selectionMode) toggleSelection(session.date) },
                        onCheckedChange = { toggleSelection(session.date) }
                    )
                }
                item(key = "pagination") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        if (hasMore) {
                            OutlinedButton(
                                onClick = {
                                    visibleCount = ActionHistoryRules.nextVisibleCount(history.size, visible.size)
                                },
                                modifier = Modifier.testTag("history-load-more")
                            ) { Text("加载更多 · 已显示 ${visible.size}/${history.size}") }
                        } else {
                            Text(
                                "没有更多记录了",
                                Modifier.testTag("history-no-more"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionHistoryRow(
    session: ActionHistorySession,
    selecting: Boolean,
    selected: Boolean,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    Panel(
        Modifier.fillMaxWidth()
            .semantics { role = Role.Button }
            .testTag("history-row-${session.date}")
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selecting) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.testTag("history-check-${session.date}")
                )
            }
            Text(
                session.displayDate,
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            DeltaBadge(session.deltaFromPreviousKg)
        }
        session.entries.forEachIndexed { index, entry ->
            Text("第${index + 1}组：${entry.displayText}")
        }
        Text(
            "总容量：${historyNumber(session.totalVolumeKg)} kg",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DeltaBadge(delta: Double?) {
    if (delta == null) {
        Text("首次记录", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        return
    }
    val text = when {
        delta > 0 -> "较上次 +${historyNumber(delta)} kg"
        delta < 0 -> "较上次 ${historyNumber(delta)} kg"
        else -> "较上次 持平"
    }
    val color = when {
        delta > 0 -> MaterialTheme.colorScheme.primary
        delta < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
}

@Composable
private fun ActionHistoryTrendPanel(actionName: String, history: List<ActionHistorySession>) {
    var mode by rememberSaveable { mutableStateOf(ActionHistoryTrendMode.VOLUME) }
    var range by rememberSaveable { mutableStateOf(ActionHistoryRange.THREE_MONTHS) }
    var collapsed by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()
    val points = remember(history, mode, range, today) {
        ActionHistoryRules.trend(history, mode, range, today)
    }
    var selectedDate by remember(mode, range) { mutableStateOf(points.lastOrNull()?.date) }
    LaunchedEffect(points) {
        if (points.none { it.date == selectedDate }) selectedDate = points.lastOrNull()?.date
    }
    val selected = points.firstOrNull { it.date == selectedDate } ?: points.lastOrNull()

    Panel(Modifier.fillMaxWidth().testTag("history-trend-panel")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$actionName 趋势",
                Modifier.weight(1f),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium
            )
            TextButton(
                onClick = { collapsed = !collapsed },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp).testTag("history-trend-toggle")
            ) {
                Text(if (collapsed) "展开 ▾" else "收起 ▴", style = MaterialTheme.typography.labelLarge)
            }
        }
        if (!collapsed) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ActionHistoryTrendMode.entries.forEach { item ->
                    FilterChip(
                        selected = mode == item,
                        onClick = { mode = item },
                        label = { Text(item.label) },
                        modifier = Modifier.testTag(
                            if (item == ActionHistoryTrendMode.VOLUME) "history-mode-volume" else "history-mode-1rm"
                        )
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ActionHistoryRange.entries.forEach { item ->
                    FilterChip(
                        selected = range == item,
                        onClick = { range = item },
                        label = { Text(item.label) },
                        modifier = Modifier.testTag("history-range-${item.months}")
                    )
                }
            }
            if (points.isEmpty()) {
                Text("所选时间范围暂无趋势数据", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ActionHistoryChart(
                    points = points,
                    selectedDate = selected?.date,
                    onSelect = { selectedDate = it.date }
                )
                selected?.let { point ->
                    val valueLabel = if (mode == ActionHistoryTrendMode.VOLUME) "总容量" else "估算 1RM"
                    Text(
                        "${point.date} · $valueLabel ${historyNumber(point.valueKg)} kg${if (point.isPersonalRecord) " · 区间新高" else ""}",
                        Modifier.testTag("history-point-value"),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionHistoryChart(
    points: List<ActionHistoryPoint>,
    selectedDate: String?,
    onSelect: (ActionHistoryPoint) -> Unit
) {
    var canvasWidth by remember { mutableFloatStateOf(1f) }
    val edge = with(LocalDensity.current) { 24.dp.toPx() }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val selectedColor = MaterialTheme.colorScheme.tertiary
    fun pick(x: Float) {
        if (points.isEmpty() || canvasWidth <= 1f) return
        val usable = (canvasWidth - edge * 2).coerceAtLeast(1f)
        val fraction = ((x - edge) / usable).coerceIn(0f, 1f)
        val index = if (points.size == 1) 0 else (fraction * (points.lastIndex) + .5f).toInt().coerceIn(0, points.lastIndex)
        onSelect(points[index])
    }
    Canvas(
        Modifier.fillMaxWidth().height(190.dp)
            .testTag("history-chart-canvas")
            .onSizeChanged { canvasWidth = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(points) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pick(down.position.x)
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull() ?: break
                        if (!change.pressed) break
                        pick(change.position.x)
                        change.consume()
                    }
                }
            }
    ) {
        val values = points.map { it.valueKg }
        val rawMin = values.minOrNull() ?: 0.0
        val rawMax = values.maxOrNull() ?: 1.0
        val span = rawMax - rawMin
        val padding = if (span == 0.0) max(abs(rawMax) * .1, 1.0) else span * .15
        val low = rawMin - padding
        val high = rawMax + padding
        val top = 16.dp.toPx()
        val bottom = size.height - 16.dp.toPx()
        val left = edge
        val right = size.width - edge
        repeat(4) { index ->
            val y = top + (bottom - top) * index / 3f
            drawLine(grid, Offset(left, y), Offset(right, y), strokeWidth = 1f)
        }
        fun xAt(index: Int): Float =
            if (points.size == 1) (left + right) / 2 else left + (right - left) * index / points.lastIndex
        fun yAt(value: Double): Float =
            bottom - ((value - low) / (high - low).coerceAtLeast(1e-9) * (bottom - top)).toFloat()
        if (points.size > 1) {
            val path = Path().apply {
                points.forEachIndexed { index, point ->
                    val offset = Offset(xAt(index), yAt(point.valueKg))
                    if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                }
            }
            drawPath(path, line, style = Stroke(width = 3.dp.toPx()))
        }
        points.forEachIndexed { index, point ->
            val center = Offset(xAt(index), yAt(point.valueKg))
            val chosen = point.date == selectedDate
            if (chosen) {
                drawLine(selectedColor, Offset(center.x, top), Offset(center.x, bottom), strokeWidth = 1.5f)
            }
            drawCircle(if (chosen) selectedColor else line, radius = if (chosen) 6.dp.toPx() else 4.dp.toPx(), center = center)
            if (point.isPersonalRecord) {
                drawCircle(Color(0xFFFFB300), radius = 8.dp.toPx(), center = center, style = Stroke(width = 2.dp.toPx()))
            }
        }
    }
}

private fun historyNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    if (value == value.toLong().toDouble()) return value.toLong().toString()
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}
