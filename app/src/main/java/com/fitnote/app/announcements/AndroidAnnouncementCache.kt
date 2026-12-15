package com.fitnote.app.announcements

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

/**
 * Public announcement text and local browse markers are non-sensitive. They live in a
 * dedicated app-private preferences file and never enter the training backup or Room database.
 */
class AndroidAnnouncementCache(
    context: Context,
    private val gson: Gson = Gson()
) : AnnouncementCache {
    private val preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    override fun readList(serverUrl: String, category: AnnouncementCategory): CachedAnnouncementList? =
        read().lists.orEmpty()
            .firstOrNull { it.serverUrl == serverUrl && it.category == category }

    @Synchronized
    override fun writeList(list: CachedAnnouncementList) {
        val stored = read()
        val lists = stored.lists.orEmpty()
            .filterNot { it.serverUrl == list.serverUrl && it.category == list.category }
            .plus(list.copy(records = list.records.take(MAX_CACHED_RECORDS)))
            .sortedByDescending { it.cachedAtMillis }
            .take(MAX_SERVER_CATEGORY_CACHES)
        save(stored.copy(lists = lists))
    }

    @Synchronized
    override fun isOpened(serverUrl: String, id: Long): Boolean =
        read().opened.orEmpty().any { it.serverUrl == serverUrl && it.id == id }

    @Synchronized
    override fun markOpened(serverUrl: String, id: Long) {
        val stored = read()
        val next = stored.opened.orEmpty()
            .filterNot { it.serverUrl == serverUrl && it.id == id }
            .plus(OpenedAnnouncement(serverUrl, id))
            .takeLast(MAX_OPENED_MARKERS)
        save(stored.copy(opened = next))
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

    private data class Stored(
        val lists: List<CachedAnnouncementList>? = null,
        val opened: List<OpenedAnnouncement>? = null
    )

    private data class OpenedAnnouncement(
        val serverUrl: String,
        val id: Long
    )

    private companion object {
        const val PREFS_NAME = "fitnote_announcement_cache_v1"
        const val KEY_DATA = "data"
        const val MAX_SERVER_CATEGORY_CACHES = 24
        const val MAX_CACHED_RECORDS = 100
        const val MAX_OPENED_MARKERS = 500
    }
}
