package com.fitnote.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.fitnote.app.ui.DemoMochiCheckbox
import com.fitnote.app.ui.DemoMochiListRow
import com.fitnote.app.ui.DemoMochiListSection
import com.fitnote.app.ui.DemoMochiMarqueeText
import com.fitnote.app.ui.DemoMochiRadioButton
import com.fitnote.app.ui.DemoMochiSegmentedControl
import com.fitnote.app.ui.DemoMochiTooltip

/** 圆形复选圈（自研实现，样式与 Mochi 原版一致；不再在业务里调用 Mochi）。`onCheckedChange == null` 时仅展示状态。 */
@Composable
fun FitCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    DemoMochiCheckbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled
    )
}

/** 单选圆点（自研实现，样式与 Mochi 原版一致）。 */
@Composable
fun FitRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    DemoMochiRadioButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled
    )
}

/** 长按 / 悬停提示条（自研实现，样式与 Mochi 原版一致）。 */
@Composable
fun FitTooltip(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    if (!enabled || text.isBlank()) {
        androidx.compose.foundation.layout.Box(modifier) { content() }
        return
    }
    DemoMochiTooltip(text = text, modifier = modifier, enabled = true, content = content)
}

/** 跑马灯单行文本（自研实现）：放得下静态展示，放不下沿阅读方向滚动。 */
@Composable
fun FitMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    enabled: Boolean = true
) {
    DemoMochiMarqueeText(
        text = text,
        modifier = modifier,
        enabled = enabled,
        color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
        style = style
    )
}

/** 分段选择（自研实现）：2~5 个短选项的单选切换（如「按天数 / 按周」）。 */
@Composable
fun FitSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    items: List<String>,
    modifier: Modifier = Modifier
) {
    DemoMochiSegmentedControl(
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        items = items,
        modifier = modifier
    )
}

/** 分组列表卡片（自研实现）：透明底，行内由 [DemoMochiListRow] 画分隔线。 */
@Composable
fun FitListSection(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    dividerColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    content: @Composable () -> Unit
) {
    DemoMochiListSection(modifier = modifier, content = content)
}

/** 分组列表行（自研实现，补上副标题、行尾对勾与分隔线/按压缩放圆角）。 */
@Composable
fun FitListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    checked: Boolean = false,
    destructive: Boolean = false,
    showTopDivider: Boolean = false,
    roundTop: Boolean = false,
    roundBottom: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    DemoMochiListRow(
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        value = value,
        leading = leading,
        chevron = chevron,
        checked = checked,
        destructive = destructive,
        showTopDivider = showTopDivider,
        roundTop = roundTop,
        roundBottom = roundBottom,
        onClick = onClick
    )
}

/** 下拉菜单的一项。 */
data class FitMenuItem(
    val key: String,
    val label: String,
    val destructive: Boolean = false,
    val divider: Boolean = false
)

/** 圆形图标下拉菜单（「⋯」更多操作，自研水滴托盘动效实现）。 */
@Composable
fun FitIconDropdown(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<FitMenuItem>,
    onItemClick: (Int) -> Unit,
    iconRes: Int,
    modifier: Modifier = Modifier,
    contentDescription: String = "更多"
) {
    val entries = remember(items) {
        items.map { GlassMoreMenuItem(label = it.label, destructive = it.destructive, divider = it.divider) }
    }
    GlassMoreMenuButton(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        items = entries,
        onItemClick = onItemClick,
        iconRes = iconRes,
        modifier = modifier,
        contentDescription = contentDescription
    )
}
