package com.fitnote.app.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiDropdownDefaults
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiItemLayout
import ui.feice.mochi.basic.MochiTabBar
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.effect.glass.LocalMochiBackdrop
import ui.feice.mochi.effect.glass.MochiBackdrop
import ui.feice.mochi.effect.glass.rememberMochiBackdrop
import ui.feice.mochi.theme.MochiHostTheme
import ui.feice.mochi.theme.MochiShadows
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.theme.darkColorScheme
import ui.feice.mochi.theme.defaultShapes
import ui.feice.mochi.theme.defaultTextStyles
import ui.feice.mochi.theme.lightColorScheme
import ui.feice.mochi.theme.mochiGlassMaterials

/**
 * 玻璃质感调试页里「Mochi 原版」对照所用的真实 mochi-compose 组件包装（仅调试包引入 mochi，正式包不含）。
 * 用 MochiHostTheme 局部套一层 mochi 主题（不动系统栏、不接管 FitNote 的全局主题），
 * 玻璃采样用页面局部的 rememberMochiBackdrop，与 FitNote 自己的 kyant backdrop 互不干扰。
 */

@Composable
fun LabMochiTheme(
    dark: Boolean,
    content: @Composable () -> Unit
) {
    val keyColor = MaterialTheme.colorScheme.primary
    val scheme = remember(dark, keyColor) {
        if (dark) darkColorScheme(keyColor = keyColor) else lightColorScheme(keyColor = keyColor)
    }
    MochiHostTheme(
        colors = scheme,
        textStyles = defaultTextStyles(),
        shapes = defaultShapes(),
        materials = mochiGlassMaterials(),
        shadows = MochiShadows(),
        contentColor = scheme.onSurface,
        content = content
    )
}

@Composable
fun rememberLabMochiBackdrop(dark: Boolean): MochiBackdrop {
    val bg = MaterialTheme.colorScheme.background
    return rememberMochiBackdrop(background = bg)
}

/** 真实 mochi MochiDropdown（玻璃 LiquidMenu，Cover 包裹模式：按钮按下去整颗变形成菜单并盖住按钮）。 */
@Composable
fun LabRealMochiDropdown(
    dark: Boolean,
    label: String,
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: MochiBackdrop,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val mochiItems = remember(items) { items.map { MochiItem(label = it) }.let { persistentListOf(*it.toTypedArray()) } }
    LabMochiTheme(dark = dark) {
        val colors = MochiDropdownDefaults.dropdownColors().copy(
            buttonColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EB),
            buttonContentColor = MochiTheme.colorScheme.onSurface,
            panelContentColor = MochiTheme.colorScheme.onSurface,
        )
        CompositionLocalProvider(LocalMochiBackdrop provides backdrop) {
            MochiDropdown(
                expanded = expanded,
                onExpandedChange = { expanded = it },
                items = mochiItems,
                onItemClick = { onSelect(it) },
                selectedIndex = selectedIndex,
                colors = colors,
                behavior = MochiDropdownDefaults.behavior(itemLayout = MochiItemLayout.Ios),
                menuWidth = 250.dp,
                modifier = modifier,
                buttonContent = {
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        fontSize = 15.sp,
                        color = MochiTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "⌄",
                        fontSize = 15.sp,
                        color = MochiTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )
                }
            )
        }
    }
}

/** 真实 mochi MochiTabBar（玻璃材质 bar = MochiGlassDefaults.Regular），宽度/高度/选中块动效全照原版。 */
@Composable
fun LabRealMochiTabBar(
    dark: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: MochiBackdrop,
    modifier: Modifier = Modifier
) {
    val tabs = remember {
        persistentListOf(
            MochiTabItem(label = "日历", icon = { tint ->
                Icon(painterResource(R.drawable.ic_tab_calendar), null, Modifier.size(24.dp), tint = tint)
            }),
            MochiTabItem(label = "模板", icon = { tint ->
                Icon(painterResource(R.drawable.ic_tab_template), null, Modifier.size(24.dp), tint = tint)
            }),
            MochiTabItem(label = "动作", icon = { tint ->
                Icon(painterResource(R.drawable.ic_tab_action), null, Modifier.size(24.dp), tint = tint)
            }),
            MochiTabItem(label = "统计", icon = { tint ->
                Icon(painterResource(R.drawable.ic_tab_stats), null, Modifier.size(24.dp), tint = tint)
            }),
            MochiTabItem(label = "备份", icon = { tint ->
                Icon(painterResource(R.drawable.ic_tab_backup), null, Modifier.size(24.dp), tint = tint)
            }),
        )
    }
    LabMochiTheme(dark = dark) {
        MochiTabBar(
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            items = tabs,
            modifier = modifier,
            behavior = MochiTabBarDefaults.behavior(),
            windowInsets = WindowInsets(0.dp),
            material = MochiTheme.materials.bar,
            backdrop = backdrop
        )
    }
}
