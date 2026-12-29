package com.fitnote.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 改版 V1「按钮吐出液滴」弹窗的即用封装：圆形液态玻璃按钮 + 点击后朝屏幕中心吐出液滴并展开成弹窗。
 *
 * 内部已处理：
 * - 圆形按钮的窗口坐标采集与点击瞬间现取，液滴永远从按钮朝向屏幕中心的那一侧吐出；
 * - 打开 / 关闭状态与高频点击打断（展开中、收起途中再点原位都会反转或重播）；
 * - 暗幕在按钮原位留洞、收起动画期间放行触摸，所以不会挡住下一次点击；
 * - 弹窗落在屏幕正中央，宽度默认 320dp。
 *
 * 需要页面根布局挂载 [GlassMorphDialogHost]（FitNoteRoot 已统一挂载）；没有宿主时会退回普通 [GlassDialog]。
 *
 * 用法：
 * ```
 * GlassMorphDialogButton(
 *     iconRes = R.drawable.ic_delete,
 *     contentDescription = "删除记录",
 *     tint = MaterialTheme.colorScheme.error,
 *     morphSpeed = 1f, // 调试时传 1f..5f 可慢放
 * ) { dismiss ->
 *     LabDialogContent(onClose = dismiss)
 * }
 * ```
 *
 * @param content 弹窗内容；参数 `dismiss` 调用后会播放收起动画并关闭弹窗。
 * @param morphSpeed 动画速度倍率，1 = 原速，>1 放慢（调试页慢放对照用）。
 */
@Composable
fun GlassMorphDialogButton(
    iconRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 44.dp,
    tooltip: String? = contentDescription,
    maxWidth: Dp = 320.dp,
    morphSpeed: Float = 1f,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }

    Box(modifier) {
        LiquidGlassIconButton(
            iconRes = iconRes,
            contentDescription = contentDescription,
            onClick = { open = !open },
            onCircleBoundsChanged = { anchorWindow = it },
            enabled = enabled,
            tint = tint,
            contentColor = contentColor,
            size = size,
            tooltip = tooltip
        )
    }

    GlassMorphDialog(
        visible = open,
        sourceBounds = anchorWindow,
        onDismissRequest = { open = false },
        maxWidth = maxWidth,
        morphSpeed = morphSpeed
    ) {
        content { open = false }
    }
}