package com.fitnote.app.community

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

/**
 * Public template-square content is cached in its own app-private preferences file.
 * It never enters Room, training backups or the encrypted account-session store.
 */
class AndroidTemplateSquareCache(
    context: Context,
    private val gson: Gson = Gson()
) : TemplateSquareCache {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun readList(serverUrl: String, query: SquareQuery): CachedSquareList? {
        val key = queryKey(query)
        return read().lists.orEmpty()
            .firstOrNull { it.serverUrl == serverUrl && queryKey(it.query) == key }
    }

    @Synchronized
    override fun writeList(value: CachedSquareList) {
        val stored = read()
        val next = value.copy(
            query = queryKey(value.query),
            templates = value.templates.distinctBy { it.id }.take(MAX_CACHED_TEMPLATES)
        )
        val lists = stored.lists.orEmpty()
            .filterNot {
                it.serverUrl == next.serverUrl && queryKey(it.query) == queryKey(next.query)
            }
            .plus(next)
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_LIST_CACHES)
        save(stored.copy(lists = lists))
    }

    @Synchronized
    override fun readTags(serverUrl: String): CachedTemplateTags? =
        read().tags.orEmpty().firstOrNull { it.serverUrl == serverUrl }

    @Synchronized
    override fun writeTags(value: CachedTemplateTags) {
        val stored = read()
        val tags = stored.tags.orEmpty()
            .filterNot { it.serverUrl == value.serverUrl }
            .plus(value)
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_TAG_CACHES)
        save(stored.copy(tags = tags))
    }

    @Synchronized
    override fun readDetail(serverUrl: String, id: Long): CachedTemplateDetail? =
        read().details.orEmpty()
            .firstOrNull { it.serverUrl == serverUrl && it.templateId == id }
            ?.let { it.copy(detail = it.detail.copy(collected = false)) }

    @Synchronized
    override fun writeDetail(value: CachedTemplateDetail) {
        val stored = read()
        val safe = value.copy(detail = value.detail.copy(collected = false))
        val details = stored.details.orEmpty()
            .filterNot { it.serverUrl == safe.serverUrl && it.templateId == safe.templateId }
            .plus(safe)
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

    private fun queryKey(query: SquareQuery): SquareQuery =
        query.copy(page = 1, keyword = query.keyword.trim())

    private data class Stored(
        val lists: List<CachedSquareList>? = null,
        val tags: List<CachedTemplateTags>? = null,
        val details: List<CachedTemplateDetail>? = null
    )

    companion object {
        const val PREFS_NAME = "fitnote_template_square_cache_v1"
        private const val KEY_DATA = "data"
        private const val MAX_LIST_CACHES = 32
        private const val MAX_TAG_CACHES = 8
        private const val MAX_DETAIL_CACHES = 160
        private const val MAX_CACHED_TEMPLATES = 200
    }
}
