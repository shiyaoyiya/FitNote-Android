package com.fitnote.app.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiAlign
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiIconDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiOpenMode
import ui.feice.mochi.basic.MochiRadioButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSegmentedDefaults
import ui.feice.mochi.basic.MochiStepper
import ui.feice.mochi.basic.MochiTooltip
import ui.feice.mochi.effect.content.MochiMarqueeText
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.material3.MochiMaterialTheme

/**
 * FitNote 局部接入 Mochi 组件时使用的主题桥。
 * 只把 FitNote 当前 M3 配色 / 字体 / 圆角映射给 Mochi（纯色材质），
 * 不挂 MochiTheme 根主题、不开启 mochi 玻璃引擎，页面级液态玻璃保持原样。
 */
@Composable
fun FitNoteMochiTheme(content: @Composable () -> Unit) {
    MochiMaterialTheme(useMochiControls = true, content = content)
}

/** Mochi 圆形复选圈，替换 M3 Checkbox。`onCheckedChange == null` 时仅展示状态。 */
@Composable
fun FitCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    FitNoteMochiTheme {
        MochiCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            enabled = enabled
        )
    }
}

/** Mochi 单选圆点，替换 M3 RadioButton。 */
@Composable
fun FitRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    FitNoteMochiTheme {
        MochiRadioButton(
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled
        )
    }
}

/** Mochi 长按 / 悬停提示条。 */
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
    FitNoteMochiTheme {
        MochiTooltip(text = text, modifier = modifier, enabled = true, content = content)
    }
}

/** Mochi 跑马灯单行文本：放得下静态展示，放不下沿阅读方向滚动，减弱动态效果时回退单行省略。 */
@Composable
fun FitMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    enabled: Boolean = true
) {
    FitNoteMochiTheme {
        MochiMarqueeText(
            text = text,
            modifier = modifier,
            enabled = enabled,
            color = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurface else color,
            style = style
        )
    }
}

/** Mochi 分段选择：2~5 个短选项的单选切换（如「按天数 / 按周」）。 */
@Composable
fun FitSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    items: List<String>,
    modifier: Modifier = Modifier
) {
    FitNoteMochiTheme {
        val labels = remember(items) { persistentListOf(*items.toTypedArray()) }
        // 轨道和滑块沿用应用自己的蓝灰底色，不用 Mochi 材质主题默认的灰紫。
        val track = MaterialTheme.colorScheme.surfaceVariant
        val thumb = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
            lerp(track, Color.White, 0.16f)
        } else {
            Color.White
        }
        MochiSegmentedControl(
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            items = labels,
            modifier = modifier,
            colors = MochiSegmentedDefaults.colors(track = track, thumb = thumb)
        )
    }
}

/** Mochi 步进器：数值 + 一对 − / ＋ 胶囊按钮，支持长按连续加减。 */
@Composable
fun FitStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier,
    format: (Long) -> String = { it.toString() }
) {
    FitNoteMochiTheme {
        MochiStepper(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            range = range,
            format = format
        )
    }
}

/** Mochi 分组列表卡片：内部直接放 `MochiListRow`（已由本组件外层主题包裹）。 */
@Composable
fun FitListSection(
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Transparent,
    dividerColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
    content: @Composable () -> Unit
) {
    FitNoteMochiTheme {
        MochiListCard(
            modifier = modifier,
            colors = MochiListDefaults.colors(container = containerColor, divider = dividerColor),
            content = content
        )
    }
}

/** Mochi 下拉菜单的一项。 */
data class FitMenuItem(
    val key: String,
    val label: String,
    val destructive: Boolean = false,
    val divider: Boolean = false
)

/** Mochi 圆形图标下拉菜单（「⋯」更多操作）。 */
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
    FitNoteMochiTheme {
        val entries = remember(items) {
            persistentListOf(
                *items.map { MochiItem(label = it.label, destructive = it.destructive, divider = it.divider) }
                    .toTypedArray()
            )
        }
        val tint = MaterialTheme.colorScheme.onSurface
        MochiIconDropdown(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            items = entries,
            onItemClick = onItemClick,
            modifier = modifier,
            icon = {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = contentDescription,
                    tint = tint
                )
            }
        )
    }
}

/** FitNote 下拉菜单（文字/胶囊按钮 + 选项列表）的一项。 */
data class FitDropdownItem(
    val label: String,
    val iconRes: Int? = null,
    val destructive: Boolean = false,
    val divider: Boolean = false,
    val selected: Boolean = false
)

/**
 * Mochi 下拉菜单：与「⋯」更多菜单同一套弹层引擎（按下按钮鼓起发光、菜单从按钮长出、
 * 按住滑选、松手缩回）。配色按 FitNote 卡片色桥接：浅色白面板 / 深色 #1C1C1C，选中项主色高亮。
 */
@Composable
fun FitDropdown(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<FitDropdownItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    menuWidth: Dp = 220.dp,
    buttonMinHeight: Dp = 44.dp,
    buttonPadding: PaddingValues = PaddingValues(horizontal = 12.dp),
    buttonContent: @Composable RowScope.() -> Unit
) {
    FitNoteMochiTheme {
        val colors = MaterialTheme.colorScheme
        val dark = colors.surface.luminance() < 0.5f
        val panel = if (dark) Color(0xFF222225) else Color.White
        val entries = remember(items) {
            persistentListOf(
                *items.map { item ->
                    val icon = item.iconRes
                    MochiItem(
                        label = item.label,
                        destructive = item.destructive,
                        divider = item.divider,
                        checked = item.selected,
                        icon = if (icon != null) {
                            { tint: Color ->
                                Icon(
                                    painter = painterResource(icon),
                                    contentDescription = null,
                                    tint = tint
                                )
                            }
                        } else {
                            null
                        }
                    )
                }.toTypedArray()
            )
        }
        val dropdownColors = MochiDropdownDefaults.dropdownColors(
            buttonColor = colors.surfaceVariant,
            buttonContentColor = colors.onSurface,
            panelColor = panel,
            panelContentColor = colors.onSurface,
            selectedColor = colors.primary.copy(alpha = 0.13f),
            selectedContentColor = colors.primary,
            highlightColor = colors.onSurface.copy(alpha = if (dark) 0.12f else 0.08f),
            destructiveColor = colors.error,
            glowColor = Color.White.copy(alpha = if (dark) 0.14f else 0.3f)
        )
        val behavior = remember {
            MochiDropdownDefaults.behavior(openMode = MochiOpenMode.Detach, align = MochiAlign.Start)
        }
        MochiDropdown(
            expanded = expanded,
            onExpandedChange = onExpandedChange,
            items = entries,
            onItemClick = onItemClick,
            modifier = modifier,
            enabled = enabled,
            colors = dropdownColors,
            behavior = behavior,
            menuWidth = menuWidth,
            buttonPadding = buttonPadding,
            buttonMinHeight = buttonMinHeight,
            buttonContent = buttonContent
        )
    }
}