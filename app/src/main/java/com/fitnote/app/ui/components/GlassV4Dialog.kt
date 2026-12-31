package com.fitnote.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect

/**
 * V4 弹窗（原 V1 原版弹窗 × V3 交互外壳结合版）：
 * - 玻璃面板、锚点挖空、液滴从触发控件边缘吐出/飞回、拖影与内容显影已整体改用独立 V4 引擎
 *   [GlassV4StandaloneDialog]（实现搬进 V4 内部，不再依赖 V1 的 [GlassMorphDialog] / 宿主）；
 * - 触发控件始终停留在原位，不缩成液滴本身，弹窗永远落在屏幕正中央；
 * - [sourceBounds] 为空或 [Rect.Zero] 时，液滴起点与回收到屏幕中心；
 * - 尺寸、圆角、内边距与动效开关统一收进 [GlassV4DialogStyle]，可先用
 *   [GlassV4DialogStyles.Standard] / [GlassV4DialogStyles.Large] / [GlassV4DialogStyles.LargeAdaptive]，
 *   再通过 `copy(...)` 按页面微调；需要页面根布局挂载 [GlassV4StandaloneDialogHost]（FitNoteRoot 已统一挂载）。
 */
@Composable
fun GlassV4Dialog(
    visible: Boolean,
    sourceBounds: Rect,
    onDismissRequest: () -> Unit,
    style: GlassV4DialogStyle = GlassV4DialogStyles.Standard,
    content: @Composable () -> Unit
) {
    GlassV4StandaloneDialog(
        visible = visible,
        sourceBounds = sourceBounds,
        onDismissRequest = onDismissRequest,
        maxWidth = style.maxWidth,
        maxHeightReduction = style.maxHeightReduction,
        verticalMargin = style.verticalMargin,
        contentPadding = style.contentPadding,
        panelCornerRadius = style.panelCornerRadius,
        anchorCornerRadius = style.anchorCornerRadius,
        adaptiveMotion = style.adaptiveMotion,
        content = content
    )
}
