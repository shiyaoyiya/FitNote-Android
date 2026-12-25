package com.fitnote.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 跨页面重建保留后台计算结果。
 *
 * 底部标签切走时 NavHost 会销毁该页的组合，普通 `remember` 的结果随之丢失，切回来第一帧
 * 只能再走一遍“先空着、后台算完再补”的流程，看起来就是内容闪一下/跳一下。把最近一次结果
 * 按 [tag] 缓存在 FitNoteRoot（它常驻整个进程）里，页面重建时直接拿缓存当首帧初值，同时
 * 仍在后台重算一次以覆盖数据变化。
 */
@Stable
class BackgroundResultCache {
    private val values = HashMap<String, Any?>()
    private val keysByTag = HashMap<String, List<Any?>>()

    @Suppress("UNCHECKED_CAST")
    fun <T> get(tag: String): T? = values[tag] as T?

    /** 缓存里的结果是否就是用当前这组 [keys] 算出来的（数据没变就不必再算一遍）。 */
    fun matches(tag: String, keys: List<Any?>): Boolean {
        val cached = keysByTag[tag] ?: return false
        if (cached.size != keys.size) return false
        for (i in cached.indices) {
            val a = cached[i]
            val b = keys[i]
            if (a === b) continue
            // Room 流每次数据变化都会发出新列表，内容不变时实例也不变：集合/数组类 key 只按引用比较，
            // 避免在主线程对 entries/stages 这类上万条记录的数据类做深 equals。
            if (a is Collection<*> || a is Map<*, *> || a is Array<*>) return false
            if (a != b) return false
        }
        return true
    }

    fun put(tag: String, keys: List<Any?>, value: Any?) {
        values[tag] = value
        keysByTag[tag] = keys
    }
}

val LocalBackgroundResultCache = staticCompositionLocalOf<BackgroundResultCache?> { null }

/**
 * 把开销较大的派生计算挪到 [Dispatchers.Default]，避免在导航/切页的那一帧堵住主线程：
 * - 首帧先返回缓存的上一次结果（没有缓存时返回 null，数据区短暂留白，不出现转圈或骨架屏），
 *   后台算完再触发重组；输入 key 与缓存记录一致时视为数据未变，直接沿用缓存、不再重算；
 * - 任一 key 变化时重新计算，但旧结果会保留到新结果到达，切月/切部位时不闪烁。
 *
 * [tag] 必须在整个应用内唯一标识这个调用点，切页重建后靠它命中缓存。
 */
@Composable
internal fun <T> rememberBackgroundResult(tag: String, vararg keys: Any?, compute: suspend () -> T): T? {
    val cache = LocalBackgroundResultCache.current
    var result by remember { mutableStateOf(cache?.get<T>(tag)) }
    // LaunchedEffect 用 equals 比较 key：直接把这些大列表当 key 会在每次重组时对全部记录做深比较。
    // 包一层按引用比较的 key，数据变化（Room 发出新列表）时引用变化同样能触发重启。
    val identityKeys = Array(keys.size) { IdentityKey(keys[it]) }
    LaunchedEffect(keys = identityKeys) {
        val keyList = keys.toList()
        // 缓存里的结果正是这组输入算出来的：直接沿用，不再每次进页面都在后台重算一遍。
        // 重算结果回填会触发一次多余重组；刚进页面就滑动时，这次重算+重组正好和滚动抢帧。
        if (cache?.matches(tag, keyList) == true) return@LaunchedEffect
        val value = withContext(Dispatchers.Default) { compute() }
        cache?.put(tag, keyList, value)
        result = value
    }
    return result
}

/** 按引用比较的 key 包装：避免 Compose 在重组时对大列表 key 做深 equals。 */
private class IdentityKey(val value: Any?) {
    override fun equals(other: Any?): Boolean = other is IdentityKey && other.value === value
    override fun hashCode(): Int = System.identityHashCode(value)
}