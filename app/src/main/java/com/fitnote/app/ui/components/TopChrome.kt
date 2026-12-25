package com.fitnote.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop

/**
 * 顶部悬浮玻璃栏的共享骨架。
 *
 * 关键点：状态栏内边距必须在测量之内（`statusBarsPadding()` 在 `onSizeChanged` 之前），
 * 否则记录下来的高度会少掉整个状态栏，页面内容就会顶到顶栏下面被遮住。
 */
@Stable
class TopChromeState internal constructor(initialHeightPx: Int = 0) {
    var heightPx by mutableIntStateOf(initialHeightPx)
        internal set
}

/**
 * 高度用 rememberSaveable 保存：底部标签切走时 NavHost 会销毁整页组合，普通 remember 会归零，
 * 切回来第一帧内容就会按 chromeHeight=0 从屏幕最顶端画出来、下一帧再跳回正确位置（闪一帧）。
 * 保存后切回来直接用上一次量到的真实高度；首次进入才用 [initialHeightPx] 估算值。
 */
@Composable
fun rememberTopChromeState(initialHeightPx: Int = 0): TopChromeState = rememberSaveable(
    saver = TopChromeStateSaver
) {
    TopChromeState(initialHeightPx)
}

private val TopChromeStateSaver = Saver<TopChromeState, Int>(
    save = { it.heightPx },
    restore = { TopChromeState(it) }
)

/** 顶栏实际占用高度（含状态栏）。用于给可滚动内容留出顶部空间。 */
@Composable
fun TopChromeState.chromeHeight(): Dp = with(LocalDensity.current) { heightPx.toDp() }

@Composable
fun TopChrome(
    state: TopChromeState,
    modifier: Modifier = Modifier,
    verticalArrangement: androidx.compose.foundation.layout.Arrangement.Vertical =
        androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            // onSizeChanged 必须包在 statusBarsPadding 外面，否则记录到的高度会少掉状态栏，
            // 页面内容就会顶到顶栏底部被遮住。
            .onSizeChanged { state.heightPx = it.height }
            .statusBarsPadding(),
        verticalArrangement = verticalArrangement,
        content = content
    )
}

/** 顶栏后方的渐变模糊层：从屏幕最顶端（含状态栏区域）开始，向下逐渐变清晰。 */
@Composable
fun TopChromeFade(
    state: TopChromeState,
    backdrop: Backdrop,
    tintIntensity: Float,
    modifier: Modifier = Modifier,
    extraHeight: Dp = 28.dp
) {
    val chromeHeight = state.chromeHeight()
    ProgressiveBlurFade(
        backdrop = backdrop,
        tint = MaterialTheme.colorScheme.background,
        tintIntensity = tintIntensity,
        fromTop = true,
        modifier = modifier.fillMaxWidth().height(chromeHeight + extraHeight)
    )
}

/** 圆形玻璃按钮，用一个字（如“今”）代替矢量图标。 */
@Composable
fun LiquidGlassGlyphButton(
    glyph: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .fitLiquidGlassSurface(
                shape = CircleShape,
                blurRadius = 4.dp,
                refractionHeight = 14.dp,
                refractionAmount = 22.dp,
                depthEffect = true,
                chromaticAberration = true,
                shadowRadius = 10.dp,
                shadowOffsetY = 2.dp
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Text(glyph, color = contentColor, fontWeight = FontWeight.Bold, fontSize = 16.sp)
    }
}
