package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.LocalTopTabRoute
import com.fitnote.app.ui.LocalTopTabSlide
import com.fitnote.app.ui.TopTabLandedProgress
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 列表首帧错峰入场的闸门：不参与快照状态（纪元 [epoch] 除外）。
 * 页面首次布局（或异步数据首次铺到列表上）期间组合出来的条目读到 true 并各自播放入场；
 * 首批条目布局完成、调用 [close] 之后，滚动、加载更多、筛选刷新等新组合出来的条目读到 false，直接终态显示。
 * 顶部页常驻保活后，切回该页时调用 [replay] 重新打开闸门并递增 [epoch]，
 * 已组合的条目由 `StaggerEnterItem` 自己订阅 [epoch] 从 0 重播，调用方不在组合期读取纪元，避免整张卡片重组。
 */
class StaggerEnterGate {
    private var open = true
    private val epochState = mutableIntStateOf(0)

    /** 每次重播自增；读取它会建立快照依赖，让已组合的条目在重播时重新组合并重播动画。 */
    val epoch: Int get() = epochState.intValue

    val isOpen: Boolean get() = open

    fun takeForComposition(): Boolean = open

    fun close() {
        open = false
    }

    /** 顶部页切回时重播：先重新打开闸门，再递增纪元触发已组合条目重新入场。 */
    fun replay() {
        open = true
        epochState.intValue += 1
    }
}

/**
 * 顶页切回重播触发器：本页成为切页目标（或非动画切页时成为当前页）就调用 [StaggerEnterGate.replay]，
 * 让已组合条目立刻重置到入场起点（避免滑入途中先露出完整卡片）；真正的错峰上浮由
 * [StaggerEnterItem] 等到切页轻推落位后才开始播放，两者配合实现“先重置、到位后再入场”。
 * 首次组合不触发（首次入场由闸门初始打开状态自然播放）。
 * 状态读取全部放在 snapshotFlow 里，不会让整个页面因切页进度而重组。
 */
@Composable
fun ReplayStaggerOnTabEnter(gate: StaggerEnterGate) {
    val slide = LocalTopTabSlide.current
    val route = LocalTopTabRoute.current
    LaunchedEffect(gate, slide, route) {
        if (slide == null || route == null) return@LaunchedEffect
        var first = true
        snapshotFlow {
            if (slide.active) slide.to == route else slide.currentRoute == route
        }.collect { entering ->
            if (first) {
                first = false
            } else if (entering) {
                gate.replay()
            }
        }
    }
}

/**
 * 顶页切回时把普通滚动容器拉回顶部（保持原行为：保活前切页会重建页面，本来就在顶部）。
 * 在页面成为切页目标时立即复位，避免滑入途中先露出上次滚动位置。
 */
@Composable
fun ResetScrollOnTabEnter(state: ScrollState) {
    val slide = LocalTopTabSlide.current
    val route = LocalTopTabRoute.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(slide, route, state) {
        if (slide == null || route == null) return@LaunchedEffect
        var first = true
        snapshotFlow {
            if (slide.active) slide.to == route else slide.currentRoute == route
        }.collect { entering ->
            if (first) {
                first = false
            } else if (entering) {
                scope.launch { state.scrollTo(0) }
            }
        }
    }
}

/** 顶页切回时把 LazyColumn 拉回顶部。 */
@Composable
fun ResetListOnTabEnter(state: LazyListState) {
    val slide = LocalTopTabSlide.current
    val route = LocalTopTabRoute.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(slide, route, state) {
        if (slide == null || route == null) return@LaunchedEffect
        var first = true
        snapshotFlow {
            if (slide.active) slide.to == route else slide.currentRoute == route
        }.collect { entering ->
            if (first) {
                first = false
            } else if (entering) {
                scope.launch { state.scrollToItem(0) }
            }
        }
    }
}

/**
 * 列表条目错峰入场：透明 0→1 + 从下方 16dp 上浮，220ms 阻尼弹簧（不回弹），
 * 相邻条目按 [staggerIndex] 每 50ms 错开（与动作历史页同一套参数，见 Motion）。
 * 顶部页切回时重播：纪元只在本包装层订阅，调用方不在组合期读取，避免切页第一帧
 * 把已组合的整张卡片（及其内部 remember）一起拉进重组；content 子树保持跳过。
 */
@Composable
fun StaggerEnterItem(
    play: Boolean,
    staggerIndex: Int,
    modifier: Modifier = Modifier,
    enterGate: StaggerEnterGate? = null,
    content: @Composable () -> Unit
) {
    val motion = LocalMotionEnabled.current
    val resetKey = enterGate?.epoch ?: 0
    // 新组合的条目按当时闸门开合决定是否入场；已组合条目只有纪元变化时重算，
    // 重播开始那一刻闸门是打开的，因此会立刻回到 0 等待落位后再错峰上浮。
    val shouldAnimate = remember(resetKey) { play || enterGate?.isOpen == true }
    val animate = shouldAnimate && motion
    val slide = LocalTopTabSlide.current
    val route = LocalTopTabRoute.current
    val appear = remember(resetKey) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(resetKey, animate) {
        if (!motion) {
            appear.snapTo(1f)
            return@LaunchedEffect
        }
        if (animate) {
            // 顶页滑入途中不启动错峰入场：等切页轻推真正落位后再开始，避免滑页与批量入场抢同一批帧。
            // 首次组合恰好发生在滑入途中时，条目保持 0 透明度等待落位，随后正常播放同一套入场。
            if (slide != null && route != null) {
                // 到滑入后段（剩约 12dp）就开始错峰入场，不等 active=false：
                // 缓动尾部还有约 120ms 收尾，等精确结束会看到页面缓动时内容区空着、停稳后才出卡片。
                snapshotFlow {
                    if (slide.active) slide.to == route && slide.progress >= TopTabLandedProgress
                    else slide.currentRoute == route
                }.first { it }
            }
            if (staggerIndex > 0) delay(staggerIndex * Motion.HistoryCardStagger.toLong())
            appear.animateTo(1f, Motion.springSnappy())
        } else {
            appear.snapTo(1f)
        }
    }
    val liftPx = with(LocalDensity.current) { 16.dp.toPx() }
    // 不播入场动画的条目直接终态绘制；播完入场的条目也立刻摘掉 graphicsLayer。
    // 之前只区分“播不播动画”，播过的条目层会永久常驻，长列表滚动时每个可见项都要额外合成一个 RenderNode。
    // derivedStateOf 只在“是否仍在入场”这个布尔值翻转时重组（开始一次、结束一次），不会逐帧重组。
    val entering by remember(resetKey) {
        derivedStateOf { animate && appear.value < 1f }
    }
    if (!entering) {
        Box(modifier) { content() }
    } else {
        Box(
            modifier.graphicsLayer {
                val p = appear.value
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * liftPx
            }
        ) { content() }
    }
}
