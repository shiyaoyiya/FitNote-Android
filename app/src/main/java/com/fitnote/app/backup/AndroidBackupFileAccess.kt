package com.fitnote.app.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream

class AndroidBackupFileAccess(context: Context) : BackupFileAccess {
    private val resolver = context.contentResolver

    override fun persistTreePermission(treeUri: String): Boolean {
        val uri = treeUri.toUri()
        val readWrite = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        return try {
            resolver.takePersistableUriPermission(uri, readWrite)
            true
        } catch (_: SecurityException) {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            false
        }
    }

    override fun hasWritePermission(treeUri: String): Boolean {
        val uri = treeUri.toUri()
        return resolver.persistedUriPermissions.any { it.uri == uri && it.isWritePermission }
    }

    override fun treeDisplayName(treeUri: String): String {
        val tree = treeUri.toUri()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return runCatching { queryDocument(parent)?.name }.getOrNull()
            ?: Uri.decode(tree.lastPathSegment.orEmpty()).substringAfterLast(':').ifBlank { "已选目录" }
    }

    override fun listChildren(treeUri: String): List<BackupDirectoryDocument> {
        val tree = treeUri.toUri()
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        val projection = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED
        )
        return resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_DOCUMENT_ID)
            val nameIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
            val mimeIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_MIME_TYPE)
            val sizeIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_SIZE)
            val modifiedIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_LAST_MODIFIED)
            buildList {
                while (cursor.moveToNext()) {
                    if (cursor.getString(mimeIndex) == Document.MIME_TYPE_DIR) continue
                    val id = cursor.getString(idIndex) ?: continue
                    add(
                        BackupDirectoryDocument(
                            documentUri = DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(),
                            name = cursor.getString(nameIndex).orEmpty(),
                            size = cursor.getLong(sizeIndex).takeIf { !cursor.isNull(sizeIndex) } ?: -1L,
                            modifiedAt = cursor.getLong(modifiedIndex).takeIf { !cursor.isNull(modifiedIndex) } ?: 0L
                        )
                    )
                }
            }
        } ?: error("无法读取所选目录")
    }

    override fun readDocument(documentUri: String): ByteArray =
        resolver.openInputStream(documentUri.toUri())?.use { input ->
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
            output.toByteArray()
        } ?: error("无法读取备份文件")

    override fun writeDocument(treeUri: String, name: String, text: String): BackupDirectoryDocument {
        val tree = treeUri.toUri()
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val created = DocumentsContract.createDocument(resolver, parent, "application/json", name)
            ?: error("所选目录不允许创建文件")
        try {
            resolver.openOutputStream(created, "w")?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                writer.write(text)
            } ?: error("无法打开备份文件进行写入")
            return runCatching { queryDocument(created) }.getOrNull() ?: BackupDirectoryDocument(
                documentUri = created.toString(),
                name = name,
                size = text.toByteArray(Charsets.UTF_8).size.toLong(),
                modifiedAt = System.currentTimeMillis()
            )
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, created) }
            throw error
        }
    }

    override fun deleteDocument(documentUri: String) {
        val deleted = runCatching { DocumentsContract.deleteDocument(resolver, documentUri.toUri()) }
            .getOrElse { error -> error("删除被系统拒绝：${error.message ?: "目录可能为只读"}") }
        if (!deleted) error("删除被系统拒绝：目录可能为只读")
    }

    private fun queryDocument(uri: Uri): BackupDirectoryDocument? {
        val projection = arrayOf(
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED
        )
        return resolver.query(uri, projection, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val nameIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_DISPLAY_NAME)
            val sizeIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_SIZE)
            val modifiedIndex = cursor.getColumnIndexOrThrow(Document.COLUMN_LAST_MODIFIED)
            BackupDirectoryDocument(
                documentUri = uri.toString(),
                name = cursor.getString(nameIndex).orEmpty(),
                size = cursor.getLong(sizeIndex).takeIf { !cursor.isNull(sizeIndex) } ?: -1L,
                modifiedAt = cursor.getLong(modifiedIndex).takeIf { !cursor.isNull(modifiedIndex) } ?: 0L
            )
        }
    }
}
