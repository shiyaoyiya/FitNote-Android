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

interface BackupFileAccess {
    /** Persists read access and returns whether the directory also grants write access. */
    fun persistTreePermission(treeUri: String): Boolean
    fun hasWritePermission(treeUri: String): Boolean
    fun treeDisplayName(treeUri: String): String
    fun listChildren(treeUri: String): List<BackupDirectoryDocument>
    fun readDocument(documentUri: String): ByteArray
    fun writeDocument(treeUri: String, name: String, text: String): BackupDirectoryDocument
}

class BackupDirectoryManager(private val access: BackupFileAccess) {
    fun persistTreePermission(treeUri: String): Boolean = access.persistTreePermission(treeUri)

    fun hasWritePermission(treeUri: String): Boolean = access.hasWritePermission(treeUri)

    fun scan(treeUri: String): BackupDirectoryListing {
        val files = access.listChildren(treeUri)
            .asSequence()
            .filter { it.name.endsWith(".json", ignoreCase = true) }
            .map(::inspect)
            .sortedWith(compareByDescending<BackupDirectoryFile> { it.modifiedAt }.thenByDescending { it.name })
            .toList()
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

    fun writeSnapshot(treeUri: String, json: String, nowMillis: Long): BackupDirectoryDocument {
        BackupFormat.parse(json)
        val existing = access.listChildren(treeUri)
            .asSequence()
            .filter { it.name.endsWith(".json", ignoreCase = true) }
            .mapTo(mutableSetOf()) { it.name }
        return access.writeDocument(treeUri, uniqueBackupFileName(existing, nowMillis), json)
    }

    fun readSnapshot(documentUri: String): String =
        access.readDocument(documentUri).decodeToString(throwOnInvalidSequence = true)

    companion object {
        const val MAX_BACKUP_BYTES = 30_000_000
        const val TOO_LARGE = "备份文件超过 30 MB 限制"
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
