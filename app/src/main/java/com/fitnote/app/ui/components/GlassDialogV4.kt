package com.fitnote.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * 旧版 [GlassDialog] 的 V4 动效改版封装：内容布局与旧版一致（默认 560dp 大面板、内容自带内边距），
 * 动效改走独立 V4 引擎 [GlassV4StandaloneDialog]（不依赖 V1 的 [GlassMorphDialog]）。
 *
 * [sourceBounds] 是触发按钮在窗口里的位置：有触发按钮时液滴从按钮边缘吐出/飞回按钮；
 * 传 null 或空矩形/Rect.Zero（无触发按钮）时，液滴起点与回收到屏幕中心。
 */
@Composable
fun GlassDialogV4(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    sourceBounds: Rect? = null,
    style: GlassV4DialogStyle = GlassV4DialogStyles.Large,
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

/**
 * 旧版 [GlassAlert] 的 V4 动效改版封装：警示图标 + 标题 + 说明 + 操作按钮内容完全复用
 * [GlassAlertContent]，只把承载容器从旧版 [GlassDialog] 换成独立 V4 引擎 [GlassV4StandaloneDialog]。
 *
 * 与 [GlassAlert] 一样按「条件组合」使用：`if (open) GlassAlertV4(...)`，关闭时移除组合即播放收起动画。
 * [sourceBounds] 为空或 Rect.Zero（无触发按钮）时，动效起点与回收到屏幕中心。
 */
@Composable
fun GlassAlertV4(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    sourceBounds: Rect? = null,
    style: GlassV4DialogStyle = GlassV4DialogStyles.Large,
) {
    GlassV4StandaloneDialog(
        visible = true,
        sourceBounds = sourceBounds,
        onDismissRequest = onDismissRequest,
        maxWidth = style.maxWidth,
        maxHeightReduction = style.maxHeightReduction,
        verticalMargin = style.verticalMargin,
        contentPadding = style.contentPadding,
        panelCornerRadius = style.panelCornerRadius,
        anchorCornerRadius = style.anchorCornerRadius,
        adaptiveMotion = style.adaptiveMotion
    ) {
        GlassAlertContent(
            onDismissRequest = onDismissRequest,
            title = title,
            text = text,
            confirmButton = confirmButton,
            modifier = modifier,
            dismissButton = dismissButton,
        )
    }
}
