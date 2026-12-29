package com.fitnote.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.Recomposer

/**
 * 给内部 Compose 子树装一个自定义的 [MotionDurationScale]，让 Mochi 等第三方组件也跟随调试页的「慢放」倍率。
 * 做法是用独立的 [Recomposer] 承载一个 ComposeView：Compose 的 Animatable / tween / 弹簧都会从协程上下文读取
 * MotionDurationScale，scaleFactor = slowFactor 就等价于动画时长乘以 slowFactor。
 */
@Composable
fun MotionDurationScaleHost(
    slowFactor: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val factor = slowFactor.coerceIn(0.25f, 8f)
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val shapes = MaterialTheme.shapes
    val latestContent by rememberUpdatedState(content)
    val latestColors by rememberUpdatedState(colors)
    val latestTypography by rememberUpdatedState(typography)
    val latestShapes by rememberUpdatedState(shapes)
    val scaleElement = remember { ScaleElement() }
    SideEffect { scaleElement.scaleFactor = factor }
    val recomposer = remember {
        @Suppress("DEPRECATION")
        Recomposer(AndroidUiDispatcher.CurrentThread + scaleElement)
    }
    LaunchedEffect(recomposer) { recomposer.runRecomposeAndApplyChanges() }
    DisposableEffect(recomposer) {
        onDispose { recomposer.cancel() }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            ComposeView(context).apply {
                setParentCompositionContext(recomposer)
                setContent {
                    MaterialTheme(
                        colorScheme = latestColors,
                        typography = latestTypography,
                        shapes = latestShapes
                    ) {
                        latestContent()
                    }
                }
            }
        }
    )
}

private class ScaleElement : MotionDurationScale {
    override var scaleFactor: Float = 1f
}
