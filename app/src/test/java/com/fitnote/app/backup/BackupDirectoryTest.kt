package com.fitnote.app.backup

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class BackupDirectoryTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `scan lists only json and distinguishes compatible valid files from damaged input`() {
        val access = FakeAccess()
        access.add("valid-new", "new.json", 300, syntheticBackup("2026-12-13"))
        access.add("valid-old", "old.json", 100, syntheticBackup("2026-12-12"))
        access.add("wrong-version", "future.json", 400, syntheticBackup("2026-12-14", version = "2.0"))
        access.add("damaged", "broken.json", 350, "{not-json")
        access.addUnreadable("unreadable", "private.json", 200, "读取失败")
        access.documents += BackupDirectoryDocument("content://notes.txt", "notes.txt", 500, 500)

        val listing = BackupDirectoryManager(access).scan("content://tree")

        assertEquals("合成备份目录", listing.displayName)
        assertEquals(listOf("future.json", "broken.json", "new.json", "private.json", "old.json"), listing.files.map { it.name })
        assertTrue(listing.files.first { it.name == "new.json" }.let { it.valid && it.summary?.days == 1 })
        assertTrue(listing.files.first { it.name == "old.json" }.valid)
        assertFalse(listing.files.first { it.name == "future.json" }.valid)
        assertTrue(listing.files.first { it.name == "future.json" }.error!!.contains("1.0"))
        assertFalse(listing.files.first { it.name == "broken.json" }.valid)
        assertNull(listing.files.first { it.name == "broken.json" }.summary)
        assertEquals("读取失败", listing.files.first { it.name == "private.json" }.error)
        assertFalse(listing.files.any { it.name == "notes.txt" })
    }

    @Test
    fun `delete removes the document and refreshes the scan result`() {
        val access = FakeAccess()
        access.add("keep", "keep.json", 200, syntheticBackup("2026-12-13"))
        access.add("drop", "drop.json", 100, syntheticBackup("2026-12-12"))
        val manager = BackupDirectoryManager(access)

        manager.delete("content://tree/drop")

        assertEquals(listOf("keep.json"), manager.scan("content://tree").files.map { it.name })
        assertFalse(access.contents.containsKey("content://tree/drop"))
    }

    @Test
    fun `snapshot lists metadata without reading and inspection cache is reused`() {
        val access = FakeAccess()
        access.add("cached", "cached.json", 200, syntheticBackup("2026-12-13"))
        val manager = BackupDirectoryManager(access)

        val snapshot = manager.snapshot("content://tree")
        assertEquals(listOf("cached.json"), snapshot.documents.map { it.name })
        assertTrue(manager.cachedInspections(snapshot.documents).isEmpty())

        val inspected = manager.inspectAndCache(snapshot.documents.single())
        assertTrue(inspected.valid)
        // 清掉源内容，若再次扫描还去读文件就会失败；命中缓存则保持有效。
        access.contents.clear()
        val listing = manager.scan("content://tree")
        assertEquals("cached.json", listing.files.single().name)
        assertTrue(listing.files.single().valid)
    }

    @Test
    fun `oversized document is rejected without parsing or returning content`() {
        val access = FakeAccess()
        access.addBytes("huge", "huge.json", ByteArray(BackupDirectoryManager.MAX_BACKUP_BYTES + 1))

        val file = BackupDirectoryManager(access).scan("content://tree").files.single()

        assertFalse(file.valid)
        assertEquals(BackupDirectoryManager.TOO_LARGE, file.error)
    }

    @Test
    fun `snapshot write validates first preserves json and avoids case insensitive name collisions`() {
        val access = FakeAccess()
        val now = 1_800_000_000_000
        val existing = uniqueBackupFileName(emptySet(), now)
        access.add("existing", existing.uppercase(), 10, syntheticBackup())
        val manager = BackupDirectoryManager(access)
        val json = syntheticBackup("2026-12-13")

        val written = manager.writeSnapshot("content://tree", json, now)

        assertEquals(uniqueBackupFileName(setOf(existing.uppercase()), now), written.name)
        assertTrue(written.name.endsWith("-2.json"))
        assertArrayEquals(json.toByteArray(), access.contents.getValue(written.documentUri))
        assertEquals(json, manager.readSnapshot(written.documentUri))
        val writesBeforeInvalid = access.writeCount
        assertTrue(runCatching { manager.writeSnapshot("content://tree", "{}", now + 1) }.isFailure)
        assertEquals(writesBeforeInvalid, access.writeCount)
    }

    @Test
    fun `directory write failure propagates without changing the source snapshot`() {
        val access = FakeAccess().apply { failWrites = "磁盘已满" }
        val json = syntheticBackup()

        val error = runCatching { BackupDirectoryManager(access).writeSnapshot("content://tree", json, 1) }.exceptionOrNull()

        assertEquals("磁盘已满", error?.message)
        assertTrue(access.contents.isEmpty())
        assertEquals(json, syntheticBackup())
    }

    @Test
    fun `share file contains the complete export exactly and never overwrites an earlier share`() {
        val directory = File(temporaryFolder.root, "shares")
        val json = syntheticBackup("2026-12-13")
        val first = writeBackupShareFile(directory, json, 1_800_000_000_000)
        val second = writeBackupShareFile(directory, json, 1_800_000_000_000)

        assertEquals(json, first.readText())
        assertEquals(json, second.readText())
        assertTrue(first.name != second.name)
        assertEquals(listOf(first, second).map { it.name }.toSet(), directory.listFiles().orEmpty().map { it.name }.toSet())
    }

    @Test
    fun `invalid share input creates no temporary personal backup`() {
        val directory = File(temporaryFolder.root, "invalid-share")

        assertTrue(runCatching { writeBackupShareFile(directory, "{}", 1) }.isFailure)

        assertFalse(directory.exists())
    }

    @Test
    fun `share cleanup stays isolated from the clipboard cache`() {
        val clipboardDirectory = File(temporaryFolder.root, BACKUP_CLIPBOARD_CACHE_PATH)
        val shareDirectory = File(temporaryFolder.root, BACKUP_SHARE_CACHE_PATH)
        val json = syntheticBackup()
        val copied = writeBackupShareFile(clipboardDirectory, json, 1_800_000_000_000, maxFiles = 1)

        repeat(3) { index ->
            writeBackupShareFile(shareDirectory, json, 1_800_000_001_000 + index)
        }

        assertTrue(copied.exists())
        assertEquals(json, copied.readText())
    }

    @Test
    fun `backup text limit counts both characters and utf8 bytes`() {
        BackupTextSize.requireWithinLimit("中文", maxChars = 2, maxBytes = 6)

        val byCharacters = assertThrows(IllegalStateException::class.java) {
            BackupTextSize.requireWithinLimit("中文", maxChars = 1, maxBytes = 6)
        }
        val byBytes = assertThrows(IllegalStateException::class.java) {
            BackupTextSize.requireWithinLimit("中文", maxChars = 2, maxBytes = 5)
        }
        assertEquals(BackupDirectoryManager.TOO_LARGE, byCharacters.message)
        assertEquals(BackupDirectoryManager.TOO_LARGE, byBytes.message)
    }

    @Test
    fun `auto snapshot keeps only the newest auto files and never deletes manual backups`() {
        val access = FakeAccess()
        access.add("manual-1", "fitnote-backup-20260101-000000-000.json", 50, syntheticBackup())
        access.add("manual-2", "old-manual.json", 40, syntheticBackup())
        val manager = BackupDirectoryManager(access)
        val json = syntheticBackup("2026-12-13")
        val base = 1_800_000_000_000
        var lastWritten = ""

        repeat(12) { index ->
            val (document, _) = manager.writeAutoSnapshot("content://tree", json, base + index * 1000L)
            assertTrue(document.name.startsWith(AUTO_BACKUP_FILE_PREFIX))
            lastWritten = document.name
        }

        val names = access.documents.map { it.name }
        assertEquals(10, names.count { isAutoBackupFileName(it) })
        assertTrue(names.contains("fitnote-backup-20260101-000000-000.json"))
        assertTrue(names.contains("old-manual.json"))
        assertTrue(names.contains(lastWritten))
        val oldestAuto = "${AUTO_BACKUP_FILE_PREFIX}${java.time.format.DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss-SSS")
            .withZone(java.time.ZoneId.systemDefault())
            .format(java.time.Instant.ofEpochMilli(base))}.json"
        assertTrue(names.none { it == oldestAuto })
    }

    @Test
    fun `pruneAutoSnapshots ignores manual files even when they are older`() {
        val access = FakeAccess()
        access.add("manual-old", "fitnote-backup-20200101-000000-000.json", 1, syntheticBackup())
        repeat(3) { index ->
            access.add("auto-$index", "${AUTO_BACKUP_FILE_PREFIX}20260101-00000$index-000.json", 1, syntheticBackup())
        }
        val manager = BackupDirectoryManager(access)

        val deleted = manager.pruneAutoSnapshots("content://tree", keep = 1)

        assertEquals(2, deleted)
        val names = access.documents.map { it.name }
        assertTrue(names.contains("fitnote-backup-20200101-000000-000.json"))
        assertEquals(1, names.count { isAutoBackupFileName(it) })
        assertTrue(names.any { it == "${AUTO_BACKUP_FILE_PREFIX}20260101-000002-000.json" })
    }

    private class FakeAccess : BackupFileAccess {
        val documents = mutableListOf<BackupDirectoryDocument>()
        val contents = mutableMapOf<String, ByteArray>()
        var failWrites: String? = null
        var writeCount = 0
            private set

        fun add(id: String, name: String, modifiedAt: Long, text: String) {
            val uri = "content://tree/$id"
            documents += BackupDirectoryDocument(uri, name, text.toByteArray().size.toLong(), modifiedAt)
            contents[uri] = text.toByteArray()
        }

        fun addBytes(id: String, name: String, bytes: ByteArray) {
            val uri = "content://tree/$id"
            documents += BackupDirectoryDocument(uri, name, -1, 1)
            contents[uri] = bytes
        }

        fun addUnreadable(id: String, name: String, modifiedAt: Long, failure: String) {
            val uri = "content://tree/$id"
            documents += BackupDirectoryDocument(uri, name, 100, modifiedAt)
            contents.remove(uri)
            failures[uri] = failure
        }

        private val failures = mutableMapOf<String, String>()

        override fun persistTreePermission(treeUri: String) = true
        override fun hasWritePermission(treeUri: String) = true
        override fun treeDisplayName(treeUri: String) = "合成备份目录"
        override fun listChildren(treeUri: String) = documents.toList()
        override fun readDocument(documentUri: String): ByteArray =
            failures[documentUri]?.let(::error) ?: contents.getValue(documentUri)

        override fun writeDocument(treeUri: String, name: String, text: String): BackupDirectoryDocument {
            writeCount++
            failWrites?.let(::error)
            val document = BackupDirectoryDocument("content://tree/written-$writeCount", name, text.toByteArray().size.toLong(), 1)
            documents += document
            contents[document.documentUri] = text.toByteArray()
            return document
        }

        override fun deleteDocument(documentUri: String) {
            documents.removeAll { it.documentUri == documentUri }
            contents.remove(documentUri)
        }
    }
}

internal fun syntheticBackup(date: String? = null, version: String = "1.0"): String {
    val days = if (date == null) {
        ""
    } else {
        """"$date":{"templates":{"合成训练":{"actionOrder":["合成动作"],"actionSets":{"合成动作":1}}},"entries":{"合成动作":[{"stages":[{"reps":5,"weight":20}]}]}}"""
    }
    return """{"version":"$version","backupType":"full","data":{"fitness_actions":[{"id":"synthetic-action","name":"合成动作","categories":["chest"]}],"fitness_templates":[{"id":"synthetic-template","name":"合成训练","actionOrder":["合成动作"],"actionSets":{"合成动作":1}}],"fitness_daydata":{$days}}}"""
}
