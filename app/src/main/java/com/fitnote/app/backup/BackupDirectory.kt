package com.fitnote.app.backup

import com.fitnote.app.domain.BackupSummary
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupDirectoryDocument(
    val documentUri: String,
    val name: String,
    val size: Long,
    val modifiedAt: Long
)

data class BackupDirectoryFile(
    val documentUri: String,
    val name: String,
    val size: Long,
    val modifiedAt: Long,
    val valid: Boolean,
    val summary: BackupSummary? = null,
    val error: String? = null
)

data class BackupDirectoryListing(
    val displayName: String,
    val files: List<BackupDirectoryFile>
)

internal object BackupTextSize {
    const val MAX_CHARS = 30_000_000
    const val MAX_BYTES = 30_000_000
    const val TOO_LARGE = "备份文件超过 30 MB 限制"

    fun requireWithinLimit(
        text: String,
        maxChars: Int = MAX_CHARS,
        maxBytes: Int = MAX_BYTES
    ) {
        if (text.length > maxChars || utf8LengthExceeds(text, maxBytes)) error(TOO_LARGE)
    }

    private fun utf8LengthExceeds(text: String, maxBytes: Int): Boolean {
        var total = 0L
        var index = 0
        while (index < text.length) {
            val char = text[index]
            val bytes = when {
                char.code <= 0x7f -> 1
                char.code <= 0x7ff -> 2
                Character.isHighSurrogate(char) &&
                    index + 1 < text.length &&
                    Character.isLowSurrogate(text[index + 1]) -> {
                    index++
                    4
                }
                else -> 3
            }
            total += bytes
            if (total > maxBytes) return true
            index++
        }
        return false
    }
}

const val BACKUP_CLIPBOARD_CACHE_PATH = "shared_backups/clipboard"
const val BACKUP_SHARE_CACHE_PATH = "shared_backups/exports"

interface BackupFileAccess {
    /** Persists read access and returns whether the directory also grants write access. */
    fun persistTreePermission(treeUri: String): Boolean
    fun hasWritePermission(treeUri: String): Boolean
    fun treeDisplayName(treeUri: String): String
    fun listChildren(treeUri: String): List<BackupDirectoryDocument>
    fun readDocument(documentUri: String): ByteArray
    fun writeDocument(treeUri: String, name: String, text: String): BackupDirectoryDocument
    fun deleteDocument(documentUri: String)
}

class BackupDirectoryManager(private val access: BackupFileAccess) {
    // 已校验文件的缓存：以 documentUri + size + modifiedAt 判定是否可复用，
    // 避免每次扫描 / 删除 / 备份后重复读取并解析目录内所有备份 JSON。
    private val inspectedCache = HashMap<String, BackupDirectoryFile>()

    fun persistTreePermission(treeUri: String): Boolean = access.persistTreePermission(treeUri)

    fun hasWritePermission(treeUri: String): Boolean = access.hasWritePermission(treeUri)

    @Synchronized
    fun scan(treeUri: String): BackupDirectoryListing {
        val documents = access.listChildren(treeUri)
            .filter { it.name.endsWith(".json", ignoreCase = true) }
        val presentUris = documents.mapTo(mutableSetOf()) { it.documentUri }
        inspectedCache.keys.retainAll(presentUris)
        val files = documents
            .map { document ->
                val cached = inspectedCache[document.documentUri]
                if (cached != null && cached.size == document.size && cached.modifiedAt == document.modifiedAt) {
                    cached.copy(name = document.name)
                } else {
                    inspect(document).also { inspectedCache[document.documentUri] = it }
                }
            }
            .sortedWith(compareByDescending<BackupDirectoryFile> { it.modifiedAt }.thenByDescending { it.name })
        return BackupDirectoryListing(access.treeDisplayName(treeUri).ifBlank { "已选目录" }, files)
    }

    private fun inspect(document: BackupDirectoryDocument): BackupDirectoryFile {
        val parsed = runCatching {
            require(document.size <= MAX_BACKUP_BYTES) { TOO_LARGE }
            val bytes = access.readDocument(document.documentUri)
            require(bytes.size <= MAX_BACKUP_BYTES) { TOO_LARGE }
            val text = bytes.decodeToString(throwOnInvalidSequence = true)
            BackupFormat.parse(text)
        }
        return parsed.fold(
            onSuccess = { backup ->
                BackupDirectoryFile(
                    documentUri = document.documentUri,
                    name = document.name,
                    size = document.size,
                    modifiedAt = document.modifiedAt,
                    valid = true,
                    summary = backup.summary
                )
            },
            onFailure = { error ->
                BackupDirectoryFile(
                    documentUri = document.documentUri,
                    name = document.name,
                    size = document.size,
                    modifiedAt = document.modifiedAt,
                    valid = false,
                    error = error.message ?: "备份格式校验失败"
                )
            }
        )
    }

    @Synchronized
    fun writeSnapshot(treeUri: String, json: String, nowMillis: Long): BackupDirectoryDocument {
        val parsed = BackupFormat.parse(json)
        val existing = access.listChildren(treeUri)
            .asSequence()
            .filter { it.name.endsWith(".json", ignoreCase = true) }
            .mapTo(mutableSetOf()) { it.name }
        val document = access.writeDocument(treeUri, uniqueBackupFileName(existing, nowMillis), json)
        inspectedCache[document.documentUri] = BackupDirectoryFile(
            documentUri = document.documentUri,
            name = document.name,
            size = document.size,
            modifiedAt = document.modifiedAt,
            valid = true,
            summary = parsed.summary
        )
        return document
    }

    fun readSnapshot(documentUri: String): String =
        access.readDocument(documentUri).decodeToString(throwOnInvalidSequence = true)

    @Synchronized
    fun delete(documentUri: String) {
        access.deleteDocument(documentUri)
        inspectedCache.remove(documentUri)
    }

    companion object {
        const val MAX_BACKUP_BYTES = BackupTextSize.MAX_BYTES
        const val TOO_LARGE = BackupTextSize.TOO_LARGE
    }
}

private val backupNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
    .withZone(ZoneId.systemDefault())

internal fun uniqueBackupFileName(existing: Set<String>, nowMillis: Long): String {
    val base = "fitnote-backup-${backupNameFormatter.format(Instant.ofEpochMilli(nowMillis))}"
    var candidate = "$base.json"
    var suffix = 2
    while (existing.any { it.equals(candidate, ignoreCase = true) }) {
        candidate = "$base-${suffix++}.json"
    }
    return candidate
}

fun writeBackupShareFile(directory: File, json: String, nowMillis: Long, maxFiles: Int = 3): File {
    BackupFormat.parse(json)
    require(maxFiles > 0) { "分享文件保留数量必须大于零" }
    require(directory.mkdirs() || directory.isDirectory) { "无法创建临时分享目录" }
    val existing = directory.listFiles { file -> file.isFile && file.name.endsWith(".json", ignoreCase = true) }
        .orEmpty()
        .mapTo(mutableSetOf()) { it.name }
    val destination = File(directory, uniqueBackupFileName(existing, nowMillis))
    val temporary = File(directory, "${destination.name}.tmp")
    try {
        temporary.writeText(json, Charsets.UTF_8)
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = false)
            check(temporary.delete()) { "无法清理临时分享文件" }
        }
    } catch (error: Exception) {
        temporary.delete()
        destination.delete()
        throw error
    }
    directory.listFiles { file -> file.isFile && file.name.endsWith(".json", ignoreCase = true) }
        ?.sortedByDescending { it.lastModified() }
        ?.drop(maxFiles)
        ?.forEach { it.delete() }
    return destination
}
