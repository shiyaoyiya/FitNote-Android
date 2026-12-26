package com.fitnote.app.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.min

/**
 * G2 连续圆角（#66）：直边 → 拉长的贝塞尔过渡 → 圆角，圆角区沿直边延伸约 1.25×半径，
 * 过渡比普通圆弧更顺滑。按值比较，尺寸不变时 Outline 缓存复用。
 * 嵌套在同形状内时建议用 [concentricG2] 做「外圆角 − 内边距」的同心换算。
 */
@Immutable
class G2RoundedCornerShape(val cornerRadius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
        val half = min(w, h) / 2f
        val r = with(density) { cornerRadius.toPx() }.coerceIn(0f, half)
        if (r <= 0.01f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
        // 连续圆角沿边延伸略大于半径，曲线从更早的位置开始过渡。
        val e = min(r * 1.25f, half)
        val c = e * 0.5523f
        val path = Path().apply {
            moveTo(e, 0f)
            lineTo(w - e, 0f)
            cubicTo(w - e + c, 0f, w, e - c, w, e)
            lineTo(w, h - e)
            cubicTo(w, h - e + c, w - e + c, h, w - e, h)
            lineTo(e, h)
            cubicTo(e - c, h, 0f, h - e + c, 0f, h - e)
            lineTo(0f, e)
            cubicTo(0f, e - c, e - c, 0f, e, 0f)
            close()
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is G2RoundedCornerShape && other.cornerRadius == cornerRadius

    override fun hashCode(): Int = cornerRadius.hashCode()
}

/** 同心圆角换算：外圆角减去内边距，不小于 0（嵌套在同形状内使用）。 */
fun concentricG2(outerRadius: Dp, inset: Dp): Dp {
    val r = outerRadius - inset
    return if (r.value < 0f) outerRadius else r
}