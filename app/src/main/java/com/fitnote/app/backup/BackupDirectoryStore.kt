package com.fitnote.app.backup

import android.annotation.SuppressLint
import android.content.Context

interface BackupDirectoryStore {
    fun readTreeUri(): String?
    fun writeTreeUri(treeUri: String)
}

class SharedPreferencesBackupDirectoryStore(context: Context) : BackupDirectoryStore {
    private val preferences = context.getSharedPreferences("fitnote_backup_directory", Context.MODE_PRIVATE)

    override fun readTreeUri(): String? = preferences.getString(KEY_TREE_URI, null)?.takeIf { it.isNotBlank() }

    @SuppressLint("UseKtx") // KTX edit() hides the boolean commit result needed for failure feedback.
    override fun writeTreeUri(treeUri: String) {
        check(preferences.edit().putString(KEY_TREE_URI, treeUri).commit()) { "无法保存目录授权" }
    }

    private companion object {
        const val KEY_TREE_URI = "tree_uri"
    }
}
