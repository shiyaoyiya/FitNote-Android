package com.fitnote.app.community

import android.content.Context
import androidx.core.content.edit
import com.google.gson.Gson

interface TemplateFavoriteStore {
    fun read(serverUrl: String, userId: String): List<CommunityFavorite>
    fun upsert(favorite: CommunityFavorite)
    fun remove(serverUrl: String, userId: String, templateId: Long)
    fun replace(serverUrl: String, userId: String, favorites: List<CommunityFavorite>) {
        read(serverUrl, userId).forEach { remove(serverUrl, userId, it.template.id) }
        favorites.forEach(::upsert)
    }
}

interface TemplateImportLinkStore {
    fun read(serverUrl: String, remoteTemplateId: Long): String?
    fun write(serverUrl: String, remoteTemplateId: Long, localTemplateId: String)
}

class AndroidTemplateImportLinkStore(
    context: Context
) : TemplateImportLinkStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun read(serverUrl: String, remoteTemplateId: Long): String? =
        preferences.getString(key(serverUrl, remoteTemplateId), null)
            ?.takeIf { it.isNotBlank() }

    @Synchronized
    override fun write(serverUrl: String, remoteTemplateId: Long, localTemplateId: String) {
        preferences.edit(commit = true) {
            putString(key(serverUrl, remoteTemplateId), localTemplateId)
        }
    }

    private fun key(serverUrl: String, remoteTemplateId: Long): String =
        "${serverUrl.trim().trimEnd('/')}#$remoteTemplateId"

    private companion object {
        const val PREFS_NAME = "fitnote_template_import_links_v1"
    }
}

class AndroidTemplateFavoriteStore(
    context: Context,
    private val gson: Gson = Gson()
) : TemplateFavoriteStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun read(serverUrl: String, userId: String): List<CommunityFavorite> =
        stored().favorites.orEmpty()
            .filter { it.serverUrl == serverUrl && it.userId == userId }
            .sortedByDescending { it.confirmedAtMillis }
            .take(MAX_FAVORITES_PER_USER)

    @Synchronized
    override fun upsert(favorite: CommunityFavorite) {
        val updated = stored().favorites.orEmpty()
            .filterNot {
                it.serverUrl == favorite.serverUrl &&
                    it.userId == favorite.userId &&
                    it.template.id == favorite.template.id
            }
            .plus(favorite)
        save(updated.takeLast(MAX_STORED_FAVORITES))
    }

    @Synchronized
    override fun remove(serverUrl: String, userId: String, templateId: Long) {
        val updated = stored().favorites.orEmpty().filterNot {
            it.serverUrl == serverUrl && it.userId == userId && it.template.id == templateId
        }
        save(updated)
    }

    private fun stored(): Stored {
        val raw = preferences.getString(KEY_DATA, null) ?: return Stored()
        return runCatching { gson.fromJson(raw, Stored::class.java) ?: Stored() }
            .getOrElse {
                preferences.edit(commit = true) { remove(KEY_DATA) }
                Stored()
            }
    }

    private fun save(favorites: List<CommunityFavorite>) {
        preferences.edit(commit = true) {
            putString(KEY_DATA, gson.toJson(Stored(favorites)))
        }
    }

    private data class Stored(
        val favorites: List<CommunityFavorite>? = null
    )

    private companion object {
        const val PREFS_NAME = "fitnote_template_favorites_v1"
        const val KEY_DATA = "data"
        const val MAX_FAVORITES_PER_USER = 200
        const val MAX_STORED_FAVORITES = 1_000
    }
}
