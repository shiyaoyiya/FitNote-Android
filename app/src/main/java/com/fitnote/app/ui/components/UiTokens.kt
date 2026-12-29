package com.fitnote.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * UI 视觉层级定稿（2026-12-29 审核通过）共用的中性色 token：
 * - 主文字：onSurface；次文字：浅色 #63666C / 深色 #A7B0BD；辅助文字：浅色 #92959B / 深色 #808896；
 * - 中性底：浅色 #F1F2F6 / 深色 #2A2A2C（用于输入框、气泡、次要按钮、小徽标底）。
 * 蓝色（primary）只留给主行动与当前选中态。
 */
@Composable
internal fun fitUiDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
internal fun fitSoftFill(): Color = if (fitUiDark()) Color(0xFF333337) else Color(0xFFF1F2F6)

@Composable
internal fun fitInkSecondary(): Color = if (fitUiDark()) Color(0xFF95959B) else Color(0xFF63666C)

@Composable
internal fun fitInkTertiary(): Color = if (fitUiDark()) Color(0xFF95959B) else Color(0xFF92959B)
