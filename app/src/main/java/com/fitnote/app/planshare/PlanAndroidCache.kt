package com.fitnote.app.planshare

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

/**
 * 计划广场公开内容的独立离线缓存（app-private preferences），不进 Room、训练备份或账号会话存储，
 * 与模板广场缓存互不影响。
 */
class AndroidPlanSquareCache(
    context: Context,
    private val gson: Gson = Gson()
) : PlanSquareCache {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun readList(serverUrl: String, query: PlanQuery): CachedPlanList? {
        val key = queryKey(query)
        return read().lists.orEmpty()
            .firstOrNull { it.serverUrl == serverUrl && queryKey(it.query) == key }
    }

    @Synchronized
    override fun writeList(value: CachedPlanList) {
        val stored = read()
        val next = value.copy(
            query = queryKey(value.query),
            plans = value.plans.distinctBy { it.id }.take(MAX_CACHED_PLANS)
        )
        val lists = stored.lists.orEmpty()
            .filterNot { it.serverUrl == next.serverUrl && queryKey(it.query) == queryKey(next.query) }
            .plus(next)
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_LIST_CACHES)
        save(stored.copy(lists = lists))
    }

    @Synchronized
    override fun readTags(serverUrl: String): CachedPlanTags? =
        read().tags.orEmpty().firstOrNull { it.serverUrl == serverUrl }

    @Synchronized
    override fun writeTags(value: CachedPlanTags) {
        val stored = read()
        val tags = stored.tags.orEmpty()
            .filterNot { it.serverUrl == value.serverUrl }
            .plus(value)
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_TAG_CACHES)
        save(stored.copy(tags = tags))
    }

    @Synchronized
    override fun readDetail(serverUrl: String, id: Long): CachedPlanDetail? =
        read().details.orEmpty()
            .firstOrNull { it.serverUrl == serverUrl && it.planId == id }

    @Synchronized
    override fun writeDetail(value: CachedPlanDetail) {
        val stored = read()
        val details = stored.details.orEmpty()
            .filterNot { it.serverUrl == value.serverUrl && it.planId == value.planId }
            .plus(value)
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_DETAIL_CACHES)
        save(stored.copy(details = details))
    }

    private fun read(): Stored {
        val raw = preferences.getString(KEY_DATA, null) ?: return Stored()
        return runCatching { gson.fromJson(raw, Stored::class.java) ?: Stored() }
            .getOrElse {
                preferences.edit(commit = true) { remove(KEY_DATA) }
                Stored()
            }
    }

    private fun save(value: Stored) {
        preferences.edit(commit = true) {
            putString(KEY_DATA, gson.toJson(value))
        }
    }

    private fun queryKey(query: PlanQuery): PlanQuery =
        query.copy(page = 1, keyword = query.keyword.trim())

    private data class Stored(
        val lists: List<CachedPlanList>? = null,
        val tags: List<CachedPlanTags>? = null,
        val details: List<CachedPlanDetail>? = null
    )

    companion object {
        const val PREFS_NAME = "fitnote_plan_square_cache_v1"
        private const val KEY_DATA = "data"
        private const val MAX_LIST_CACHES = 32
        private const val MAX_TAG_CACHES = 8
        private const val MAX_DETAIL_CACHES = 160
        private const val MAX_CACHED_PLANS = 200
    }
}
