package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.StatBaselineRepository
import com.fitnote.app.data.StatBaselineSaveResult
import com.fitnote.app.domain.StatBaselineAssessment
import com.fitnote.app.domain.StatBaselineCalculator
import com.fitnote.app.domain.StatBaselineConfig
import com.fitnote.app.domain.StatBaselineInput
import com.fitnote.app.domain.StatBaselineRules
import com.fitnote.app.domain.StatPartDisplayRules
import com.fitnote.app.domain.StatRangeMode
import com.fitnote.app.domain.StatTrainingStatus
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassMorphDialog
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.rememberDragReorderState
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatBaselineStatusPanel(
    vm: FitNoteViewModel,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    onOpenBaselineSettings: (Rect) -> Unit,
    rowLimit: Int = Int.MAX_VALUE
) {
    val savedConfig by vm.statConfig.collectAsStateWithLifecycle()
    val baselines by vm.statBaselines.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    val displayConfig by vm.statPartDisplay.config.collectAsStateWithLifecycle()
    val config = remember(savedConfig, baselines) {
        StatBaselineRepository.configFrom(savedConfig, baselines)
    }
    // 后台线程计算各部位的压力评估，首帧先留白，算完自动补上。
    val assessments = rememberBackgroundResult(
        "stat-baseline-assessments",
        entries, stages, actions, days, dayTemplates, categories, subcategories,
        actionCategories, actionSubcategories, config
    ) {
        StatBaselineCalculator.calculate(
            entries, stages, actions, categories, subcategories,
            actionCategories, actionSubcategories, days, dayTemplates, config
        )
    }
    val orderedParts = remember(displayConfig) { StatPartDisplayRules.orderedParts(displayConfig) }
    val visibleParts = remember(displayConfig) { orderedParts.filter { it.id !in displayConfig.hidden } }
    val hiddenParts = remember(displayConfig) { orderedParts.filter { it.id in displayConfig.hidden } }
    val visiblePartsById = remember(visibleParts) { visibleParts.associateBy { it.id } }
    val visibleKeys = visibleParts.map { it.id }
    val assessmentsById = remember(assessments) { assessments?.associateBy { it.partId }.orEmpty() }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    var settingsButtonBounds by remember { mutableStateOf(Rect.Zero) }
    val spacingPx = with(density) { 8.dp.toPx() }
    val fallbackItemHeightPx = with(density) { 92.dp.toPx() }
    val dragState = rememberDragReorderState(
        keys = visibleKeys,
        spacingPx = spacingPx,
        fallbackItemHeightPx = fallbackItemHeightPx
    )
    val rowHeightsPx = remember { mutableStateMapOf<String, Int>() }
    val stateOrder = dragState.order.toList()
    val topsPx = buildList {
        var top = 0f
        stateOrder.forEach { id ->
            add(top)
            top += (rowHeightsPx[id]?.toFloat() ?: fallbackItemHeightPx) + spacingPx
        }
    }
    val totalHeightPx = if (stateOrder.isEmpty()) 0f else topsPx.last() +
        (rowHeightsPx[stateOrder.last()]?.toFloat() ?: fallbackItemHeightPx)

    Panel(Modifier.fillMaxWidth().testTag("stat-baseline-status-panel")) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "部位压力状态",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Box(Modifier.onGloballyPositioned { settingsButtonBounds = it.boundsInWindow() }) {
                LiquidGlassButton(
                    text = "基线设置",
                    onClick = { onOpenBaselineSettings(settingsButtonBounds) },
                    compact = true,
                    modifier = Modifier.testTag("stat-baseline-settings-open")
                )
            }
        }
        if (config == null) {
            Text(
                "尚未保存基线，各部位当前显示“未知”。点击右上角“基线设置”填写或确认自适应设置后保存即可启用。",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("stat-baseline-unconfigured")
            )
        }
        if (visibleParts.isEmpty()) {
            Text(
                "已隐藏全部部位，可在下方“已隐藏部位”中重新打开。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("stat-baseline-all-hidden")
            )
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(with(density) { totalHeightPx.toDp() })
            ) {
                // Live drag order: the lifted row follows the finger while neighbours glide to
                // their new slots instead of jumping or rebuilding the whole panel.
                stateOrder.forEachIndexed { index, partId ->
                    if (index >= rowLimit) return@forEachIndexed
                    val part = visiblePartsById[partId] ?: return@forEachIndexed
                    val assessment = assessmentsById[part.id] ?: return@forEachIndexed
                    key(partId) {
                        val isDragging = dragState.draggingId == partId
                        val targetTopPx = topsPx.getOrElse(index) { 0f }
                        val animatedTopPx by animateFloatAsState(
                            targetValue = targetTopPx,
                            animationSpec = Motion.spec(Motion.Control, 0.5f),
                            label = "stat-row-top-$partId"
                        )
                        val lifted by animateFloatAsState(
                            targetValue = if (isDragging) 1f else 0f,
                            animationSpec = Motion.spec(Motion.Control, 0.001f),
                            label = "stat-row-lift-$partId"
                        )
                        val rowShape = RoundedCornerShape(16.dp)
                        val surface = MaterialTheme.colorScheme.surface
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .zIndex(if (isDragging) 1f else 0f)
                                .offset {
                                    IntOffset(
                                        x = 0,
                                        y = if (isDragging) targetTopPx.roundToInt()
                                        else animatedTopPx.roundToInt()
                                    )
                                }
                                .graphicsLayer {
                                    translationY = if (isDragging) dragState.dragOffsetY else 0f
                                    val scale = 1f + 0.018f * lifted
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = 18.dp.toPx() * lifted
                                    shape = rowShape
                                    clip = false
                                }
                                .background(surface.copy(alpha = 0.96f * lifted), rowShape)
                                .onSizeChanged {
                                    rowHeightsPx[partId] = it.height
                                    dragState.recordHeight(partId, it.height)
                                }
                                .pointerInput(partId) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            dragState.start(partId)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            dragState.dragBy(dragAmount.y)
                                        },
                                        onDragEnd = {
                                            val newVisibleOrder = dragState.finish()
                                            val currentOrderedIds = orderedParts.map { it.id }
                                            val merged = StatPartDisplayRules.mergeVisibleOrder(newVisibleOrder, currentOrderedIds)
                                            if (merged != displayConfig.order) {
                                                vm.updateStatPartDisplay { it.copy(order = merged) }
                                            }
                                        },
                                        onDragCancel = {
                                            dragState.finish()
                                        }
                                    )
                                }
                                .testTag("stat-baseline-row-${part.id}")
                        ) {
                            StatBaselineAssessmentRow(
                                assessment = assessment,
                                visible = true,
                                onVisibleChange = { visible ->
                                    vm.updateStatPartDisplay {
                                        it.copy(
                                            hidden = if (visible) it.hidden - part.id else it.hidden + part.id
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
        if (hiddenParts.isNotEmpty()) {
            HorizontalDivider()
            Text(
                "已隐藏部位",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("stat-baseline-hidden-section")
            )
            hiddenParts.forEach { part ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        part.name,
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LiquidGlassToggle(
                        checked = false,
                        onCheckedChange = { visible ->
                            if (visible) {
                                vm.updateStatPartDisplay { it.copy(hidden = it.hidden - part.id) }
                            }
                        },
                        modifier = Modifier.testTag("stat-baseline-hidden-${part.id}")
                    )
                }
            }
        }
    }
}

@Composable
private fun StatBaselineAssessmentRow(
    assessment: StatBaselineAssessment,
    visible: Boolean,
    onVisibleChange: (Boolean) -> Unit
) {
    val statusColor = when (assessment.status) {
        StatTrainingStatus.HIGH -> MaterialTheme.colorScheme.error
        StatTrainingStatus.NORMAL -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "⋮⋮",
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
            modifier = Modifier.testTag("stat-baseline-drag-${assessment.partId}")
        )
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    assessment.partName,
                    Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    assessment.status.label,
                    color = statusColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("stat-baseline-status-${assessment.partId}")
                )
            }
            val metricText = when (assessment.rangeMode) {
                StatRangeMode.ADAPTIVE_PER_TRAINING_DAY -> {
                    "${formatDecimal(assessment.metricValue)} 组/训练日，区间 " +
                        "${formatDecimal(assessment.rangeLow)}–${formatDecimal(assessment.rangeHigh)}；" +
                        "8 周历史 ${assessment.adaptiveHistory.sets} 组 / ${assessment.adaptiveHistory.days} 日"
                }
                StatRangeMode.FIXED_WEEKLY -> {
                    "折算 ${formatDecimal(assessment.metricValue)} 组/周，固定区间 " +
                        "${formatDecimal(assessment.rangeLow)}–${formatDecimal(assessment.rangeHigh)} 组/周"
                }
                null -> assessment.reason ?: "暂无可用结果"
            }
            Text(metricText, style = MaterialTheme.typography.bodySmall)
            if (assessment.window.days > 0) {
                Text(
                    "近 14 天 ${assessment.window.sets} 个有效组 / ${assessment.window.days} 个训练日",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            assessment.reason?.takeIf { assessment.rangeMode == StatRangeMode.ADAPTIVE_PER_TRAINING_DAY }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        LiquidGlassToggle(
            checked = visible,
            onCheckedChange = onVisibleChange,
            modifier = Modifier.testTag("stat-baseline-visible-${assessment.partId}")
        )
    }
}

@Composable
fun StatBaselineSettingsDialog(
    vm: FitNoteViewModel,
    sourceBounds: Rect,
    onDismiss: () -> Unit
) {
    val savedConfig by vm.statConfig.collectAsStateWithLifecycle()
    val baselines by vm.statBaselines.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    val config = remember(savedConfig, baselines) {
        StatBaselineRepository.configFrom(savedConfig, baselines)
    }
    val repository = remember(vm) { StatBaselineRepository(vm.db) }
    val scope = rememberCoroutineScope()
    var adaptive by remember(config) { mutableStateOf(config?.adaptive ?: false) }
    val inputs = remember(config) {
        mutableStateMapOf<String, StatBaselineInput>().apply {
            StatBaselineRules.parts.forEach { part ->
                val range = config?.ranges?.get(part.id) ?: part.defaultRange
                put(part.id, StatBaselineInput(displayRangeNumber(range.low), displayRangeNumber(range.high)))
            }
        }
    }
    // 自适应开启后输入框只读：实时用近 8 周历史算出每个部位的 ±30% 区间（组/训练日）并展示。
    val adaptivePreviewConfig = remember(config) {
        StatBaselineConfig(
            adaptive = true,
            ranges = config?.ranges ?: StatBaselineRules.parts.associate { it.id to it.defaultRange }
        )
    }
    val adaptiveAssessments = rememberBackgroundResult(
        "stat-baseline-adaptive",
        entries, stages, actions, days, dayTemplates, categories, subcategories,
        actionCategories, actionSubcategories, adaptivePreviewConfig
    ) {
        StatBaselineCalculator.calculate(
            entries, stages, actions, categories, subcategories,
            actionCategories, actionSubcategories, days, dayTemplates, adaptivePreviewConfig
        )
    }
    val adaptiveRanges = remember(adaptiveAssessments) {
        adaptiveAssessments.orEmpty()
            .filter { it.rangeMode == StatRangeMode.ADAPTIVE_PER_TRAINING_DAY }
            .mapNotNull { a ->
                val low = a.rangeLow ?: return@mapNotNull null
                val high = a.rangeHigh ?: return@mapNotNull null
                a.partId to (low to high)
            }
            .toMap()
    }
    var message by remember { mutableStateOf<String?>(null) }
    var invalidPart by remember { mutableStateOf<String?>(null) }

    GlassMorphDialog(
        visible = true,
        sourceBounds = sourceBounds,
        onDismissRequest = onDismiss,
        maxWidth = 560.dp,
        verticalMargin = 24.dp,
        contentPadding = 0.dp,
        panelCornerRadius = 30.dp
    ) {
        Column(
            Modifier.fillMaxWidth().testTag("stat-baseline-dialog").padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "训练基线设置",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("stat-baseline-close"))
            }
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("自适应基线", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (adaptive) "按前 8 周每训练日均值 ±30%；历史不足两天时回退固定区间。"
                            else "固定区间按组/周比较；开启后优先用个人近 8 周历史。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LiquidGlassToggle(
                        checked = adaptive,
                        onCheckedChange = {
                            adaptive = it
                            message = null
                            invalidPart = null
                        },
                        modifier = Modifier.testTag("stat-baseline-adaptive")
                    )
                }
                HorizontalDivider()
                Text(
                    if (adaptive) "自适应区间（组/训练日，按近 8 周历史实时计算，开启时不可手动修改）"
                    else "自定义固定区间（组/周，仅支持非负数字）",
                    fontWeight = FontWeight.SemiBold
                )
                StatBaselineRules.parts.forEach { part ->
                    val input = inputs[part.id] ?: StatBaselineInput("", "")
                    val adaptiveRange = if (adaptive) adaptiveRanges[part.id] else null
                    val displayInput = if (adaptiveRange != null) {
                        StatBaselineInput(formatDecimal(adaptiveRange.first), formatDecimal(adaptiveRange.second))
                    } else {
                        input
                    }
                    Column {
                        Text(
                            part.name,
                            color = if (invalidPart == part.id) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = displayInput.low,
                                onValueChange = {
                                    inputs[part.id] = input.copy(low = it)
                                    message = null
                                    invalidPart = null
                                },
                                enabled = !adaptive,
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("stat-baseline-low-${part.id}"),
                                label = { Text("下限") }
                            )
                            OutlinedTextField(
                                value = displayInput.high,
                                onValueChange = {
                                    inputs[part.id] = input.copy(high = it)
                                    message = null
                                    invalidPart = null
                                },
                                enabled = !adaptive,
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("stat-baseline-high-${part.id}"),
                                label = { Text("上限") }
                            )
                        }
                    }
                }
                message?.let {
                    Text(
                        it,
                        color = if (invalidPart != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("stat-baseline-message")
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassButton(
                    text = "重置默认",
                    onClick = {
                        adaptive = false
                        StatBaselineRules.parts.forEach { part ->
                            val range = part.defaultRange
                            inputs[part.id] = StatBaselineInput(
                                displayRangeNumber(range.low),
                                displayRangeNumber(range.high)
                            )
                        }
                        message = "已还原默认值，点击保存后生效"
                        invalidPart = null
                    },
                    modifier = Modifier.testTag("stat-baseline-reset")
                )
                LiquidGlassButton(
                    text = "保存基线",
                    onClick = {
                        scope.launch {
                            when (val result = repository.save(adaptive, inputs.toMap())) {
                                is StatBaselineSaveResult.Saved -> {
                                    message = if (adaptive) "基线已保存：优先自适应，历史不足时回退固定区间"
                                    else "固定基线已保存"
                                    invalidPart = null
                                }
                                is StatBaselineSaveResult.Invalid -> {
                                    message = result.message
                                    invalidPart = result.partId
                                }
                                is StatBaselineSaveResult.Failed -> {
                                    message = result.message
                                    invalidPart = "storage"
                                }
                            }
                        }
                    },
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("stat-baseline-save")
                )
            }
        }
    }
}

private fun displayRangeNumber(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)

private fun formatDecimal(value: Double?): String {
    if (value == null || !value.isFinite()) return "—"
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded == rounded.roundToInt().toDouble()) rounded.roundToInt().toString()
    else String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
}