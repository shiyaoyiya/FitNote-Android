package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import com.fitnote.app.ui.components.FitCheckbox
import com.fitnote.app.ui.components.LiquidGlassFilterChip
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.domain.ActionHistoryPoint
import com.fitnote.app.domain.ActionHistoryRange
import com.fitnote.app.domain.ActionHistoryRules
import com.fitnote.app.domain.ActionHistorySession
import com.fitnote.app.domain.ActionHistoryTrendMode
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.SetSide
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import kotlinx.coroutines.delay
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
    val listOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    // 错峰入场只给「进入页面首帧就铺出来的那批卡片」：首次布局时闸门还是开的（这期间组合出来的卡片
    // 各自在 remember 里记下 play=true），首帧布局完成后关闭；之后滚动、加载更多、切选择模式才组合的
    // 卡片读到 false，直接以终态显示，不再重播。
    val enterGate = remember(actionId) { FirstFrameEnterGate() }

    fun toggleSelection(date: String) {
        selectedDates = if (date in selectedDates) selectedDates - date else selectedDates + date
    }

    com.fitnote.app.ui.components.ContainerTransformPage(
        sourceKey = remember(actionId) { "action-history/$actionId" },
        onPopBack = onBack,
        modifier = Modifier.fillMaxSize()
    ) {
    // 必须在 content 内部读取容器返回入口，否则拿到 null 会直接出栈跳过收回动画。
    val containerBack = com.fitnote.app.ui.components.LocalContainerTransformBack.current
    val requestBack: () -> Unit = { (containerBack ?: onBack)() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassBackButton(onClick = requestBack, modifier = Modifier.testTag("action-history-back"))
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
                Modifier.fillMaxSize().testTag("history-list")
                    .onGloballyPositioned { enterGate.close() },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                overscrollEffect = listOverscrollEffect
            ) {
                item(key = "trend") {
                    ActionHistoryTrendPanel(action.name, history, actionBodyweightMode(action))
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
                itemsIndexed(visible, key = { _, session -> session.date }) { index, session ->
                    val playEnter = remember(session.date) { enterGate.takeForComposition() }
                    HistoryCardEnter(play = playEnter, staggerIndex = index) {
                        ActionHistoryRow(
                            session = session,
                            mode = actionBodyweightMode(action),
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
}

/**
 * 首帧入场闸门：不参与快照状态，只在首帧布局期间返回 true。
 * 首帧布局完成（LazyColumn 的 onGloballyPositioned 回调）后关闭，之后组合出来的卡片不再播入场。
 */
private class FirstFrameEnterGate {
    private var open = true
    fun takeForComposition(): Boolean = open
    fun close() { open = false }
}

/** 动作历史记录卡片入场：透明 0→1 + 从下方 16dp 上浮，220ms 阻尼弹簧（不回弹），按索引每 50ms 错开。 */
@Composable
private fun HistoryCardEnter(
    play: Boolean,
    staggerIndex: Int,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionEnabled.current
    val animate = play && motion
    val appear = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) {
            if (staggerIndex > 0) delay(staggerIndex * Motion.HistoryCardStagger.toLong())
            appear.animateTo(1f, Motion.springSnappy())
        }
    }
    val liftPx = with(LocalDensity.current) { 16.dp.toPx() }
    Box(
        Modifier.graphicsLayer {
            val p = appear.value
            alpha = p.coerceIn(0f, 1f)
            translationY = (1f - p) * liftPx
        }
    ) { content() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionHistoryRow(
    session: ActionHistorySession,
    mode: BodyweightMode,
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
                FitCheckbox(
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
            DeltaBadge(session, mode)
        }
        session.entries.forEachIndexed { index, entry ->
            val number = entry.setNumber.takeIf { it > 0 } ?: (index + 1)
            Row(
                Modifier.fillMaxWidth().testTag("history-set-${session.date}-${entry.entryId}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("第${number}组")
                entry.side?.let { side ->
                    HistorySideBadge(side, Modifier.testTag("history-side-${session.date}-${entry.entryId}"))
                }
                Text("：${entry.displayText}")
            }
        }
        // 容量口径跟随负重模式：自重只记次数，辅助看总次数/平均辅助，负重自重只算附加重量容量。
        val summary = when (mode) {
            BodyweightMode.EXTERNAL -> "总容量：${historyNumber(session.totalVolumeKg)} kg"
            BodyweightMode.WEIGHTED -> "附加容量：${historyNumber(session.totalVolumeKg)} kg"
            BodyweightMode.BODYWEIGHT -> "总次数：${session.totalReps} 次"
            BodyweightMode.ASSISTED ->
                "总次数：${session.totalReps} 次 · 平均辅助：${historyNumber(session.averageAssistKg)} kg"
        }
        Text(
            summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("history-session-summary-${session.date}")
        )
    }
}

/** 单边休息记录的侧别胶囊：右侧强调色、左侧中性色，方便一眼区分左右。 */
@Composable
private fun HistorySideBadge(side: SetSide, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (background, content) = when (side) {
        SetSide.RIGHT -> colors.primaryContainer to colors.onPrimaryContainer
        SetSide.LEFT -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Text(
        side.label,
        modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = content,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
private fun DeltaBadge(session: ActionHistorySession, mode: BodyweightMode) {
    when (mode) {
        BodyweightMode.EXTERNAL, BodyweightMode.WEIGHTED ->
            DeltaText(session.deltaFromPreviousKg, "kg", lowerIsBetter = false)
        BodyweightMode.BODYWEIGHT ->
            DeltaText(session.deltaFromPreviousReps?.toDouble(), "次", lowerIsBetter = false)
        BodyweightMode.ASSISTED ->
            DeltaText(session.deltaFromPreviousAssistKg, "kg", lowerIsBetter = true)
    }
}

@Composable
private fun DeltaText(delta: Double?, unit: String, lowerIsBetter: Boolean) {
    if (delta == null) {
        Text("首次记录", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        return
    }
    val text = when {
        delta > 0 -> "较上次 +${historyNumber(delta)} $unit"
        delta < 0 -> "较上次 ${historyNumber(delta)} $unit"
        else -> "较上次 持平"
    }
    val improved = if (lowerIsBetter) delta < 0 else delta > 0
    val regressed = if (lowerIsBetter) delta > 0 else delta < 0
    val color = when {
        improved -> MaterialTheme.colorScheme.primary
        regressed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text, color = color, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
}

private fun actionBodyweightMode(action: ActionEntity?): BodyweightMode =
    action?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() } ?: BodyweightMode.EXTERNAL

@Composable
private fun ActionHistoryTrendPanel(actionName: String, history: List<ActionHistorySession>, actionMode: BodyweightMode) {
    val availableModes = remember(actionMode) { ActionHistoryTrendMode.forBodyweightMode(actionMode) }
    var mode by rememberSaveable(actionMode) { mutableStateOf(availableModes.first()) }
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
                availableModes.forEach { item ->
                    LiquidGlassFilterChip(
                        selected = mode == item,
                        onClick = { mode = item },
                        label = item.label,
                        role = Role.RadioButton,
                        modifier = Modifier.testTag(
                            when (item) {
                                ActionHistoryTrendMode.VOLUME -> "history-mode-volume"
                                ActionHistoryTrendMode.ONE_RM -> "history-mode-1rm"
                                ActionHistoryTrendMode.REPS -> "history-mode-reps"
                                ActionHistoryTrendMode.ASSIST_VOLUME -> "history-mode-assist"
                            }
                        )
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ActionHistoryRange.entries.forEach { item ->
                    LiquidGlassFilterChip(
                        selected = range == item,
                        onClick = { range = item },
                        label = item.label,
                        role = Role.RadioButton,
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
                    val valueLabel = when (mode) {
                        ActionHistoryTrendMode.VOLUME ->
                            if (actionMode == BodyweightMode.WEIGHTED) "附加容量" else "总容量"
                        ActionHistoryTrendMode.ONE_RM ->
                            if (actionMode == BodyweightMode.WEIGHTED) "估算 1RM（附加）" else "估算 1RM"
                        ActionHistoryTrendMode.REPS -> "总次数"
                        ActionHistoryTrendMode.ASSIST_VOLUME -> "辅助量"
                    }
                    val recordLabel = if (mode.lowerIsBetter) "区间新低" else "区间新高"
                    Text(
                        "${point.date} · $valueLabel ${historyNumber(point.valueKg)} ${mode.unit}${if (point.isPersonalRecord) " · $recordLabel" else ""}",
                        Modifier.testTag("history-point-value"),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/** 数据点弹入时允许的轻微过冲（约 1.1 倍），比线性出现更有“点”感，但不夸张。 */
private val DotPopEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
/** 数据点开始弹出的提前量（占折线横向跨度的比例）：线头快扫到时圆点就弹出，保证最后一个点也能弹完。 */
private const val DOT_LEAD_FRACTION = 0.05f

@Composable
private fun ActionHistoryChart(
    points: List<ActionHistoryPoint>,
    selectedDate: String?,
    onSelect: (ActionHistoryPoint) -> Unit
) {
    var canvasWidth by remember { mutableFloatStateOf(1f) }
    val motion = LocalMotionEnabled.current
    // 折线从左往右生长：0→1 线性墙钟进度（600ms 减速曲线在绘制时按点换算），读取放在 Canvas draw lambda 里逐帧只重绘。
    val grow = remember { Animatable(if (motion) 0f else 1f) }
    val pointsKey = remember(points) { points.map { it.date to it.valueKg } }
    LaunchedEffect(pointsKey, motion) {
        if (!motion) {
            grow.snapTo(1f)
            return@LaunchedEffect
        }
        grow.snapTo(0f)
        grow.animateTo(1f, tween(Motion.HistoryLineGrow, easing = LinearEasing))
    }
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
        // 生长进度：raw 是 0→1 的线性墙钟，减速后得到线头当前位置 head（0..1）。
        val raw = grow.value.coerceIn(0f, 1f)
        val head = Motion.decelerate(raw)
        val headX = left + (right - left) * head
        if (points.size > 1) {
            val path = Path().apply {
                points.forEachIndexed { index, point ->
                    val offset = Offset(xAt(index), yAt(point.valueKg))
                    if (index == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
                }
            }
            // 线头从左往右揭开：只画 headX 左侧的部分，线本身先画满、由裁切露出。
            clipRect(left = 0f, top = 0f, right = headX.coerceAtMost(size.width), bottom = size.height) {
                drawPath(path, line, style = Stroke(width = 3.dp.toPx()))
            }
        }
        points.forEachIndexed { index, point ->
            val xFraction = if (points.size == 1) 1f else index.toFloat() / points.lastIndex
            // 圆点弹出进度：线头扫到该点前 DOT_LEAD_FRACTION 时起步；只有一个点时整体在 260ms 内直接弹出。
            val pop = if (points.size <= 1) {
                (raw * Motion.HistoryLineGrow / 260f).coerceIn(0f, 1f)
            } else {
                ((head - (xFraction - DOT_LEAD_FRACTION)) / DOT_LEAD_FRACTION).coerceIn(0f, 1f)
            }
            if (pop <= 0f) return@forEachIndexed
            val center = Offset(xAt(index), yAt(point.valueKg))
            val chosen = point.date == selectedDate
            val popScale = DotPopEasing.transform(pop).coerceAtLeast(0f)
            if (chosen) {
                // 选中竖线与选中点不参与弹入：线头到达后才一起出现，保持原尺寸。
                drawLine(selectedColor, Offset(center.x, top), Offset(center.x, bottom), strokeWidth = 1.5f)
                drawCircle(selectedColor, radius = 6.dp.toPx(), center = center)
                if (point.isPersonalRecord) {
                    drawCircle(Color(0xFFFFB300), radius = 8.dp.toPx(), center = center, style = Stroke(width = 2.dp.toPx()))
                }
            } else {
                drawCircle(line, radius = 4.dp.toPx() * popScale, center = center)
                if (point.isPersonalRecord) {
                    drawCircle(
                        Color(0xFFFFB300),
                        radius = 8.dp.toPx() * popScale,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }
    }
}

private fun historyNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    if (value == value.toLong().toDouble()) return value.toLong().toString()
    return String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}
