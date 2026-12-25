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

data class BackupDirectorySnapshot(
    val displayName: String,
    val documents: List<BackupDirectoryDocument>
)

/** 本地备份列表分页结果：只校验当前页文件，[totalCount] 为目录内 JSON 总数。 */
data class BackupDirectoryPage(
    val displayName: String,
    val files: List<BackupDirectoryFile>,
    val totalCount: Int,
    val hasMore: Boolean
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

/** 自动备份文件前缀：只有以此开头的文件会被自动清理，手动保存的文件永不自动删除。 */
const val AUTO_BACKUP_FILE_PREFIX = "fitnote-auto-"
const val MANUAL_BACKUP_FILE_PREFIX = "fitnote-backup-"
const val AUTO_BACKUP_KEEP = 10
/** 本地备份页每次只读取并渲染的最新份数，避免目录文件多时一次性读取、组合全部列表行。 */
const val LOCAL_BACKUP_PAGE_SIZE = 10

fun isAutoBackupFileName(name: String): Boolean =
    name.startsWith(AUTO_BACKUP_FILE_PREFIX, ignoreCase = true) && name.endsWith(".json", ignoreCase = true)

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

private val backupFileOrder = compareByDescending<BackupDirectoryFile> { it.modifiedAt }.thenByDescending { it.name }
private val backupDocumentOrder = compareByDescending<BackupDirectoryDocument> { it.modifiedAt }.thenByDescending { it.name }

class BackupDirectoryManager(private val access: BackupFileAccess) {
    // 已校验文件的缓存：以 documentUri + size + modifiedAt 判定是否可复用。
    // 不再在切换目录时清空，而是按上限淘汰，这样在多个备份目录之间来回切换时，
    // 之前校验过的几十个备份文件可以直接命中缓存、秒开列表。
    private val inspectedCache = HashMap<String, BackupDirectoryFile>()

    fun persistTreePermission(treeUri: String): Boolean = access.persistTreePermission(treeUri)

    fun hasWritePermission(treeUri: String): Boolean = access.hasWritePermission(treeUri)

    fun displayName(treeUri: String): String = access.treeDisplayName(treeUri).ifBlank { "已选目录" }

    /** 只列目录里有哪些 JSON 文件（一次 SAF query），不做内容读取/解析，用于秒出当前目录卡片。 */
    fun snapshot(treeUri: String): BackupDirectorySnapshot {
        val documents = access.listChildren(treeUri)
            .filter { it.name.endsWith(".json", ignoreCase = true) }
        return BackupDirectorySnapshot(displayName(treeUri), documents)
    }

    /** 按列表展示顺序（修改时间倒序、同名倒序）返回目录快照，供分页校验按最新优先取页。 */
    fun sortedSnapshot(treeUri: String): BackupDirectorySnapshot {
        val snapshot = snapshot(treeUri)
        return snapshot.copy(documents = snapshot.documents.sortedWith(backupDocumentOrder))
    }

    private fun cached(document: BackupDirectoryDocument): BackupDirectoryFile? = synchronized(inspectedCache) {
        val cached = inspectedCache[document.documentUri] ?: return null
        if (cached.size != document.size || cached.modifiedAt != document.modifiedAt) return null
        cached.copy(name = document.name)
    }

    /** 已经校验过且文件未变化的条目，可先行展示。 */
    fun cachedInspections(documents: List<BackupDirectoryDocument>): List<BackupDirectoryFile> =
        documents.mapNotNull(::cached)

    fun cachedInspection(document: BackupDirectoryDocument): BackupDirectoryFile? = cached(document)

    fun inspectAndCache(document: BackupDirectoryDocument): BackupDirectoryFile {
        cached(document)?.let { return it }
        val inspected = inspect(document)
        synchronized(inspectedCache) {
            if (inspectedCache.size >= MAX_INSPECTED_CACHE) inspectedCache.clear()
            inspectedCache[document.documentUri] = inspected
        }
        return inspected
    }

    fun sortFiles(files: List<BackupDirectoryFile>): List<BackupDirectoryFile> =
        files.sortedWith(backupFileOrder)

    fun buildListing(displayName: String, files: List<BackupDirectoryFile>): BackupDirectoryListing =
        BackupDirectoryListing(displayName, sortFiles(files))

    @Synchronized
    fun scan(treeUri: String): BackupDirectoryListing {
        val snapshot = snapshot(treeUri)
        val files = snapshot.documents.map(::inspectAndCache)
        return buildListing(snapshot.displayName, files)
    }

    /** 只校验最新 [limit] 份（起始偏移 [start]）并返回分页信息，不读取其余文件内容。 */
    @Synchronized
    fun scanPage(
        treeUri: String,
        start: Int = 0,
        limit: Int = LOCAL_BACKUP_PAGE_SIZE
    ): BackupDirectoryPage {
        val snapshot = sortedSnapshot(treeUri)
        val page = snapshot.documents.drop(start).take(limit)
        val files = page.map(::inspectAndCache)
        return BackupDirectoryPage(
            displayName = snapshot.displayName,
            files = sortFiles(files),
            totalCount = snapshot.documents.size,
            hasMore = start + page.size < snapshot.documents.size
        )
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
    fun writeSnapshot(treeUri: String, json: String, nowMillis: Long): BackupDirectoryDocument =
        writeSnapshot(treeUri, json, nowMillis, MANUAL_BACKUP_FILE_PREFIX)

    @Synchronized
    private fun writeSnapshot(
        treeUri: String,
        json: String,
        nowMillis: Long,
        namePrefix: String
    ): BackupDirectoryDocument {
        val parsed = BackupFormat.parse(json)
        val existing = access.listChildren(treeUri)
            .asSequence()
            .filter { it.name.endsWith(".json", ignoreCase = true) }
            .mapTo(mutableSetOf()) { it.name }
        val document = access.writeDocument(treeUri, uniqueBackupFileName(existing, nowMillis, namePrefix), json)
        synchronized(inspectedCache) {
            inspectedCache[document.documentUri] = BackupDirectoryFile(
                documentUri = document.documentUri,
                name = document.name,
                size = document.size,
                modifiedAt = document.modifiedAt,
                valid = true,
                summary = parsed.summary
            )
        }
        return document
    }

    /**
     * 自动备份写入：文件名带 fitnote-auto- 前缀，写成功后只清理超出 [keep] 份的最旧自动文件，
     * 手动保存的文件不受影响。返回（新文件，清理数量）。
     */
    @Synchronized
    fun writeAutoSnapshot(
        treeUri: String,
        json: String,
        nowMillis: Long,
        keep: Int = AUTO_BACKUP_KEEP
    ): Pair<BackupDirectoryDocument, Int> {
        val document = writeSnapshot(treeUri, json, nowMillis, AUTO_BACKUP_FILE_PREFIX)
        val pruned = pruneAutoSnapshots(treeUri, keep)
        return document to pruned
    }

    @Synchronized
    fun pruneAutoSnapshots(treeUri: String, keep: Int = AUTO_BACKUP_KEEP): Int {
        val autoDocuments = access.listChildren(treeUri)
            .filter { isAutoBackupFileName(it.name) }
            .sortedWith(
                compareByDescending<BackupDirectoryDocument> { it.modifiedAt }
                    .thenByDescending { it.name }
            )
        val stale = autoDocuments.drop(keep.coerceAtLeast(0))
        var deleted = 0
        stale.forEach { document ->
            val removed = runCatching {
                access.deleteDocument(document.documentUri)
                true
            }.getOrDefault(false)
            if (removed) deleted++
            synchronized(inspectedCache) { inspectedCache.remove(document.documentUri) }
        }
        return deleted
    }

    fun readSnapshot(documentUri: String): String =
        access.readDocument(documentUri).decodeToString(throwOnInvalidSequence = true)

    @Synchronized
    fun delete(documentUri: String) {
        access.deleteDocument(documentUri)
        synchronized(inspectedCache) { inspectedCache.remove(documentUri) }
    }

    companion object {
        const val MAX_BACKUP_BYTES = BackupTextSize.MAX_BYTES
        const val TOO_LARGE = BackupTextSize.TOO_LARGE
        private const val MAX_INSPECTED_CACHE = 512
    }
}

private val backupNameFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")
    .withZone(ZoneId.systemDefault())

internal fun uniqueBackupFileName(
    existing: Set<String>,
    nowMillis: Long,
    prefix: String = MANUAL_BACKUP_FILE_PREFIX
): String {
    val base = "$prefix${backupNameFormatter.format(Instant.ofEpochMilli(nowMillis))}"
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
