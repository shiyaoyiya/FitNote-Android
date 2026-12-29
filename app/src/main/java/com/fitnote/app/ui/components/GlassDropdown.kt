package com.fitnote.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class GlassDropdownOption(
    val value: String,
    val label: String,
    val testTag: String? = null
)

/**
 * 胶囊形液态玻璃下拉选择器（模板广场 / 计划广场的标签筛选共用）。
 *
 * 由自写的 [GlassMenuDropdown] 引擎驱动：
 * - 触发胶囊保持液态玻璃（展开时染主色、箭头旋转）；
 * - 菜单在主窗口的 [GlassMenuOverlayHost] 里绘制，用 kyant backdrop 采样页面做模糊 + 折射 + 高光；
 * - 动效照 Mochi 玻璃菜单：按下按钮菜单从胶囊矩形长成面板（弹簧带回弹），内容稍晚淡入；
 *   按住不松可以直接滑到选项上松手选中；轻点则保持展开，点选项 / 点外面 / 返回键收起。
 *
 * 需要页面根布局挂载 [GlassMenuOverlayHost]（FitNoteRoot 已统一挂载）；缺失时自动退回普通 Popup 实底菜单。
 *
 * @param morphSpeed 动画速度倍率，1 = 原速，>1 放慢（组件调试页慢放对照用）；业务页保持默认即可。
 */
@Composable
fun GlassDropdown(
    label: String,
    selectedLabel: String,
    selectedValue: String,
    options: List<GlassDropdownOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    menuTestTag: String? = null,
    minMenuWidth: Dp = 178.dp,
    maxMenuHeight: Dp = 292.dp,
    loadingText: String? = null,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    footer: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    morphSpeed: Float = 1f
) {
    val items = remember(options, selectedValue, loadingText) {
        buildList {
            if (options.isEmpty() && loadingText != null) {
                add(GlassMenuItem(label = loadingText, clickable = false))
            } else {
                options.forEach { option ->
                    add(
                        GlassMenuItem(
                            label = option.label,
                            testTag = option.testTag,
                            selected = option.value == selectedValue
                        )
                    )
                }
            }
        }
    }
    GlassMenuDropdown(
        label = label,
        selectedLabel = selectedLabel,
        items = items,
        onItemClick = { index ->
            val option = options.getOrNull(index)
            if (option != null) onSelect(option.value)
        },
        modifier = modifier,
        menuTestTag = menuTestTag,
        minMenuWidth = minMenuWidth,
        maxMenuHeight = maxMenuHeight,
        triggerHeight = triggerHeight,
        textStyle = textStyle,
        footer = footer,
        morphSpeed = morphSpeed
    )
}