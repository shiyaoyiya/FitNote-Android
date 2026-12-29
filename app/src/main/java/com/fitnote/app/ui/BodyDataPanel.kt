package com.fitnote.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.fitnote.app.ui.components.FitRadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.ui.components.LiquidButtonGroup
import com.fitnote.app.ui.components.LiquidButtonGroupOption
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.data.BodyProfileEntity
import com.fitnote.app.data.WeightRecordEntity
import com.fitnote.app.domain.BodyField
import com.fitnote.app.domain.BodyProfile
import com.fitnote.app.domain.BodyProfileRules
import com.fitnote.app.domain.SevenDaySummary
import com.fitnote.app.domain.WeightPoint
import com.fitnote.app.domain.WeightRange
import com.fitnote.app.domain.WeightTrendRules
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun BodyDataPanel(
    vm: FitNoteViewModel,
    stored: BodyProfileEntity?,
    weights: List<WeightRecordEntity>,
    modifier: Modifier = Modifier
) {
    val today = LocalDate.now()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var gender by remember(stored?.updatedAt) {
        mutableStateOf(if (stored?.gender == "female") "女" else "男")
    }
    var birth by remember(stored?.updatedAt) { mutableStateOf(stored?.birthYearMonth.orEmpty()) }
    var height by remember(stored?.updatedAt) {
        mutableStateOf(stored?.heightCm?.takeIf { it > 0.0 }?.let(::formatBodyInput).orEmpty())
    }
    var weight by remember(stored?.updatedAt) {
        mutableStateOf(stored?.weightKg?.takeIf { it > 0.0 }?.let(::formatBodyInput).orEmpty())
    }
    var factor by remember(stored?.updatedAt) {
        mutableStateOf(formatBodyInput(stored?.activityFactor?.takeIf { it > 0.0 } ?: 1.2))
    }
    var showProfileErrors by remember { mutableStateOf(false) }

    val domainProfile = BodyProfile(
        gender = if (gender == "女") "female" else "male",
        birthYearMonth = birth,
        heightCm = height.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        weightKg = weight.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0,
        activityFactor = factor.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
    )
    val profileErrors = BodyProfileRules.validateProfile(domainProfile, today)
    val age = BodyProfileRules.age(birth, today)
    val bmr = BodyProfileRules.bmr(domainProfile, today)
    val tdee = BodyProfileRules.tdee(domainProfile, today)
    val factorNumber = factor.toDoubleOrNull()?.takeIf { it.isFinite() }
    val selectedStandard = factorNumber?.let(BodyProfileRules::standardOption)

    val initialComplete = stored != null &&
        stored.birthYearMonth.isNotBlank() && stored.heightCm > 0.0 &&
        stored.weightKg > 0.0 && stored.activityFactor > 0.0
    // null = follow the stored profile (complete profiles open collapsed); user toggle overrides.
    var manualCollapsed by remember { mutableStateOf<Boolean?>(null) }
    val collapsed = manualCollapsed ?: initialComplete

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Panel(Modifier.fillMaxWidth().testTag("body-quick-weight-module")) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("快捷记录体重", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (settings.showTodayEntry) {
                            "开启后首页快捷训练按钮旁显示体重记录快捷入口。"
                        } else {
                            "需先在「我的」开启快捷训练按钮，才能开启快捷记录体重。"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                LiquidGlassToggle(
                    checked = settings.showQuickWeightEntry && settings.showTodayEntry,
                    onCheckedChange = { enabled ->
                        vm.updateSettings { it.copy(showQuickWeightEntry = enabled) }
                    },
                    enabled = settings.showTodayEntry,
                    modifier = Modifier.testTag("body-quick-weight-toggle")
                )
            }
        }
        Panel(Modifier.fillMaxWidth().testTag("body-profile-module")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("身体档案与体重", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (collapsed) {
                        Text(
                            "档案已收起，仅显示 BMR 与 TDEE",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                LiquidGlassButton(
                    text = if (collapsed) "展开编辑" else "收起",
                    onClick = { manualCollapsed = !collapsed },
                    compact = true,
                    modifier = Modifier.testTag("body-profile-toggle")
                )
            }
            Text(
                "BMR ${bmr?.let { "${oneDecimal(it)} kcal/天" } ?: "--"} · " +
                    "TDEE ${tdee?.let { "${wholeNumber(it)} kcal/天" } ?: "--"}",
                color = if (bmr != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("body-metrics")
            )
            if (bmr == null || tdee == null) {
                Text(
                    "填写有效的性别、出生年月、身高、体重和活动系数后自动计算。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            AnimatedVisibility(
                visible = !collapsed,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.82f, stiffness = 430f),
                    expandFrom = Alignment.Top
                ) + fadeIn(tween(190)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f),
                    shrinkTowards = Alignment.Top
                ) + fadeOut(tween(130))
            ) {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                Text(
                    "档案与体重只保存在本地，并随备份导出。公式采用 Mifflin-St Jeor 与活动系数。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassFilterChip(selected = gender == "男", onClick = { gender = "男" }, label = "男", role = Role.RadioButton)
                    LiquidGlassFilterChip(selected = gender == "女", onClick = { gender = "女" }, label = "女", role = Role.RadioButton)
                    if (age > 0) {
                        Text("$age 岁", Modifier.align(Alignment.CenterVertically), color = MaterialTheme.colorScheme.primary)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        birth,
                        { birth = it },
                        Modifier.weight(1f).testTag("body-birth"),
                        label = { Text("出生年月") },
                        placeholder = { Text("1990-06") },
                        isError = showProfileErrors && profileErrors.any { it.field == BodyField.BIRTH_YEAR_MONTH },
                        singleLine = true
                    )
                    OutlinedTextField(
                        height,
                        { height = it },
                        Modifier.weight(1f).testTag("body-height"),
                        label = { Text("身高 cm") },
                        isError = showProfileErrors && profileErrors.any { it.field == BodyField.HEIGHT },
                        singleLine = true
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        weight,
                        { weight = it },
                        Modifier.weight(1f).testTag("body-weight"),
                        label = { Text("体重 kg") },
                        isError = showProfileErrors && profileErrors.any { it.field == BodyField.WEIGHT },
                        singleLine = true
                    )
                    OutlinedTextField(
                        factor,
                        { factor = it },
                        Modifier.weight(1f).testTag("body-factor"),
                        label = { Text("活动系数") },
                        supportingText = {
                            Text(selectedStandard?.name ?: if (factorNumber != null) "自定义" else "1.0-2.5")
                        },
                        isError = showProfileErrors && profileErrors.any { it.field == BodyField.ACTIVITY_FACTOR },
                        singleLine = true
                    )
                }

                Text("标准活动系数", fontWeight = FontWeight.SemiBold)
                BodyProfileRules.standardActivityFactors.forEach { option ->
                    val selected = selectedStandard?.value == option.value
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("body-factor-option-${formatBodyInput(option.value)}")
                            .clickable { factor = formatBodyInput(option.value) },
                        verticalAlignment = Alignment.Top
                    ) {
                        FitRadioButton(selected = selected, onClick = { factor = formatBodyInput(option.value) })
                        Column(Modifier.weight(1f)) {
                            Text("${option.name} · ${formatBodyInput(option.value)}", fontWeight = FontWeight.SemiBold)
                            Text(
                                option.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (selectedStandard == null && factorNumber != null && factorNumber in 1.0..2.5) {
                    Text(
                        "自定义活动系数 ${formatBodyInput(factorNumber)}，允许范围为 1.0-2.5。",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("body-factor-custom")
                    )
                }

                LiquidGlassButton(
                    text = "保存并记录今日体重",
                    onClick = {
                        showProfileErrors = true
                        if (profileErrors.isEmpty()) {
                            showProfileErrors = false
                            vm.saveBodyProfile(
                                gender = gender,
                                birth = birth,
                                height = domainProfile.heightCm,
                                weight = domainProfile.weightKg,
                                factor = domainProfile.activityFactor
                            )
                            manualCollapsed = true
                        }
                    },
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().testTag("body-save-profile")
                )
                if (showProfileErrors && profileErrors.isNotEmpty()) {
                    Text(
                        profileErrors.first().message,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("body-profile-error")
                    )
                }
                }
            }
        }

        Panel(Modifier.fillMaxWidth().testTag("body-trend-module")) {
            WeightHistorySection(vm, weights, today)
        }

        Panel(Modifier.fillMaxWidth().testTag("body-weight-entry-module")) {
            WeightCalendarEntry(vm, weights, today)
        }
    }
}

@Composable
private fun WeightHistorySection(
    vm: FitNoteViewModel,
    weights: List<WeightRecordEntity>,
    today: LocalDate
) {
    val history = remember(weights) {
        WeightTrendRules.history(
            weights.mapNotNull { record ->
                runCatching { LocalDate.parse(record.date) }.getOrNull()
                    ?.let { WeightPoint(it, record.weightKg) }
            }
        )
    }
    var activeRange by remember { mutableStateOf(WeightRange.ALL) }
    val visible = remember(history, activeRange, today) {
        WeightTrendRules.visible(history, activeRange, today)
    }
    val summary = remember(history, today) {
        WeightTrendRules.sevenDaySummary(history, today)
    }
    var selectedIndex by remember(activeRange) { mutableStateOf<Int?>(null) }
    LaunchedEffect(activeRange, visible) { selectedIndex = null }

    Text("体重趋势", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    if (history.isNotEmpty()) {
        LiquidButtonGroup(
            options = WeightRange.entries.map { range ->
                LiquidButtonGroupOption(
                    key = range.name,
                    label = range.label,
                    testTag = "body-weight-range-${range.name}"
                )
            },
            selectedKey = activeRange.name,
            onSelect = { key ->
                activeRange = WeightRange.valueOf(key)
                selectedIndex = null
            },
            modifier = Modifier.testTag("body-weight-range-group"),
            compact = true,
            height = 40.dp
        )
    }

    when {
        history.isEmpty() -> Box(
            Modifier.fillMaxWidth().height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "暂无体重记录，填写体重后自动生成趋势图",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("body-weight-empty")
            )
        }
        visible.isEmpty() -> Box(
            Modifier.fillMaxWidth().height(120.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "${activeRange.label}范围内暂无记录",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("body-weight-empty")
            )
        }
        else -> {
            val inspected = selectedIndex?.let(visible::getOrNull) ?: visible.last()
            Text(
                if (selectedIndex != null) {
                    "${inspected.date} · ${decimal(inspected.weightKg)} kg"
                } else {
                    "最新：${inspected.date} · ${decimal(inspected.weightKg)} kg"
                },
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("body-weight-readout")
            )
            WeightTrendChart(
                points = visible,
                selectedIndex = selectedIndex,
                onSelectedIndexChanged = { selectedIndex = it }
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(visible.first().date.toString(), style = MaterialTheme.typography.labelSmall)
                Text(visible.last().date.toString(), style = MaterialTheme.typography.labelSmall)
            }
            Text(
                "按住趋势图并左右滑动，可查看每一天的体重。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }

    if (summary != null) {
        SevenDaySummaryBlock(summary)
    } else if (history.isNotEmpty()) {
        Text(
            "当前没有可用于计算近 7 天均值的记录。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun SevenDaySummaryBlock(summary: SevenDaySummary) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text("近 7 天平均体重", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(
            "${twoDecimals(summary.averageKg)} kg" + if (summary.insufficient) " · 样本不足（${summary.sampleCount} 天）" else "",
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("body-seven-day-average")
        )
        Text("相比前 7 天", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(
            summary.changeFromPreviousWeekKg?.let { change ->
                val sign = if (change > 0.0) "+" else ""
                "$sign${twoDecimals(change)} kg"
            } ?: "记录不足，暂不显示两周变化",
            color = when {
                summary.changeFromPreviousWeekKg == null -> MaterialTheme.colorScheme.onSurfaceVariant
                summary.changeFromPreviousWeekKg > 0.0 -> MaterialTheme.colorScheme.error
                summary.changeFromPreviousWeekKg < 0.0 -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            },
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("body-seven-day-change")
        )
        Text(
            "近 7 天均值随日期每日滚动；变化是最近 7 个自然日均值减去前 7 个自然日均值。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun WeightTrendChart(
    points: List<WeightPoint>,
    selectedIndex: Int?,
    onSelectedIndexChanged: (Int?) -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(190.dp)
            .testTag("body-weight-chart")
            .pointerInput(points) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun select(position: Offset) {
                        val left = 20.dp.toPx()
                        val right = size.width - 16.dp.toPx()
                        val fraction = ((position.x - left) / (right - left).coerceAtLeast(1f)).toDouble()
                        onSelectedIndexChanged(WeightTrendRules.nearestIndex(fraction, points.size))
                    }

                    down.consume()
                    select(down.position)
                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            pressed = false
                        } else {
                            pressed = change.pressed
                            change.consume()
                            if (pressed) select(change.position)
                        }
                    }
                }
            }
    ) {
        val left = 20.dp.toPx()
        val right = 16.dp.toPx()
        val top = 16.dp.toPx()
        val bottom = 16.dp.toPx()
        val plotWidth = (size.width - left - right).coerceAtLeast(1f)
        val plotHeight = (size.height - top - bottom).coerceAtLeast(1f)
        val firstWeight = points.first().weightKg
        val maxDeviation = points.maxOf { abs(it.weightKg - firstWeight) }
        val halfRange = maxOf(maxDeviation * 1.15, 0.5)
        val yMin = firstWeight - halfRange
        val yMax = firstWeight + halfRange

        fun xAt(index: Int): Float =
            if (points.size == 1) left + plotWidth / 2f
            else left + plotWidth * index / (points.size - 1)

        fun yAt(weightKg: Double): Float =
            top + ((yMax - weightKg) / (yMax - yMin) * plotHeight).toFloat()

        repeat(4) { line ->
            val y = top + plotHeight * line / 3f
            drawLine(grid.copy(alpha = .55f), Offset(left, y), Offset(left + plotWidth, y), strokeWidth = 1.dp.toPx())
        }
        drawLine(grid, Offset(left, top), Offset(left, top + plotHeight), strokeWidth = 1.dp.toPx())
        drawLine(grid, Offset(left, top + plotHeight), Offset(left + plotWidth, top + plotHeight), strokeWidth = 1.dp.toPx())

        val path = Path()
        points.forEachIndexed { index, point ->
            val x = xAt(index)
            val y = yAt(point.weightKg)
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path,
            primary,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        points.forEachIndexed { index, point ->
            drawCircle(primary, 3.dp.toPx(), Offset(xAt(index), yAt(point.weightKg)))
        }

        val active = selectedIndex?.coerceIn(points.indices)
        if (active != null) {
            val x = xAt(active)
            val y = yAt(points[active].weightKg)
            drawLine(
                primary.copy(alpha = .7f),
                Offset(x, top),
                Offset(x, top + plotHeight),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
            )
            drawCircle(surface, 6.dp.toPx(), Offset(x, y))
            drawCircle(primary, 4.dp.toPx(), Offset(x, y))
        } else {
            val last = points.lastIndex
            val x = xAt(last)
            val y = yAt(points[last].weightKg)
            drawCircle(surface, 5.dp.toPx(), Offset(x, y))
            drawCircle(primary, 3.dp.toPx(), Offset(x, y))
        }
    }
}

private fun formatBodyInput(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

private fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

private fun wholeNumber(value: Double): String = String.format(Locale.US, "%.0f", value)

private fun twoDecimals(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun decimal(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
