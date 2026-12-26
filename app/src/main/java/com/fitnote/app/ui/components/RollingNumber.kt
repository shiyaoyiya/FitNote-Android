package com.fitnote.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign

/**
 * 可复用的滚动数字文本（#64 / #79）：输入数字文本逐位上下滚筒滚动。
 * - 新值比旧值大：旧数字向上滚出、新数字从下方滚入；变小则反向；
 * - 位数变化（进位）时整段一起滚动衔接；
 * - 系统减弱动态（[LocalMotionEnabled]=false）时直接换数字、不滚动。
 */
@Composable
fun RollingNumberText(
    value: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) {
    val motionEnabled = LocalMotionEnabled.current
    if (!motionEnabled) {
        Text(
            text = value,
            style = style,
            color = color,
            fontWeight = fontWeight,
            textAlign = textAlign,
            modifier = modifier,
        )
        return
    }
    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                val targetNum = targetState.filter { it.isDigit() || it == '-' }.toLongOrNull() ?: 0L
                val initialNum = initialState.filter { it.isDigit() || it == '-' }.toLongOrNull() ?: 0L
                val increasing = targetNum >= initialNum
                val enter = slideInVertically(tween(220)) { h -> if (increasing) h else -h } + fadeIn(tween(160))
                val exit = slideOutVertically(tween(200)) { h -> if (increasing) -h else h } + fadeOut(tween(140))
                enter togetherWith exit
            },
            label = "rollingNumber",
        ) { text ->
            Text(
                text = text,
                style = style,
                color = color,
                fontWeight = fontWeight,
                textAlign = textAlign,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
