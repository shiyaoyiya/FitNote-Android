package com.fitnote.app.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * FitNote 液态玻璃弹窗 / 更多菜单的可复用样式包：
 *
 * - [GlassV3Dialog]：按钮本体缩成水滴飞向屏幕中心、弹簧展开成玻璃弹窗（或自定义触发控件位置 + V3 飞行）；
 *   用 [GlassV3DialogStyles] 选择尺寸/圆角/锚点挖空，再通过 `copy(...)` 微调。
 * - [GlassV4Dialog]：V1 原版玻璃与吐泡动效 + 触发控件原地不动、弹窗始终居中；
 *   用 [GlassV4DialogStyles] 选择紧凑确认框或 560dp 大面板，再通过 `copy(...)` 微调。
 * - [GlassMoreMenuButton]：圆形「⋯」按钮 + 水滴托盘飞向菜单面板的更多菜单；
 *   用 [GlassMoreMenuStyles] 选择默认样式，再通过 `copy(...)` 微调。
 *
 * 这三个组件都自带完整的视觉与动效参数，业务页面只需要传触发位置、内容和样式预设即可复用；
 * V3/V4 需要页面根布局挂载 [GlassV3DialogHost] / [GlassMorphDialogHost]（FitNoteRoot 已统一挂载），
 * 更多菜单自带 Popup 覆盖层，不需要额外挂载宿主。
 */
@Immutable
data class GlassV3DialogStyle(
    val maxWidth: Dp = 560.dp,
    val maxHeightReduction: Dp = 0.dp,
    val verticalMargin: Dp = 24.dp,
    val panelCornerRadius: Dp = 30.dp,
    val anchorCornerRadius: Dp? = null,
    val anchorHole: Boolean = true,
)

object GlassV3DialogStyles {
    /** 通用 560dp 大面板（模板导入导出、添加纪念日、自动备份等）。 */
    val Standard = GlassV3DialogStyle()

    /** 320dp 紧凑卡片（两三个按钮的轻量确认/表单弹窗）。 */
    val Compact = GlassV3DialogStyle(
        maxWidth = 320.dp,
        verticalMargin = 16.dp,
        panelCornerRadius = 28.dp,
    )

    /** 悬浮圆钮触发，不挖空、用 14dp 锚点圆角跟随按钮轮廓。 */
    val FloatingButton = Standard.copy(
        anchorCornerRadius = 14.dp,
        anchorHole = false,
    )
}

@Immutable
data class GlassV4DialogStyle(
    val maxWidth: Dp = 320.dp,
    val maxHeightReduction: Dp = 0.dp,
    val verticalMargin: Dp = 16.dp,
    val contentPadding: Dp = 20.dp,
    val panelCornerRadius: Dp = 28.dp,
    val anchorCornerRadius: Dp? = null,
    val adaptiveMotion: Boolean = false,
)

object GlassV4DialogStyles {
    /** 默认 320dp / 28dp 圆角紧凑弹窗。 */
    val Standard = GlassV4DialogStyle()

    /** 560dp 大面板（内容自带 20dp 内边距、宽列表/卡片/整窗滚动）。 */
    val Large = GlassV4DialogStyle(
        maxWidth = 560.dp,
        verticalMargin = 24.dp,
        contentPadding = 0.dp,
        panelCornerRadius = 30.dp,
    )

    /** 560dp 大面板 + 距离自适应飞行曲线（页面头像/卡片等远距离触发）。 */
    val LargeAdaptive = Large.copy(adaptiveMotion = true)
}
