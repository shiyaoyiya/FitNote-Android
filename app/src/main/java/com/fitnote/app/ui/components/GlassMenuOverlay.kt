package com.fitnote.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 自写下拉菜单（MochiDropdown 动效 + FitNote 液态玻璃折射/模糊）。
 *
 * 关键约束：kyant backdrop 只能采样同一窗口里、被 `layerBackdrop` 录制的那层页面，
 * 所以菜单不能再放在 `Popup`（独立窗口）里，而是由 [GlassMenuOverlayHost] 在主窗口内、
 * 页面层之上的兄弟层绘制（和 [GlassDialogHost] / [GlassSheetHost] 同一套思路）。
 *
 * 动效照 Mochi 玻璃菜单（Ios27Menu）：按下按钮 → 菜单从按钮矩形长成面板（容器变换，弹簧带回弹），
 * 内容比外框稍晚淡入；按住不松可以直接滑到选项上选中，松手缩回；轻点按钮则保持展开，
 * 再点选项 / 点外面 / 返回键收起。
 */
@Immutable
data class GlassMenuItem(
    val label: String,
    val testTag: String? = null,
    val selected: Boolean = false,
    val destructive: Boolean = false,
    /** 在这一项上方画分隔线（第一项无效）。 */
    val divider: Boolean = false,
    val iconRes: Int? = null,
    val clickable: Boolean = true,
)

@Stable
class GlassMenuOverlayState {
    internal class Entry(val token: Any) {
        var anchorWindow by mutableStateOf(Rect.Zero)
        /** 触发胶囊范围的容差（px）：落在胶囊范围（含容差）内的手指位置不参与高亮选择。 */
        var anchorSlopPx by mutableFloatStateOf(0f)
        var widthPx by mutableFloatStateOf(0f)
        var maxHeightPx by mutableFloatStateOf(0f)
        var menuTestTag by mutableStateOf<String?>(null)
        /** 变形动画速度倍率：1 = 原速，>1 放慢（组件调试页用来慢速观察液态开合）。 */
        var morphSpeed by mutableFloatStateOf(1f)
        /** 浅色内收高光预览覆写（「浅色高光」调试页对比用；null 跟随后续 CompositionLocal）。 */
        var lightPreview by mutableStateOf<Boolean?>(null)
        var items by mutableStateOf<List<GlassMenuItem>>(emptyList())
        var onItemClick by mutableStateOf<(Int) -> Unit>({})
        var onDismissRequest by mutableStateOf<() -> Unit>({})
        var footer by mutableStateOf<(@Composable (dismiss: () -> Unit) -> Unit)?>(null)
        var highlightedIndex by mutableIntStateOf(-1)
        internal var itemRects: Array<Rect?> = emptyArray()

        internal fun ensureItemRects(n: Int) {
            if (itemRects.size != n) {
                val next = arrayOfNulls<Rect>(n)
                for (i in 0 until min(n, itemRects.size)) next[i] = itemRects[i]
                itemRects = next
            }
        }
    }

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var visible by mutableStateOf(false)
        private set

    fun show(
        token: Any,
        anchorWindow: Rect,
        widthPx: Float,
        maxHeightPx: Float,
        menuTestTag: String?,
        items: List<GlassMenuItem>,
        onItemClick: (Int) -> Unit,
        onDismissRequest: () -> Unit,
        footer: (@Composable (dismiss: () -> Unit) -> Unit)?,
        morphSpeed: Float = 1f,
        anchorSlopPx: Float = 0f,
        lightPreview: Boolean? = null,
    ) {
        val e = entry?.takeIf { it.token === token } ?: Entry(token)
        e.lightPreview = lightPreview
        e.anchorWindow = anchorWindow
        e.anchorSlopPx = anchorSlopPx
        e.widthPx = widthPx
        e.maxHeightPx = maxHeightPx
        e.menuTestTag = menuTestTag
        e.morphSpeed = morphSpeed.coerceIn(0.5f, 6f)
        e.items = items
        e.ensureItemRects(items.size)
        e.onItemClick = onItemClick
        e.onDismissRequest = onDismissRequest
        e.footer = footer
        if (entry !== e) entry = e
        if (!visible) e.highlightedIndex = -1
        visible = true
    }

    fun hide(token: Any? = null) {
        val cur = entry ?: return
        if (token == null || cur.token === token) {
            visible = false
            cur.highlightedIndex = -1
        }
    }

    /** 退场动画播完后由宿主调用，真正丢弃最后一份菜单内容。 */
    internal fun clear(token: Any?) {
        val cur = entry ?: return
        if (!visible && (token == null || cur.token === token)) {
            entry = null
        }
    }

    /** 按住滑选：手指（窗口坐标）落在哪一项上就高亮哪一项；返回 true 表示高亮换到了一项可选项上（需要震一下）。 */
    internal fun updateFinger(windowPos: Offset): Boolean {
        val e = entry ?: return false
        if (!visible) return false
        // 手指还停在触发胶囊上时不参与任何高亮：菜单行在展开/收起动画里会被 graphicsLayer
        // 平移到胶囊附近，而 boundsInWindow 跟着这层变形走（itemRects 记的就是变形后的位置），
        // 按按钮时的手指轻微抖动就会“命中”恰好盖在胶囊上的那一行（通常是第 3 项「背」），
        // 松手就误选。胶囊范围内（含容差）的点一律清掉高亮。
        val slop = e.anchorSlopPx
        val a = e.anchorWindow
        if (windowPos.x >= a.left - slop && windowPos.x <= a.right + slop &&
            windowPos.y >= a.top - slop && windowPos.y <= a.bottom + slop
        ) {
            e.highlightedIndex = -1
            return false
        }
        var idx = -1
        for (i in e.items.indices) {
            val r = e.itemRects.getOrNull(i) ?: continue
            if (r.contains(windowPos)) {
                if (e.items[i].clickable) idx = i
                break
            }
        }
        val changed = e.highlightedIndex != idx
        if (changed) e.highlightedIndex = idx
        return changed && idx >= 0
    }

    /** 松手：手指停在高亮项上就选中它并收起，返回选中的序号（-1 = 没选中任何项）。 */
    internal fun releaseFinger(): Int {
        val e = entry ?: return -1
        val idx = e.highlightedIndex
        e.highlightedIndex = -1
        if (visible && idx >= 0 && idx < e.items.size && e.items[idx].clickable) {
            e.onItemClick(idx)
            hide(e.token)
            e.onDismissRequest()
            return idx
        }
        return -1
    }

    internal fun dismissFromHost() {
        val e = entry ?: return
        hide(e.token)
        e.onDismissRequest()
    }
}

@Composable
fun rememberGlassMenuOverlayState(): GlassMenuOverlayState = remember { GlassMenuOverlayState() }

val LocalGlassMenuOverlay = compositionLocalOf<GlassMenuOverlayState?> { null }

/**
 * 主窗口内的液态玻璃下拉菜单宿主：挂在页面 `layerBackdrop` 之外的兄弟层（和 GlassDialogHost 同级），
 * 这样 `drawBackdrop` 采样的就是它底下的真实页面内容（模糊 + 折射 + 高光）。
 */
@Composable
fun GlassMenuOverlayHost(state: GlassMenuOverlayState, modifier: Modifier = Modifier) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val backdrop = LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback

    // 开合弹簧照 Mochi 分离式菜单：展开 0.754 / 400，收起 0.8 / 165（收得慢一点、软一点，像水滴被吸回）。
    // morphSpeed > 1 时按平方缩小刚度，形状轨迹不变、整体放慢，调试页用来看清液态过程。
    val morphSpeed = entry.morphSpeed.coerceIn(0.5f, 6f)
    // 调试页慢放时再额外放慢一档（只影响 slow>1 的调试对照），保证 ×5 时能看清「先鼓出小泡泡、脱离后再摊开」。
    val effectiveSpeed = if (morphSpeed > 1f) morphSpeed * 1.35f else morphSpeed
    val springScale = effectiveSpeed * effectiveSpeed
    // 展开比原先再放慢一档（用户反馈展开太快、想再长一点）：只拉长展开弹簧，收起保持原来的节奏。
    // 刚度按放慢倍率平方缩小 → 弹簧轨迹形状不变、时间整体等比拉长。
    val openScale = springScale * 1.6f * 1.6f
    val openSpec = remember(morphSpeed) {
        spring(dampingRatio = 0.754f, stiffness = 400f / openScale, visibilityThreshold = 0.0005f)
    }
    val closeSpec = remember(morphSpeed) {
        spring(dampingRatio = 0.8f, stiffness = 165f / springScale, visibilityThreshold = 0.0005f)
    }

    val progress = remember(entry.token) { Animatable(0f) }
    LaunchedEffect(visible, motion, entry.token) {
        if (!motion) {
            progress.snapTo(if (visible) 1f else 0f)
            if (!visible) state.clear(entry.token)
        } else if (visible) {
            progress.animateTo(1f, openSpec)
        } else {
            progress.animateTo(0f, closeSpec)
            state.clear(entry.token)
        }
    }

    // 只有真正展开态才拦截返回键：收起动画播放期间（visible=false）返回键要正常给页面用。
    BackHandler(enabled = visible) { state.dismissFromHost() }

    // 宿主在窗口里的原点（把触发按钮的窗口坐标换算到宿主本地坐标）。
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val posRef = remember(entry.token) { arrayOfNulls<Offset>(1) }
    val marginPx = with(density) { 12.dp.toPx() }
    val gapPx = with(density) { 12.dp.toPx() }
    val corner = 20.dp
    val maxMenuHeight = with(density) { 292.dp.toPx() }

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { hostOrigin = it.positionInWindow() }
    ) {
        // 点菜单外面收起（透明，不加暗幕，Mochi 菜单同款）。
        // 两个关键点：
        // 1) 只在展开态铺遮罩——收起动画期间页面要能立刻继续点/滚，不能把点击吞掉；
        // 2) 遮罩在触发胶囊的位置留一个洞——点触发胶囊本身仍然直达页面里的触发器，
        //    这样「展开时再点胶囊 → 收起」「收起途中再点 → 立刻重新展开」都能像原版一样频繁开关。
        if (visible) {
            val holeSlop = with(density) { 2.dp.toPx() }
            OutsideTapScrim(
                anchorLocal = Rect(
                    entry.anchorWindow.left - hostOrigin.x - holeSlop,
                    entry.anchorWindow.top - hostOrigin.y - holeSlop,
                    entry.anchorWindow.right - hostOrigin.x + holeSlop,
                    entry.anchorWindow.bottom - hostOrigin.y + holeSlop
                ),
                onClick = { state.dismissFromHost() }
            )
        }

        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val viewportW = constraints.maxWidth.toFloat()
            val viewportH = constraints.maxHeight.toFloat()
            val anchorLocal = Rect(
                entry.anchorWindow.left - hostOrigin.x,
                entry.anchorWindow.top - hostOrigin.y,
                entry.anchorWindow.right - hostOrigin.x,
                entry.anchorWindow.bottom - hostOrigin.y
            )
            val panelW = maxOf(anchorLocal.width, entry.widthPx)
                .coerceAtMost(viewportW - marginPx * 2f)
                .coerceAtLeast(60.dp.toPx())
            val maxH = min(
                if (entry.maxHeightPx > 0f) entry.maxHeightPx else maxMenuHeight,
                viewportH - marginPx * 2f
            ).coerceAtLeast(72.dp.toPx())

            val placeable = subcompose("glass-menu", {
                GlassMenuPanel(
                    entry = entry,
                    anchorLocal = anchorLocal,
                    panelPosRef = posRef,
                    progress = { progress.value },
                    interactive = visible,
                    useGlass = useGlass,
                    backdrop = backdrop,
                    dark = dark,
                    maxHeight = with(density) { maxH.toDp() },
                    corner = corner,
                    viewportW = viewportW,
                    viewportH = viewportH,
                    marginPx = marginPx,
                    gapPx = gapPx,
                    onDismiss = { state.dismissFromHost() }
                )
            }).first().measure(
                Constraints(
                    minWidth = panelW.toInt().coerceAtLeast(1),
                    maxWidth = panelW.toInt().coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = maxH.toInt().coerceAtLeast(1)
                )
            )

            val pos = menuPanelPosition(
                anchorLocal = anchorLocal,
                panelW = panelW,
                panelH = placeable.height.toFloat(),
                viewportW = viewportW,
                viewportH = viewportH,
                marginPx = marginPx,
                gapPx = gapPx
            )
            posRef[0] = pos

            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(pos.x.roundToInt(), pos.y.roundToInt())
            }
        }
    }
}

/**
 * 点菜单外面收起的透明遮罩：由触发胶囊四周的四块组成，胶囊那块留空不铺，
 * 这样触摸能穿过洞直接落到下面页面里的触发胶囊上（展开时点胶囊由触发器自己收起 / 重新展开）。
 */
@Composable
internal fun OutsideTapScrim(anchorLocal: Rect, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Layout(
        modifier = Modifier.fillMaxSize(),
        content = {
            repeat(4) {
                Box(
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClickLabel = "关闭菜单",
                        onClick = onClick
                    )
                )
            }
        }
    ) { measurables, constraints ->
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val l = anchorLocal.left.roundToInt().coerceIn(0, w)
        val t = anchorLocal.top.roundToInt().coerceIn(0, h)
        val r = anchorLocal.right.roundToInt().coerceIn(l, w)
        val b = anchorLocal.bottom.roundToInt().coerceIn(t, h)
        val top = measurables[0].measure(Constraints.fixed(w, t.coerceAtLeast(0)))
        val bottom = measurables[1].measure(Constraints.fixed(w, (h - b).coerceAtLeast(0)))
        val left = measurables[2].measure(Constraints.fixed(l.coerceAtLeast(0), (b - t).coerceAtLeast(0)))
        val right = measurables[3].measure(
            Constraints.fixed((w - r).coerceAtLeast(0), (b - t).coerceAtLeast(0))
        )
        layout(w, h) {
            top.placeRelative(0, 0)
            bottom.placeRelative(0, b)
            left.placeRelative(0, t)
            right.placeRelative(r, t)
        }
    }
}

/**
 * 面板变形矩形（宿主本地坐标，px）。
 */
private class MorphRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val radiusPx: Float
)

private const val PLATTER_IN_CONTROL = 0.41f
private const val CORNERS_REACH_PER_WIDTH = 0.48f

/** 圆角进度：展开后段再收成面板圆角（前段保持胶囊），收起时同步放回胶囊。 */
private fun menuCornerProgress(p: Float): Float = menuSmoothstep(0.42f, 0.98f, p)

/**
 * 面板「长出来 / 融回胶囊」的小种子（照 Mochi anchorEdgeSeed 分离式开合）：
 * 不是拿整个触发胶囊当水滴，而是在胶囊朝向面板的那条边里、靠面板中心线放一颗 36dp 的小方种，
 * 展开时从这颗小种子「滴」出来长成面板，收起时缩回这颗种子被胶囊吸回去。
 */
private fun glassMenuSeed(anchor: Rect, panel: Rect, seedSizePx: Float): Rect {
    val s = min(seedSizePx, min(anchor.width, anchor.height)).coerceAtLeast(1f)
    val half = s * 0.5f
    val cx = panel.center.x.coerceIn(anchor.left + half, max(anchor.left + half, anchor.right - half))
    val cy = if (panel.center.y >= anchor.center.y) {
        (anchor.bottom - half).coerceAtLeast(anchor.center.y)
    } else {
        (anchor.top + half).coerceAtMost(anchor.center.y)
    }
    return Rect(cx - half, cy - half, cx + half, cy + half)
}

/**
 * 面板「长出来 / 融回胶囊」的几何（照 Mochi detachedMorphFrame）：
 * - 尺寸：宽从 PlatterInControl × 小种子（约 14dp 的一小滴）按弹簧长到面板宽；高从面板宽 × 缩放长到面板高；
 * - 位置：中心从种子中心（胶囊边缘里）一路滑到面板中心，中途带一点向下沉的液滴冲量；
 * - 圆角：展开先保持胶囊形，后段再收成面板圆角；收起同步放回胶囊。
 * 弹簧可带少量过冲，所以这里允许 progress 略大于 1，形成落定时的轻微回弹。
 */
private fun glassMenuMorphRect(
    anchor: Rect,
    seed: Rect,
    panel: Rect,
    panelCornerPx: Float,
    progress: Float,
    cornerProgress: Float,
    density: Float
): MorphRect {
    val raw = progress.coerceAtLeast(0f)
    val settleT = raw.coerceIn(0f, 1f)
    // 两段式（对齐 Mochi 原版「按钮先射出一颗泡泡，脱离之后再展开成菜单」）：
    //   阶段 1（0 → 0.42）：胶囊边缘先鼓出一颗小圆泡并滑出胶囊，脱离后再开始摊开；
    //   阶段 2（0.42 → 1）：脱离后的小泡泡一边移向菜单落点，一边摊开成圆角矩形面板；raw 略大于 1 时轻微过冲回弹。
    val detachEnd = 0.42f
    val detach = menuSmoothstep(0f, detachEnd, settleT)
    val expandRaw = if (raw <= detachEnd) 0f else ((raw - detachEnd) / (1f - detachEnd)).coerceAtLeast(0f)
    val ex = expandRaw
    val moveT = ex.coerceIn(0f, 1f)
    val cardW = panel.width.coerceAtLeast(1f)
    val cardH = panel.height.coerceAtLeast(1f)
    val seedMin = min(seed.width, seed.height).coerceAtLeast(1f)
    // 小泡泡沿「按钮 → 面板」方向滑出胶囊一小段距离（约 42dp），此时它已经脱离菜单、独立悬在外头。
    val dxDir = panel.center.x - seed.center.x
    val dyDir = panel.center.y - seed.center.y
    val dist = sqrt(dxDir * dxDir + dyDir * dyDir).coerceAtLeast(1f)
    val detachTravel = min(42f * density, dist * 0.36f)
    val detachedCx = seed.center.x + dxDir / dist * detachTravel * detach
    val detachedCy = seed.center.y + dyDir / dist * detachTravel * detach
    // 阶段 1 只在按钮边缘长成一颗近圆小液滴（略纵向拉长像水滴），不提前扯成大片。
    val bubbleW = lerp(seedMin * 0.42f, seedMin * 0.96f, detach)
    val bubbleH = bubbleW * lerp(1f, 1.08f, detach)
    val width = lerp(bubbleW, cardW, ex).coerceAtLeast(1f)
    val height = lerp(bubbleH, cardH, ex).coerceAtLeast(1f)
    val cx = lerp(detachedCx, panel.center.x, moveT)
    // 移向菜单落点时带一点液滴下沉/抬升的柔性冲量，首尾为 0，连续不跳变。
    val travelDir = if (panel.center.y >= seed.center.y) 1f else -1f
    val dip = travelDir * min(6f * density, abs(panel.center.y - seed.center.y) * 0.08f) *
        sin(PI.toFloat() * moveT)
    val cy = lerp(detachedCy, panel.center.y, moveT) + dip
    // 脱离阶段保持圆形泡，展开后段才收成面板圆角。
    val corners = panelCornerPx + cardW * CORNERS_REACH_PER_WIDTH * (1f - cornerProgress.coerceIn(0f, 1f))
    val finalRadius = min(cardH / 2f, corners)
    val bubbleRadius = min(bubbleW, bubbleH) / 2f
    val radius = lerp(bubbleRadius, finalRadius, cornerProgress.coerceIn(0f, 1f))
        .coerceIn(0f, min(width, height) / 2f)
    return MorphRect(cx - width / 2f, cy - height / 2f, width, height, radius)
}

/** 面板最终落点：优先在触发按钮下方，放不下就翻到上方；横向夹在宿主边距内。 */
private fun menuPanelPosition(
    anchorLocal: Rect,
    panelW: Float,
    panelH: Float,
    viewportW: Float,
    viewportH: Float,
    marginPx: Float,
    gapPx: Float
): Offset {
    val x = anchorLocal.left.coerceIn(marginPx, (viewportW - panelW - marginPx).coerceAtLeast(marginPx))
    val below = anchorLocal.bottom + gapPx
    val maxY = viewportH - panelH - marginPx
    val y = if (below <= maxY) {
        below
    } else {
        (anchorLocal.top - gapPx - panelH).coerceIn(marginPx, maxY.coerceAtLeast(marginPx))
    }
    return Offset(x, y)
}

@Composable
private fun GlassMenuPanel(
    entry: GlassMenuOverlayState.Entry,
    anchorLocal: Rect,
    panelPosRef: Array<Offset?>,
    progress: () -> Float,
    interactive: Boolean,
    useGlass: Boolean,
    backdrop: Backdrop?,
    dark: Boolean,
    maxHeight: Dp,
    corner: Dp,
    viewportW: Float,
    viewportH: Float,
    marginPx: Float,
    gapPx: Float,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val haptics = rememberFitHaptics()
    val visual = LocalVisualEffects.current
    // 触摸只在「展开态 + 面板已经基本落定」时才挂到面板上：
    // 液态变形期间内容层会被 graphicsLayer 平移/缩放到触发胶囊上方，虽然视觉上还在路上，
    // 但它里面的 verticalScroll / clickable 会跟着变换后的坐标参与命中测试、把胶囊位置的点击吞掉，
    // 导致收起动画途中再点胶囊无法重新展开、展开途中点胶囊也无法立刻收起。落定后内容层回到最终面板位置，
    // 这时才把滚动与行点击接上（收起时 interactive=false，立刻松开所有触摸，点击直接落回页面）。
    val hitReady by remember(entry.token) { androidx.compose.runtime.derivedStateOf { progress() >= 0.9f } }
    val touchEnabled = interactive && hitReady
    val staticGlass = LocalStaticGlassStyle.current

    // 玻璃的圆角跟随变形矩形（胶囊 ↔ 面板圆角）；形状始终用 RoundedCornerShape，满足 kyant lens 的限制。
    val panelCornerPx = with(density) { corner.toPx() }
    val seedSizePx = with(density) { 36.dp.toPx() }
    val geomRef = remember(entry.token) { FloatArray(4) } // 面板落点 x / y / w / h（px）
    fun currentMorph(p: Float): MorphRect {
        val g = geomRef
        val panel = Rect(g[0], g[1], g[0] + g[2], g[1] + g[3])
        return glassMenuMorphRect(
            anchor = anchorLocal,
            seed = glassMenuSeed(anchorLocal, panel, seedSizePx),
            panel = panel,
            panelCornerPx = panelCornerPx,
            progress = p,
            cornerProgress = menuCornerProgress(p),
            density = density.density
        )
    }
    fun cornerFor(p: Float): Dp = with(density) { currentMorph(p).radiusPx.toDp() }

    // 液态融合玻璃（kyant drawPlainBackdrop + AGSL）：把「触发胶囊」和「长出来的面板」用 smooth-min 融成一块，
    // 中间带液体颈；真实触发胶囊一直画在页面层，所以着色器把胶囊内部挖空、只画从它边缘流出来的部分。
    val shaderSupported = remember { isRuntimeShaderSupported() }
    val previewLight = !dark && (entry.lightPreview ?: LocalFitLightEdgeHighlightPreview.current)
    // 浅色高光预览走回退绘制的 drawBackdrop + fitGlassEdgeHighlight（可按面板真实轮廓画内收高光），不走着色器 rim。
    val liquid = useGlass && backdrop != null && shaderSupported && !staticGlass && !visual.useOpaqueFallback && !previewLight
    val liquidGeom = remember(entry.token) { FloatArray(11) }
    // 液态面板的最终圆角轮廓（相对玻璃画布）：给深色面板补和弹窗同款的圆角内收高光。
    val panelEdgeGeom = remember(entry.token) { FloatArray(5) }
    val padPx = with(density) { 30.dp.toPx() }
    val rimWidthPx = with(density) { 2.2.dp.toPx() }
    // 挖空真实触发胶囊时多让出一点边距，避免着色器的外沿高光贴着胶囊外侧画出一圈淡边框残影。
    val holeMarginPx = with(density) { 1.5.dp.toPx() }
    val rimStrength = if (dark) 0.10f else 0.55f
    val tintColor = if (dark) FitDarkPalette.MenuPanel else Color.White
    val tintAlpha = if (dark) FitDarkPalette.MenuPanelAlpha else 0.55f
    val liquidShadowAlpha = if (dark) 0.40f else 0.16f
    val shadowSpreadPx = with(density) { 18.dp.toPx() }
    val shadowOffsetYPx = with(density) { 6.dp.toPx() }
    val blendMaxPx = with(density) { 28.dp.toPx() }
    // kyant 的 drawPlainBackdrop 会把绘制层按 blur 半径向外扩一圈（padding），AGSL 收到的 coord 原点在扩出来的
    // 图层左上角，比控件自身坐标多出一个 padding 偏移；不扣掉的话整块液态玻璃会整体向左上偏约一个 blur 半径
    // （4dp），面板看起来就和触发胶囊对不齐。把偏移作为 uniform 传进着色器，几何计算前先减掉。
    val glassBlurPx = with(density) { 4.dp.toPx() }
    val liquidSurface: Modifier = if (liquid && backdrop != null) {
        Modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                vibrancy()
                blur(glassBlurPx)
                runtimeShaderEffect(
                    key = "FitNoteGlassMenuLiquid",
                    shaderString = GLASS_MENU_LIQUID_SHADER,
                    uniformShaderName = "content"
                ) {
                    // 读一下 progress：弹簧每帧推进时 kyant 会重新应用 uniform。
                    progress()
                    val g = liquidGeom
                    setFloatUniform("boxSize", size.width, size.height)
                    setFloatUniform("coordOffset", glassBlurPx, glassBlurPx)
                    setFloatUniform("aCenter", g[0], g[1])
                    setFloatUniform("aHalf", g[2], g[3])
                    setFloatUniform("aRadius", g[4])
                    setFloatUniform("bCenter", g[5], g[6])
                    setFloatUniform("bHalf", g[7], g[8])
                    setFloatUniform("bRadius", g[9])
                    setFloatUniform("fuse", g[10])
                    // 下拉菜单触发胶囊始终参与融合并保持挖空；V1 弹窗脱离后会把该权重降到 0，只保留 B 面板。
                    setFloatUniform("anchorWeight", 1f)
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintAlpha", tintAlpha)
                    setFloatUniform("rimWidth", rimWidthPx)
                    setFloatUniform("holeMargin", holeMarginPx)
                    setFloatUniform("rimStrength", rimStrength)
                    setFloatUniform("shadowAlpha", liquidShadowAlpha)
                    setFloatUniform("shadowOffset", 0f, shadowOffsetYPx)
                    setFloatUniform("shadowSpread", shadowSpreadPx)
                    setFloatUniform("vAlpha", 1f)
                    setFloatUniform("t1Center", 0f, 0f)
                    setFloatUniform("t1Half", 0f, 0f)
                    setFloatUniform("t1Radius", 0f)
                    setFloatUniform("t2Center", 0f, 0f)
                    setFloatUniform("t2Half", 0f, 0f)
                    setFloatUniform("t2Radius", 0f)
                    setFloatUniform("trailWeight", 0f)
                    setFloatUniform("trailSoft", 0f)
                    setFloatUniform("trailOpacity", 0f)
                }
            }
        )
    } else Modifier

    // 没有着色器 / 静态玻璃 / 不透明降级时的回退表面。
    val fallbackSurface: Modifier = when {
        useGlass && backdrop != null -> Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RoundedCornerShape(cornerFor(progress())) },
            effects = {
                vibrancy()
                blur(4.dp.toPx())
                lens(
                    refractionHeight = 14.dp.toPx(),
                    refractionAmount = 26.dp.toPx(),
                    depthEffect = true
                )
            },
            highlight = { if (dark || previewLight) null else Highlight.Default },
            shadow = {
                Shadow(
                    radius = 20.dp,
                    offset = DpOffset(0.dp, 6.dp),
                    color = if (previewLight) Color(0xFF34405A).copy(alpha = 0.18f) else Color.Black.copy(alpha = if (dark) 0.42f else 0.16f)
                )
            },
            innerShadow = {
                InnerShadow(
                    radius = 8.dp,
                    offset = DpOffset(0.dp, 1.dp),
                    color = Color.White.copy(alpha = if (dark) 0.06f else if (previewLight) 0.10f else 0.52f)
                )
            },
            onDrawSurface = {
                drawRect(if (dark) FitDarkPalette.MenuPanel.copy(alpha = FitDarkPalette.MenuPanelAlpha) else Color.White.copy(alpha = 0.56f))
            }
        )
        staticGlass && !visual.useOpaqueFallback -> Modifier.fitStaticGlassSurface(
            shape = RoundedCornerShape(corner),
            dark = dark,
            shadowRadius = 20.dp,
            shadowOffsetY = 6.dp,
            shadowAlpha = if (dark) 0.42f else 0.16f
        )
        else -> Modifier.background(colors.surface, RoundedCornerShape(corner))
    }

    // 容器变换拆成两层画（照 Mochi 玻璃菜单的做法）：
    // 1) 玻璃层：液态模式按「胶囊 + 面板」的光滑并集着色器画（带融合颈与投影）；回退模式按当前变形矩形单独测量/绘制；
    // 2) 内容层：始终按最终面板尺寸排版，只做等比缩放 + 淡入淡出。
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (entry.menuTestTag != null) Modifier.testTag(entry.menuTestTag!!) else Modifier),
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (liquid) liquidSurface
                        else fallbackSurface.then(
                            Modifier.graphicsLayer { alpha = menuSmoothstep(0.02f, 0.14f, progress()) }
                        )
                    )
                    // 液态模式下高光由着色器沿面板轮廓绘制；这里的 Box 是「胶囊 + 面板 + padding」的并集画布，
                    // 再叠 fitGlassEdgeHighlight 会沿整个大画布画出一圈比触发胶囊大一圈的轮廓，所以只在回退模式补。
                    .then(
                        when {
                            dark && !liquid -> Modifier.fitGlassEdgeHighlight(RoundedCornerShape(cornerFor(progress())), alpha = 0.30f)
                            dark && liquid -> Modifier.drawWithContent {
                                drawContent()
                                val fx = panelEdgeGeom[0]
                                val fy = panelEdgeGeom[1]
                                val fw = panelEdgeGeom[2]
                                val fh = panelEdgeGeom[3]
                                val fr = panelEdgeGeom[4]
                                if (fw <= 0f || fh <= 0f) return@drawWithContent
                                // 只在面板完全落定时才显示圆角轮廓高光：收起/展开途中 morph 矩形会缩回触发胶囊内的
                                // 小液滴种子，若跟着 morph 画会在按钮内留下一个随机位置的小圆圈残影。
                                val edgeAlpha = menuSmoothstep(0.95f, 0.998f, progress())
                                if (edgeAlpha <= 0.001f) return@drawWithContent
                                // 和弹窗面板同款的圆角轮廓内收高光（α0.30 / 0.75dp / 内缩 1dp），
                                // 只沿面板本体圆角矩形走，不沿「胶囊+面板」的并集画布走。
                                val a = 0.30f * edgeAlpha
                                val t = 0.75.dp.toPx()
                                val inPx = 1.dp.toPx()
                                val half = inPx + t / 2f
                                val cr = maxOf(0f, fr - half)
                                val outline = Path().apply {
                                    addRoundRect(
                                        androidx.compose.ui.geometry.RoundRect(
                                            Rect(fx, fy, fx + fw, fy + fh),
                                            CornerRadius(fr, fr)
                                        )
                                    )
                                }
                                clipPath(outline) {
                                    val brush = Brush.horizontalGradient(
                                        0f to Color.White.copy(alpha = 0f),
                                        0.03f to Color.White.copy(alpha = a * 0.16f),
                                        0.07f to Color.White.copy(alpha = a * 0.42f),
                                        0.12f to Color.White.copy(alpha = a * 0.68f),
                                        0.18f to Color.White.copy(alpha = a * 0.88f),
                                        0.28f to Color.White.copy(alpha = a * 0.97f),
                                        0.36f to Color.White.copy(alpha = a),
                                        0.50f to Color.White.copy(alpha = a),
                                        0.64f to Color.White.copy(alpha = a),
                                        0.72f to Color.White.copy(alpha = a * 0.97f),
                                        0.82f to Color.White.copy(alpha = a * 0.88f),
                                        0.88f to Color.White.copy(alpha = a * 0.68f),
                                        0.93f to Color.White.copy(alpha = a * 0.42f),
                                        0.97f to Color.White.copy(alpha = a * 0.16f),
                                        1f to Color.White.copy(alpha = 0f),
                                        startX = fx,
                                        endX = fx + fw
                                    )
                                    drawRoundRect(
                                        brush = brush,
                                        topLeft = Offset(fx + half, fy + half),
                                        size = androidx.compose.ui.geometry.Size(
                                            (fw - half * 2f).coerceAtLeast(0f),
                                            (fh - half * 2f).coerceAtLeast(0f)
                                        ),
                                        cornerRadius = CornerRadius(cr, cr),
                                        style = Stroke(width = t)
                                    )
                                }
                            }
                            previewLight -> Modifier.fitGlassEdgeHighlight(RoundedCornerShape(cornerFor(progress())), alpha = 0.8f, light = true)
                            else -> Modifier
                        }
                    )
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        val p = progress()
                        // 内容比外框稍晚出现（Mochi 玻璃菜单同款）；收起时先退场（p 还很高时文字就已经淡完），
                        // 中心跟着当前变形矩形的中心走、等比缩放，不会出现“文字飘在缩小的玻璃外面”。
                        alpha = menuSmoothstep(0.66f, 0.94f, p)
                        val s = lerp(0.78f, 1f, menuSmoothstep(0.52f, 0.98f, p))
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin.Center
                        val pos = panelPosRef[0] ?: Offset.Zero
                        val m = currentMorph(p)
                        translationX = (m.left + m.width / 2f) - (pos.x + size.width / 2f)
                        translationY = (m.top + m.height / 2f) - (pos.y + size.height / 2f)
                    }
            ) {
                val scrollState = rememberScrollState()
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .heightIn(max = (maxHeight - 12.dp).coerceAtLeast(0.dp))
                        .then(if (touchEnabled) Modifier.verticalScroll(scrollState) else Modifier)
                ) {
                    entry.items.forEachIndexed { index, item ->
                        if (item.divider && index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                color = colors.onSurface.copy(alpha = 0.08f)
                            )
                        }
                        GlassMenuRow(
                            item = item,
                            index = index,
                            entry = entry,
                            interactive = touchEnabled,
                            onClick = {
                                // 正在收起 / 展开还没露出内容时不接受行点击：收起期间行不再占触摸，
                                // 点击直接落回页面；展开初期还没显出文字的隐形行也不该被误点中。
                                if (item.clickable && touchEnabled && progress() >= 0.45f) {
                                    haptics.confirm()
                                    entry.onItemClick(index)
                                    onDismiss()
                                }
                            }
                        )
                    }
                }
                val footer = entry.footer
                if (footer != null) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        color = colors.onSurface.copy(alpha = 0.08f)
                    )
                    Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                        footer(onDismiss)
                    }
                }
            }
        }
    ) { measurables, constraints ->
        val contentPlaceable = measurables[1].measure(constraints)
        val panelW = contentPlaceable.width
        val panelH = contentPlaceable.height
        val pos = menuPanelPosition(
            anchorLocal = anchorLocal,
            panelW = panelW.toFloat(),
            panelH = panelH.toFloat(),
            viewportW = viewportW,
            viewportH = viewportH,
            marginPx = marginPx,
            gapPx = gapPx
        )
        panelPosRef[0] = pos
        geomRef[0] = pos.x
        geomRef[1] = pos.y
        geomRef[2] = panelW.toFloat()
        geomRef[3] = panelH.toFloat()
        // 测量阶段读 progress：弹簧每帧推进时重新走一遍形变矩形（只在开/关的几百毫秒内发生）。
        val p = progress().coerceAtLeast(0f)
        val panelRect = Rect(pos.x, pos.y, pos.x + panelW, pos.y + panelH)
        val frame = glassMenuMorphRect(
            anchor = anchorLocal,
            seed = glassMenuSeed(anchorLocal, panelRect, seedSizePx),
            panel = panelRect,
            panelCornerPx = panelCornerPx,
            progress = p,
            cornerProgress = menuCornerProgress(p),
            density = density.density
        )
        if (liquid) {
            val frameRect = Rect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height)
            val left = min(anchorLocal.left, frameRect.left) - padPx
            val top = min(anchorLocal.top, frameRect.top) - padPx
            val right = max(anchorLocal.right, frameRect.right) + padPx
            val bottom = max(anchorLocal.bottom, frameRect.bottom) + padPx
            // 轮廓高光用最终落定的面板矩形（相对并集画布），不跟着 morph 液滴走，避免收起时在按钮内画出小圆圈。
            panelEdgeGeom[0] = pos.x - left
            panelEdgeGeom[1] = pos.y - top
            panelEdgeGeom[2] = panelW.toFloat()
            panelEdgeGeom[3] = panelH.toFloat()
            panelEdgeGeom[4] = min(panelH / 2f, panelCornerPx)
            val boxW = (right - left).roundToInt().coerceAtLeast(1)
            val boxH = (bottom - top).roundToInt().coerceAtLeast(1)
            val g = liquidGeom
            g[0] = anchorLocal.center.x - left
            g[1] = anchorLocal.center.y - top
            g[2] = anchorLocal.width / 2f
            g[3] = anchorLocal.height / 2f
            g[4] = min(anchorLocal.width, anchorLocal.height) / 2f
            g[5] = frameRect.center.x - left
            g[6] = frameRect.center.y - top
            g[7] = frameRect.width / 2f
            g[8] = frameRect.height / 2f
            g[9] = frame.radiusPx
            val dx = max(0f, max(anchorLocal.left - frameRect.right, frameRect.left - anchorLocal.right))
            val dy = max(0f, max(anchorLocal.top - frameRect.bottom, frameRect.top - anchorLocal.bottom))
            val gap = sqrt(dx * dx + dy * dy)
            val neck = menuSmoothstep(0.02f, 0.12f, p) * (1f - menuSmoothstep(0.30f, 0.52f, p))
            val proximity = 1f - menuSmoothstep(gapPx * 0.35f, gapPx * 2.6f, gap)
            // 融合半径跟着水滴大小走：小液滴只有细颈（不会从胶囊底拉出一整片宽水洼），长大后再到 28dp。
            val dropMin = min(frameRect.width, frameRect.height)
            val blendCap = min(blendMaxPx, dropMin * 0.6f)
            g[10] = blendCap * neck * proximity
            val glassPlaceable = measurables[0].measure(Constraints.fixed(boxW, boxH))
            layout(panelW, panelH) {
                glassPlaceable.place((left - pos.x).roundToInt(), (top - pos.y).roundToInt())
                contentPlaceable.place(0, 0)
            }
        } else {
            val glassW = frame.width.roundToInt().coerceAtLeast(1)
            val glassH = frame.height.roundToInt().coerceAtLeast(1)
            val glassPlaceable = measurables[0].measure(Constraints.fixed(glassW, glassH))
            layout(panelW, panelH) {
                // 玻璃先画、内容后画（内容在上层）。
                glassPlaceable.place((frame.left - pos.x).roundToInt(), (frame.top - pos.y).roundToInt())
                contentPlaceable.place(0, 0)
            }
        }
    }
}

@Composable
private fun GlassMenuRow(
    item: GlassMenuItem,
    index: Int,
    entry: GlassMenuOverlayState.Entry,
    interactive: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val highlighted = entry.highlightedIndex == index
    val bg = when {
        highlighted -> colors.onSurface.copy(alpha = if (dark) 0.12f else 0.08f)
        item.selected -> colors.primary.copy(alpha = 0.13f)
        else -> Color.Transparent
    }
    val textColor = when {
        !item.clickable -> colors.onSurfaceVariant
        item.destructive -> colors.error
        item.selected -> colors.primary
        else -> colors.onSurface
    }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
            .semantics { this.selected = item.selected }
            .then(
                if (interactive) Modifier.clickable(enabled = item.clickable, onClick = onClick)
                else Modifier
            )
            .onGloballyPositioned { coords ->
                if (index < entry.itemRects.size) entry.itemRects[index] = coords.boundsInWindow()
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconRes = item.iconRes
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            item.label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.selected) {
            Spacer(Modifier.width(6.dp))
            Text(
                "✓",
                color = colors.primary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun menuSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * 触发胶囊 + 下拉菜单的通用外壳（GlassDropdown 与 MochiDropdownSelector 共用）。
 * 打开 / 关闭由内部状态管理；[LocalGlassMenuOverlay] 缺失时（预览、独立单测）回落到 Popup 实底菜单。
 */
@Composable
fun GlassMenuDropdown(
    label: String,
    selectedLabel: String,
    items: List<GlassMenuItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    menuTestTag: String? = null,
    minMenuWidth: Dp = 178.dp,
    maxMenuHeight: Dp = 292.dp,
    loadingText: String? = null,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    footer: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
    morphSpeed: Float = 1f,
    lightHighlightPreview: Boolean? = null,
) {
    val host = LocalGlassMenuOverlay.current
    if (host == null) {
        LegacyGlassMenuDropdown(
            label = label,
            selectedLabel = selectedLabel,
            items = items,
            onItemClick = onItemClick,
            modifier = modifier,
            menuTestTag = menuTestTag,
            minMenuWidth = minMenuWidth,
            maxMenuHeight = maxMenuHeight,
            loadingText = loadingText,
            triggerHeight = triggerHeight,
            textStyle = textStyle,
            footer = footer
        )
        return
    }

    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val labelTextStyle = textStyle ?: MaterialTheme.typography.bodySmall
    val haptics = rememberFitHaptics()
    var expanded by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var triggerWidthPx by remember { mutableIntStateOf(0) }
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    val token = remember { Any() }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spec(Motion.Control),
        label = "glassDropdownArrow"
    )
    // 展开态渐变染主色（收起时不再瞬间跳色，和面板融回的过程衔接）。
    val activeFraction by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = Motion.spec(Motion.Control, 0.001f),
        label = "glassDropdownActive"
    )
    // 按下瞬间放大、松手立刻弹簧回弹（对齐 Mochi 原版按钮手感：只在按压期间鼓起，松手即缩回，
    // 展开菜单后胶囊回到常态尺寸，不再一直保持放大）。
    val pressProgress by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = Motion.spec(if (pressed) Motion.PressDown else Motion.PressRelease, 0.001f),
        label = "glassDropdownPress"
    )
    val pillScale = 1f + 0.06f * pressProgress
    // 半透明玻璃底：降低白/黑蒙版透明度，让背景色透出来（和 LiquidGlassButton 的玻璃胶囊同口径）。
    val dark = colors.background.luminance() < 0.5f
    val glassBase = if (dark) FitDarkPalette.ButtonSurface.copy(alpha = FitDarkPalette.ButtonSurfaceAlpha) else Color.White.copy(alpha = 0.18f)
    val glassSurface = if (activeFraction > 0.001f) {
        compositeOver(colors.primary.copy(alpha = 0.22f * activeFraction), glassBase)
    } else {
        glassBase
    }
    val shape = RoundedCornerShape(percent = 50)
    val minMenuWidthPx = with(density) { minMenuWidth.toPx() }
    val maxMenuHeightPx = with(density) { maxMenuHeight.toPx() }
    val menuWidthPx = maxOf(triggerWidthPx.toFloat(), minMenuWidthPx)

    val latestItems by rememberUpdatedState(items)
    val latestOnItemClick by rememberUpdatedState(onItemClick)
    val latestFooter by rememberUpdatedState(footer)
    val latestMenuTestTag by rememberUpdatedState(menuTestTag)

    // 展开时每次重组都把最新的项 / 回调同步给宿主（选项异步加载、选中态变化也能即时刷新）。
    if (expanded) {
        SideEffect {
            host.show(
                token = token,
                anchorWindow = anchorWindow,
                widthPx = menuWidthPx,
                maxHeightPx = maxMenuHeightPx,
                menuTestTag = latestMenuTestTag,
                items = latestItems,
                onItemClick = { i -> latestOnItemClick(i) },
                onDismissRequest = { expanded = false },
                footer = latestFooter,
                morphSpeed = morphSpeed,
                // 胶囊边缘的按压缩放会让本地坐标略有偏差，留几 dp 容差，避免边缘处误判出胶囊。
                anchorSlopPx = with(density) { 8.dp.toPx() },
                lightPreview = lightHighlightPreview
            )
        }
    }
    LaunchedEffect(expanded, host) {
        if (!expanded) host.hide(token)
    }
    DisposableEffect(token, host) {
        onDispose { host.hide(token) }
    }

    Box(
        modifier
            .onGloballyPositioned {
                triggerWidthPx = it.size.width
                anchorWindow = it.boundsInWindow()
            }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(triggerHeight)
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .fitLiquidGlassSurface(
                    shape = shape,
                    blurRadius = 4.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 20.dp,
                    depthEffect = true,
                    // 半透明玻璃胶囊；展开时在玻璃底上再叠一层主色，提示菜单已打开。
                    surfaceColor = glassSurface,
                    innerLight = 0.20f,
                    shadowRadius = 8.dp,
                    shadowOffsetY = 2.dp
                )
                .clip(shape)
                .semantics {
                    onClick(label = "展开菜单") {
                        expanded = !expanded
                        true
                    }
                }
                .pointerInput(host, token) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        try {
                            if (expanded) {
                                // 菜单已开：再按一次触发胶囊 → 收起。
                                expanded = false
                                down.consume()
                                while (true) {
                                    val e = awaitPointerEvent()
                                    e.changes.forEach { it.consume() }
                                    if (e.changes.all { !it.pressed }) break
                                }
                                return@awaitEachGesture
                            }
                            // 按下即展开（Mochi 手感）；不松手可以直接滑到选项上松手选中。
                            expanded = true
                            val anchor = anchorWindow
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                    val picked = host.releaseFinger()
                                    if (picked >= 0) haptics.confirm()
                                    change.consume()
                                    break
                                } else {
                                    // 滑过每一个可选项都像原版一样给一下短促刻度震动（停在新项上也会震）。
                                    if (host.updateFinger(anchor.topLeft + change.position)) haptics.tick()
                                    change.consume()
                                }
                            }
                        } finally {
                            pressed = false
                        }
                    }
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (label.isNotEmpty()) {
                Text(
                    label,
                    style = labelTextStyle,
                    color = androidx.compose.ui.graphics.lerp(colors.onSurfaceVariant, colors.primary, activeFraction),
                    maxLines = 1
                )
            }
            Text(
                selectedLabel,
                modifier = Modifier.weight(1f),
                style = labelTextStyle,
                fontWeight = FontWeight.SemiBold,
                color = androidx.compose.ui.graphics.lerp(colors.onSurface, colors.primary, activeFraction),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "▾",
                style = labelTextStyle,
                color = androidx.compose.ui.graphics.lerp(colors.onSurfaceVariant, colors.primary, activeFraction),
                modifier = Modifier.graphicsLayer { rotationZ = arrowRotation }
            )
        }
    }
}

/** 没有 [GlassMenuOverlayHost] 时的兜底：Popup + 实底面板（旧版 GlassDropdown 的行为）。 */
@Composable
private fun LegacyGlassMenuDropdown(
    label: String,
    selectedLabel: String,
    items: List<GlassMenuItem>,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    menuTestTag: String? = null,
    minMenuWidth: Dp = 178.dp,
    maxMenuHeight: Dp = 292.dp,
    loadingText: String? = null,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    footer: (@Composable (dismiss: () -> Unit) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val labelTextStyle = textStyle ?: MaterialTheme.typography.bodySmall
    var expanded by remember { mutableStateOf(false) }
    var triggerWidthPx by remember { mutableIntStateOf(0) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spec(Motion.Control),
        label = "glassDropdownArrow"
    )
    val shape = RoundedCornerShape(percent = 50)
    val gapPx = with(density) { 6.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val menuWidth = with(density) {
        maxOf(triggerWidthPx, minMenuWidth.roundToPx()).toDp()
    }
    Box(modifier.semantics(mergeDescendants = true) {}) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(triggerHeight)
                .onGloballyPositioned { triggerWidthPx = it.size.width }
                .fitLiquidGlassSurface(
                    shape = shape,
                    blurRadius = 4.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 20.dp,
                    depthEffect = true,
                    surfaceColor = if (expanded) colors.primary.copy(alpha = 0.22f) else null,
                    shadowRadius = 8.dp,
                    shadowOffsetY = 2.dp
                )
                .clip(shape)
                .clickable {
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (label.isNotEmpty()) {
                Text(label, style = labelTextStyle, color = colors.onSurfaceVariant, maxLines = 1)
            }
            Text(
                selectedLabel,
                modifier = Modifier.weight(1f),
                style = labelTextStyle,
                fontWeight = FontWeight.SemiBold,
                color = if (expanded) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "▾",
                style = labelTextStyle,
                color = if (expanded) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { rotationZ = arrowRotation }
            )
        }
        if (expanded) {
            Popup(
                popupPositionProvider = remember(gapPx, marginPx) {
                    LegacyAnchoredDropdownPositionProvider(gapPx, marginPx)
                },
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                GlassPanel(
                    modifier = Modifier
                        .width(menuWidth)
                        .then(if (menuTestTag != null) Modifier.testTag(menuTestTag) else Modifier),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(6.dp),
                    solidSurface = true
                ) {
                    Column(
                        Modifier
                            .heightIn(max = maxMenuHeight)
                            .verticalScroll(rememberScrollState())
                    ) {
                        items.forEachIndexed { index, item ->
                            if (item.divider && index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    color = colors.onSurface.copy(alpha = 0.08f)
                                )
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (item.selected) colors.primary.copy(alpha = 0.13f) else Color.Transparent
                                    )
                                    .then(if (item.testTag != null) Modifier.testTag(item.testTag) else Modifier)
                                    .clickable(enabled = item.clickable) {
                                        if (item.clickable) {
                                            onItemClick(index)
                                            expanded = false
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    item.label,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (item.selected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        !item.clickable -> colors.onSurfaceVariant
                                        item.destructive -> colors.error
                                        item.selected -> colors.primary
                                        else -> colors.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (item.selected) {
                                    Spacer(Modifier.width(6.dp))
                                    Text("✓", color = colors.primary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    if (footer != null) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            color = colors.onSurface.copy(alpha = 0.08f)
                        )
                        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                            footer { expanded = false }
                        }
                    }
                }
            }
        }
    }
}

private class LegacyAnchoredDropdownPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = anchorBounds.left.coerceIn(marginPx, maxX)
        val below = anchorBounds.bottom + gapPx
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val y = if (below <= maxY) {
            below
        } else {
            (anchorBounds.top - gapPx - popupContentSize.height).coerceIn(marginPx, maxY)
        }
        return IntOffset(x, y)
    }
}
/** 把半透明上层 [top] 叠到半透明底层 [bottom] 上，返回合成后的非预乘颜色。 */
private fun compositeOver(top: Color, bottom: Color): Color {
    val outA = top.alpha + bottom.alpha * (1f - top.alpha)
    if (outA <= 0.0001f) return Color.Transparent
    val r = (top.red * top.alpha + bottom.red * bottom.alpha * (1f - top.alpha)) / outA
    val g = (top.green * top.alpha + bottom.green * bottom.alpha * (1f - top.alpha)) / outA
    val b = (top.blue * top.alpha + bottom.blue * bottom.alpha * (1f - top.alpha)) / outA
    return Color(r, g, b, outA)
}

/**
 * 液态融合玻璃菜单的 AGSL：把触发胶囊（A）和长出来的面板（B）用 smooth-min 融成一块（液体颈），
 * 并把 A 的内部挖空（真实触发胶囊始终画在页面层，保持胶囊本体和文字原样）。
 * `content` 是前面 vibrancy + blur 处理过的背景采样；边缘按法线方向叠一圈受光高光，下方带柔和投影。
 */
internal const val GLASS_MENU_LIQUID_SHADER = """
uniform shader content;

uniform float2 boxSize;
uniform float2 coordOffset;
uniform float2 aCenter;
uniform float2 aHalf;
uniform float aRadius;
uniform float2 bCenter;
uniform float2 bHalf;
uniform float bRadius;
uniform float fuse;
layout(color) uniform half4 tint;
uniform float tintAlpha;
uniform float rimWidth;
uniform float holeMargin;
uniform float anchorWeight;
uniform float rimStrength;
uniform float shadowAlpha;
uniform float2 shadowOffset;
uniform float shadowSpread;
uniform float vAlpha;
uniform float2 t1Center;
uniform float2 t1Half;
uniform float t1Radius;
uniform float2 t2Center;
uniform float2 t2Half;
uniform float t2Radius;
uniform float trailWeight;
uniform float trailSoft;
uniform float trailOpacity;

float sdRoundBox(float2 p, float2 h, float r) {
    float rr = min(r, min(h.x, h.y));
    float2 q = abs(p) - h + rr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rr;
}

float smin(float a, float b, float k) {
    if (k <= 0.001) return min(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}

// 主面板 B 的轮廓；远距离弹窗飞行时把上一帧/中间形态融合进来，形成连续液滴拖尾（等效时间超采样）。
float bField(float2 p) {
    float db = sdRoundBox(p - bCenter, bHalf, bRadius);
    if (trailWeight > 0.001) {
        float d1 = sdRoundBox(p - t1Center, t1Half, t1Radius);
        float d2 = sdRoundBox(p - t2Center, t2Half, t2Radius);
        db = smin(db, d2, trailSoft);
        db = smin(db, d1, trailSoft);
    }
    return db;
}

float fieldWithDb(float2 p, float k, float hole, float anchorWeight, float db) {
    float da = sdRoundBox(p - aCenter, aHalf, aRadius);
    float u = smin(da, db, k);
    // 挖空真实触发胶囊时多留 hole 边距：真实胶囊画在页面层，这里不能贴着它外沿再画一圈高光/淡边。
    float withAnchor = max(u, hole - da);
    // 脱离锚点后权重为 0：完全不把锚点 A 算进场里，避免触发按钮/卡片位置残留一块玻璃模糊。
    return mix(withAnchor, db, 1.0 - anchorWeight);
}

float field(float2 p, float k, float hole, float anchorWeight) {
    return fieldWithDb(p, k, hole, anchorWeight, sdRoundBox(p - bCenter, bHalf, bRadius));
}

float fieldTrail(float2 p, float k, float hole, float anchorWeight) {
    return fieldWithDb(p, k, hole, anchorWeight, bField(p));
}

half4 main(float2 coord) {
    // coord 以 kyant 扩出来的绘制层左上角为原点，减去 padding（coordOffset）才是控件自身坐标，
    // 几何/投影都用自身坐标算；背景采样 content.eval 仍用原始 coord（采样层同样是扩出来的那张）。
    float2 q = coord - coordOffset;
    float dBase = field(q, fuse, holeMargin, anchorWeight);
    float d = trailWeight > 0.001 ? fieldTrail(q, fuse, holeMargin, anchorWeight) : dBase;
    float mask = 1.0 - smoothstep(-0.75, 0.75, d);
    float baseMask = 1.0 - smoothstep(-0.75, 0.75, dBase);
    // 拖影区域只贡献半透明玻璃体，不抢当前泡泡的高光描边；当前形态始终保持清晰轮廓。
    float trailMask = max(mask - baseMask, 0.0);
    float bodyMask = trailWeight > 0.001 ? clamp(baseMask + trailMask * trailOpacity, 0.0, 1.0) : mask;
    float rimW = max(rimWidth, 0.001);
    // 高光轮廓：锚点仍参与融合时，只沿面板 B 的轮廓描边，不再沿着挖空胶囊外侧画一圈放大的亮环
    // （真实触发胶囊自己有 fitGlassEdgeHighlight，着色器再画会大一圈、只有展开时露出来）。
    // 弹窗脱离锚点（anchorWeight→0）后恢复正常沿当前融合轮廓描边。
    float dRimField = mix(field(q, fuse, holeMargin, anchorWeight), sdRoundBox(q - bCenter, bHalf, bRadius), anchorWeight);
    float rim = 1.0 - smoothstep(0.0, rimW, abs(dRimField + rimW * 0.45));
    float e = 1.25;
    float gx = field(q + float2(e, 0.0), fuse, holeMargin, anchorWeight) - field(q - float2(e, 0.0), fuse, holeMargin, anchorWeight);
    float gy = field(q + float2(0.0, e), fuse, holeMargin, anchorWeight) - field(q - float2(0.0, e), fuse, holeMargin, anchorWeight);
    float2 n = float2(gx, gy);
    float nl = length(n);
    if (nl > 0.0001) n = n / nl;
    float lit = clamp(0.52 - 0.38 * n.y - 0.16 * n.x, 0.0, 1.0);
    half4 c = content.eval(coord);
    float3 src = float3(c.r, c.g, c.b);
    float3 tintRgb = float3(tint.r, tint.g, tint.b);
    float3 glass = mix(src, tintRgb, tintAlpha);
    glass = glass + float3(1.0, 1.0, 1.0) * (rim * rimStrength * lit);
    float da = sdRoundBox(q - aCenter, aHalf, aRadius);
    float ds = trailWeight > 0.001
        ? bField(q - shadowOffset)
        : sdRoundBox(q - shadowOffset - bCenter, bHalf, bRadius);
    float shadow = (1.0 - smoothstep(-shadowSpread * 0.25, shadowSpread, ds)) * shadowAlpha;
    // 投影也不要糊到真实触发胶囊上（只让它出现在胶囊外侧）；脱离锚点后恢复正常投影。
    shadow *= mix(1.0, smoothstep(0.0, max(holeMargin * 2.0, 1.0), da), anchorWeight);
    float ga = bodyMask * vAlpha;
    float sa = clamp(shadow, 0.0, 1.0) * (1.0 - ga);
    float outA = clamp(ga + sa, 0.0, 1.0);
    float3 outRgb = glass * ga;
    return half4(outRgb.r, outRgb.g, outRgb.b, outA);
}
"""

