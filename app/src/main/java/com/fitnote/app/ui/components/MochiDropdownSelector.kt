package com.fitnote.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 下拉选择器（动作分类、统计部位、训练自重模式使用），选项复用 [GlassDropdownOption]。
 *
 * 与模板中心 [GlassDropdown] 共用同一套自写引擎 [GlassMenuDropdown]：
 * 胶囊触发 + 主窗口液态玻璃菜单（kyant backdrop 模糊 / 折射 / 高光）+ Mochi 玻璃菜单动效
 * （按下长出、按住滑选、松手缩回）。选中项用主色高亮，附加操作项（如动作分类的「管理身体部位」）
 * 放在菜单末尾，与选项之间用分隔线隔开。
 *
 * @param actionLabel 菜单末尾的附加操作项（如动作分类的「管理身体部位」），与选项之间用分隔线隔开。
 * @param actionIconRes 附加操作项的图标资源。
 * @param onAction 点击附加操作项时回调。
 */
@Composable
fun MochiDropdownSelector(
    label: String,
    selectedLabel: String,
    selectedValue: String,
    options: List<GlassDropdownOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    minMenuWidth: Dp = 178.dp,
    loadingText: String? = null,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    actionLabel: String? = null,
    actionIconRes: Int? = null,
    onAction: (() -> Unit)? = null
) {
    val menuItems = remember(options, selectedValue, loadingText, actionLabel, actionIconRes) {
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
            if (actionLabel != null) {
                add(
                    GlassMenuItem(
                        label = actionLabel,
                        iconRes = actionIconRes,
                        divider = true
                    )
                )
            }
        }
    }
    GlassMenuDropdown(
        label = label,
        selectedLabel = selectedLabel,
        items = menuItems,
        onItemClick = { index ->
            if (index in options.indices) {
                onSelect(options[index].value)
            } else if (actionLabel != null && index == menuItems.lastIndex) {
                // 附加操作项永远排在选项 / 加载提示之后（列表最后一项）。
                onAction?.invoke()
            }
        },
        modifier = modifier,
        minMenuWidth = minMenuWidth,
        triggerHeight = triggerHeight,
        textStyle = textStyle
    )
}