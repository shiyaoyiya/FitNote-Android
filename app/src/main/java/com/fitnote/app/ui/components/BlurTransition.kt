package com.fitnote.app.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer

/**
 * 模糊替换过渡（#80）：内容切换的瞬间整体先处于模糊态，随后在 220ms 内由模糊变清晰并交叉淡入淡出，
 * 观感是内容被「换掉」而不是硬切。仅 Android 12+ 且开启动效时启用真实模糊；否则退化为普通淡入 / 瞬切。
 * 只用于同屏 1–2 处静态文字 / 图标切换，不放在滚动列表里。
 */
@Composable
fun <T> BlurReplacement(
    target: T,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.CenterStart,
    blurRadiusPx: Float = 14f,
    content: @Composable (T) -> Unit,
) {
    val motion = LocalMotionEnabled.current
    val canBlur = motion && Build.VERSION.SDK_INT >= 31
    val blur = remember { Animatable(0f) }
    var lastTarget by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target != lastTarget) {
            lastTarget = target
            if (motion) {
                blur.snapTo(1f)
                blur.animateTo(0f, tween(220))
            } else {
                blur.snapTo(0f)
            }
        }
    }
    Box(
        modifier.graphicsLayer {
            if (canBlur) {
                val r = blur.value * blurRadiusPx
                renderEffect = if (r > 0.1f) BlurEffect(r, r, TileMode.Clamp) else null
            }
        },
        contentAlignment = contentAlignment,
    ) {
        AnimatedContent(
            targetState = target,
            transitionSpec = {
                if (motion) fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                else fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            },
            label = "blurReplacement",
        ) { value ->
            content(value)
        }
    }
}