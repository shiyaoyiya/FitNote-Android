package com.fitnote.app.platform

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.TransactionTooLargeException
import androidx.core.content.FileProvider
import com.fitnote.app.backup.BACKUP_CLIPBOARD_CACHE_PATH
import com.fitnote.app.backup.BackupDirectoryManager
import com.fitnote.app.backup.writeBackupShareFile
import java.io.ByteArrayOutputStream
import java.io.File

fun copyBackupText(context: Context, json: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
        ?: error("系统剪贴板不可用")
    try {
        clipboard.setPrimaryClip(ClipData.newPlainText("FitNote 完整备份", json))
        return
    } catch (error: RuntimeException) {
        val tooLarge = generateSequence<Throwable>(error) { it.cause }.any { it is TransactionTooLargeException }
        if (!tooLarge) throw error
    }

    val appContext = context.applicationContext
    val directory = File(appContext.cacheDir, BACKUP_CLIPBOARD_CACHE_PATH)
    val file = writeBackupShareFile(directory, json, System.currentTimeMillis(), maxFiles = 7)
    val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
    try {
        clipboard.setPrimaryClip(ClipData.newUri(appContext.contentResolver, "FitNote 完整备份文件", uri))
    } catch (error: RuntimeException) {
        file.delete()
        throw error
    }
}

fun readClipboardText(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = clipboard.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    val item = clip.getItemAt(0)
    val uri = item.uri
    val text = if (uri?.authority == "${context.packageName}.fileprovider") {
        context.contentResolver.openInputStream(uri)?.use(::readBackupClipboard) ?: error("无法读取剪贴板备份文件")
    } else {
        item.coerceToText(context).toString()
    }
    return text.takeIf { it.isNotBlank() }
}

private fun readBackupClipboard(input: java.io.InputStream): String {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        total += count
        if (total > BackupDirectoryManager.MAX_BACKUP_BYTES) error(BackupDirectoryManager.TOO_LARGE)
        output.write(buffer, 0, count)
    }
    return output.toByteArray().decodeToString(throwOnInvalidSequence = true)
}

fun createBackupShareIntent(fileUri: Uri): Intent = Intent(Intent.ACTION_SEND).apply {
    type = "application/json"
    putExtra(Intent.EXTRA_SUBJECT, "FitNote 完整备份")
    putExtra(Intent.EXTRA_STREAM, fileUri)
    clipData = ClipData.newRawUri("FitNote 完整备份", fileUri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
