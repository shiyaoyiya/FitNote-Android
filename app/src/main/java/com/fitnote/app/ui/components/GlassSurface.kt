package com.fitnote.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens

@Composable
fun GlassSurface(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(30.dp),
    tint: Color = Color.Transparent,
    useBackdrop: Boolean = true,
    fallbackTint: Color = tint,
    content: @Composable BoxScope.() -> Unit
) {
    val describedModifier = modifier.semantics {
        stateDescription = if (useBackdrop) "液态玻璃已启用" else "实体表面降级"
    }
    if (!useBackdrop) {
        Box(describedModifier.background(fallbackTint, shape), content = content)
        return
    }
    Box(
        modifier = describedModifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                blur(20.dp.toPx())
                lens(
                    refractionHeight = 16.dp.toPx(),
                    refractionAmount = 28.dp.toPx()
                )
            },
            onDrawSurface = { drawRect(tint) }
        ),
        content = content
    )
}
