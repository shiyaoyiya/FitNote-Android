package com.fitnote.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import com.fitnote.app.R

/**
 * 改版 V2「按钮变弹窗」的即用封装：圆形液态玻璃按钮点击后本体飞向屏幕中心并展开成弹窗，
 * 原位视觉留空；收起时弹窗缩回按钮原位再恢复按钮。
 *
 * 内部已处理：
 * - 圆形按钮的窗口坐标采集与点击瞬间现取，飞行起点与按钮严丝合缝；
 * - 按钮飞出去期间原位保留同尺寸透明点击区，展开中 / 收起途中再点原位都能打断并反转；
 * - 暗幕在按钮原位留洞、收起动画期间放行触摸；
 * - 弹窗落在屏幕正中央，宽度默认 320dp。
 *
 * 需要页面根布局挂载 [GlassBubbleDialogHost]（FitNoteRoot 已统一挂载）；没有宿主时会退回普通 [GlassDialog]。
 *
 * 用法：
 * ```
 * GlassBubbleDialogButton(
 *     title = "删除这条记录？",
 *     message = "删除后无法恢复，确定要继续吗？",
 *     iconRes = R.drawable.ic_delete,
 *     tint = MaterialTheme.colorScheme.error,
 *     onConfirm = { viewModel.delete() },
 *     onDismiss = { /* 已关闭 */ },
 *     morphSpeed = 1f, // 调试时传 1f..5f 可慢放
 * )
 * ```
 *
 * @param onConfirm 点击确认按钮时回调；回调后弹窗会自动播放收起动画。
 * @param onDismiss 弹窗关闭（取消 / 确认 / 点外部 / 返回）时回调。
 * @param morphSpeed 动画速度倍率，1 = 原速，>1 放慢（调试页慢放对照用）。
 */
@Composable
fun GlassBubbleDialogButton(
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    iconRes: Int = R.drawable.ic_delete,
    contentDescription: String = title,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 44.dp,
    tooltip: String? = contentDescription,
    cancelLabel: String = "取消",
    confirmLabel: String = "删除",
    confirmDestructive: Boolean = true,
    onConfirm: () -> Unit = {},
    onDismiss: () -> Unit = {},
    maxWidth: Dp = 320.dp,
    morphSpeed: Float = 1f,
) {
    var open by remember { mutableStateOf(false) }
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    val host = LocalGlassBubbleDialog.current
    // 按钮已经飞出去变成弹窗（含收起飞回途中）：原位视觉留空。
    val triggerHidden = open || (host?.isActive == true && !host.landed)

    Box(modifier) {
        if (triggerHidden) {
            // 原位保留同尺寸透明点击区：展开/收起动画途中再点原位也能像下拉菜单一样打断并重播/收起。
            Box(
                Modifier
                    .size(size)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        enabled = enabled,
                        onClickLabel = "切换弹窗",
                        onClick = { open = !open }
                    )
            )
        } else {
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
    }

    GlassBubbleDialog(
        visible = open,
        sourceBounds = anchorWindow,
        onDismissRequest = {
            open = false
            onDismiss()
        },
        title = title,
        message = message,
        iconRes = iconRes,
        cancelLabel = cancelLabel,
        confirmLabel = confirmLabel,
        confirmDestructive = confirmDestructive,
        onConfirm = onConfirm,
        maxWidth = maxWidth,
        morphSpeed = morphSpeed
    )
}

/**
 * 改版 V2「按钮变弹窗」的自定义内容版本：保留业务弹窗原有的任意布局，只把开合动效换成 V2。
 * 适合表单类 / 导入导出类等不是固定「图标 + 标题 + 取消/确认」的弹窗。
 *
 * @param content 弹窗内容；参数 `dismiss` 调用后会播放收起动画并关闭。
 */
@Composable
fun GlassBubbleDialogButton(
    iconRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 44.dp,
    tooltip: String? = contentDescription,
    maxWidth: Dp = 560.dp,
    morphSpeed: Float = 1f,
    verticalMargin: Dp = 24.dp,
    panelCornerRadius: Dp = 30.dp,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    val host = LocalGlassBubbleDialog.current
    val triggerHidden = open || (host?.isActive == true && !host.landed)
    val iconTint = contentColor ?: tint ?: MaterialTheme.colorScheme.onSurface

    Box(modifier) {
        if (triggerHidden) {
            Box(
                Modifier
                    .size(size)
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        enabled = enabled,
                        onClickLabel = "切换弹窗",
                        onClick = { open = !open }
                    )
            )
        } else {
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
    }

    GlassBubbleDialog(
        visible = open,
        sourceBounds = anchorWindow,
        onDismissRequest = { open = false },
        title = "",
        message = null,
        iconRes = iconRes,
        iconTint = iconTint,
        maxWidth = maxWidth,
        morphSpeed = morphSpeed,
        verticalMargin = verticalMargin,
        panelCornerRadius = panelCornerRadius,
        content = { content { open = false } }
    )
}