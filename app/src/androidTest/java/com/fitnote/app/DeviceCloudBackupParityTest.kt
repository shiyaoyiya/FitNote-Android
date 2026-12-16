package com.fitnote.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.AndroidSecureSessionStore
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.cloudbackup.formatCloudBackupSize
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DeviceCloudBackupParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private data class LocalSnapshot(
        val actions: Int,
        val templates: Int,
        val days: Int,
        val entries: Int,
        val stages: Int,
        val localBackupFiles: List<Triple<String, Long, Long>>
    )

    @Test
    fun realHttpExplicitUploadFailureRetryListAndOfflineKeepLocalFactsUntouched() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = AndroidAccountSettingsStore(context)
        val sessions = AndroidSecureSessionStore(context)
        val oldServer = settings.readServerUrl()
        sessions.clear()

        LocalCloudBackupServer(failFirstUploadOnce = true).use { server ->
            try {
                login(server)
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-empty").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-backup-empty").performScrollTo()
                    .assertTextContains("云端暂无备份", substring = true)

                val db = AppDatabase.get(context)
                val before = runBlocking { snapshot(db, context) }

                compose.onNodeWithTag("cloud-backup-note").performScrollTo()
                    .performTextReplacement("设备端确认备份")
                compose.onNodeWithTag("cloud-backup-upload").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-upload-error").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-backup-upload-error").performScrollTo()
                    .assertTextContains("模拟网络中断", substring = true)
                    .assertTextContains("本地数据未改变", substring = true)
                assertEquals(before, runBlocking { snapshot(db, context) })
                assertEquals(1, server.uploadBodies.size)

                compose.onNodeWithTag("cloud-backup-retry").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-upload-result").fetchSemanticsNodeOrNull() != null &&
                        compose.onNodeWithTag("cloud-backup-record-901").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-backup-upload-result").performScrollTo()
                    .assertTextContains("上传成功", substring = true)
                    .assertTextContains(formatCloudBackupSize(server.lastUploadedSize.get()), substring = true)
                compose.onNodeWithTag("cloud-backup-record-901").performScrollTo()
                    .assertTextContains("12 个训练日 · 3 个模板 · 8 个动作 · 总容量 1234.5 kg", substring = true)
                    .assertTextContains("2026-12-15 06:30", substring = true)
                assertEquals(before, runBlocking { snapshot(db, context) })
                assertEquals(2, server.uploadBodies.size)
                assertEquals(2, server.uploadedBackupJson.size)
                assertEquals(server.uploadedBackupJson[0], server.uploadedBackupJson[1])
                val parsedUpload = BackupFormat.parse(server.uploadedBackupJson[0])
                assertTrue(parsedUpload.summary.isFull)
                assertFalse(server.uploadedBackupJson.any { it.contains("cloud-token") })
                assertTrue(server.uploadBodies.all { it.contains("设备端确认备份") })
                assertEquals("Bearer cloud-token", server.uploadAuthorization.get())

                server.close()
                compose.onNodeWithTag("cloud-backup-refresh").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-offline").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-backup-offline").performScrollTo()
                    .assertTextContains("本地训练和本地备份不受影响", substring = true)
                assertEquals(before, runBlocking { snapshot(db, context) })
            } finally {
                settings.writeServerUrl(oldServer)
                sessions.clear()
            }
        }
    }

    @Test
    fun rejectedCloudRefreshClearsEncryptedRealtimeSessionAndReturnsToLoginGuidance() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = AndroidAccountSettingsStore(context)
        val sessions = AndroidSecureSessionStore(context)
        val oldServer = settings.readServerUrl()
        sessions.clear()

        LocalCloudBackupServer().use { server ->
            try {
                login(server)
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-empty").fetchSemanticsNodeOrNull() != null
                }
                val before = runBlocking { snapshot(AppDatabase.get(context), context) }

                server.rejectAuthentication()
                compose.onNodeWithTag("cloud-backup-refresh").performScrollTo().performClick()

                compose.waitUntil(10_000) {
                    runCatching {
                        compose.onNodeWithTag("account-reason")
                            .assertTextContains("会话已失效", substring = true)
                    }.isSuccess
                }
                assertNull(sessions.read())
                compose.onNodeWithTag("account-reason").performScrollTo()
                    .assertTextContains("本地训练和本地备份未改变", substring = true)
                compose.onNodeWithTag("cloud-backup-login-guidance").performScrollTo()
                    .assertTextContains("请先在页面上方登录账号", substring = true)
                assertEquals(before, runBlocking { snapshot(AppDatabase.get(context), context) })
            } finally {
                settings.writeServerUrl(oldServer)
                sessions.clear()
            }
        }
    }

    @Test
    fun realHttpDownloadPreviewExplicitRestoreAndConfirmedDeleteKeepLocalBackupsIntact() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = AndroidAccountSettingsStore(context)
        val sessions = AndroidSecureSessionStore(context)
        val oldServer = settings.readServerUrl()
        sessions.clear()

        LocalCloudBackupServer().use { server ->
            try {
                login(server)
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-empty").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-backup-upload").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-backup-record-901").fetchSemanticsNodeOrNull() != null
                }

                compose.onNodeWithTag("cloud-backup-details-901").performScrollTo().performClick()
                compose.onNodeWithTag("cloud-backup-record-901").performScrollTo()
                    .assertTextContains("备份详情", substring = true)
                    .assertTextContains("云端记录 ID：901", substring = true)
                    .assertTextContains("版本：1.0", substring = true)
                    .assertTextContains("备份类型：完整备份", substring = true)

                val db = AppDatabase.get(context)
                val beforeRestore = runBlocking { snapshot(db, context) }
                compose.onNodeWithTag("cloud-backup-download-901").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-restore-preview").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-restore-preview").performScrollTo()
                    .assertTextContains("尚未恢复本地数据", substring = true)
                    .assertTextContains("版本 1.0", substring = true)
                assertEquals(1, server.downloadRequests.get())
                assertEquals(beforeRestore, runBlocking { snapshot(db, context) })

                compose.onNodeWithTag("cloud-restore-cancel").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-restore-preview").fetchSemanticsNodeOrNull() == null
                }
                assertEquals(beforeRestore, runBlocking { snapshot(db, context) })

                compose.onNodeWithTag("cloud-backup-download-901").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-restore-preview").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-restore-overwrite").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-restore-success").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-restore-success").performScrollTo()
                    .assertTextContains("已覆盖恢复云端备份", substring = true)
                    .assertTextContains("在一个本地事务中完成", substring = true)
                    .assertTextContains("恢复点未被删除", substring = true)
                val afterRestore = runBlocking { snapshot(db, context) }
                assertEquals(beforeRestore.localBackupFiles, afterRestore.localBackupFiles)

                compose.onNodeWithTag("cloud-backup-delete-901").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-delete-confirm").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-delete-cancel").performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-delete-confirm").fetchSemanticsNodeOrNull() == null
                }
                assertEquals(0, server.deleteRequests.get())

                compose.onNodeWithTag("cloud-backup-delete-901").performScrollTo().performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-delete-confirm").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-delete-confirm").performClick()
                compose.waitUntil(10_000) {
                    compose.onNodeWithTag("cloud-delete-success").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithTag("cloud-delete-success").performScrollTo()
                    .assertTextContains("只删除了服务端记录和云端文件", substring = true)
                    .assertTextContains("本地训练、本地导出文件与已有本地恢复点未改变", substring = true)
                assertEquals(1, server.deleteRequests.get())
                assertEquals(afterRestore.localBackupFiles, runBlocking { snapshot(db, context) }.localBackupFiles)
                assertFalse(server.hasRecord())
            } finally {
                settings.writeServerUrl(oldServer)
                sessions.clear()
            }
        }
    }

    private fun login(server: LocalCloudBackupServer) {
        compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("account-server-url").performScrollTo()
            .performTextReplacement(server.baseUrl)
        compose.onNodeWithTag("account-check-server").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            runCatching {
                compose.onNodeWithTag("account-connection").assertTextContains("在线", substring = true)
            }.isSuccess
        }
        compose.onNodeWithTag("account-username").performScrollTo()
            .performTextReplacement("cloud_user")
        compose.onNodeWithTag("account-password").performScrollTo()
            .performTextReplacement("secret1")
        compose.onNodeWithTag("account-submit").performScrollTo().performClick()
        compose.waitUntil(10_000) {
            compose.onNodeWithTag("account-authenticated").fetchSemanticsNodeOrNull() != null
        }
    }

    private suspend fun snapshot(db: AppDatabase, context: android.content.Context): LocalSnapshot {
        val dao = db.dao()
        return LocalSnapshot(
            actions = dao.actions().size,
            templates = dao.templates().size,
            days = dao.days().size,
            entries = dao.entries().size,
            stages = dao.stages().size,
            localBackupFiles = File(context.filesDir, "auto_backups")
                .listFiles()
                .orEmpty()
                .sortedBy { it.name }
                .map { Triple(it.name, it.length(), it.lastModified()) }
        )
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.fetchSemanticsNodeOrNull() =
        runCatching { fetchSemanticsNode() }.getOrNull()
}

private class LocalCloudBackupServer(
    failFirstUploadOnce: Boolean = false
) : Closeable {
    private data class Request(
        val method: String,
        val target: String,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    private data class StoredRecord(
        val id: Long,
        val fileName: String,
        val fileSize: Long
    )

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    val uploadBodies = CopyOnWriteArrayList<String>()
    val uploadedBackupJson = CopyOnWriteArrayList<String>()
    val uploadAuthorization = AtomicReference<String?>()
    val lastUploadedSize = AtomicLong(0L)
    private val failFirstUpload = AtomicBoolean(failFirstUploadOnce)
    private val rejectAuthentication = AtomicBoolean(false)
    private val record = AtomicReference<StoredRecord?>(null)
    private val lastListQuery = AtomicReference<String?>()
    val downloadRequests = AtomicLong(0L)
    val deleteRequests = AtomicLong(0L)

    fun rejectAuthentication() {
        rejectAuthentication.set(true)
    }

    fun hasRecord(): Boolean = record.get() != null

    @Volatile
    private var closed = false
    private val worker = thread(name = "fitnote-cloud-backup-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 5_000
                    val input = BufferedInputStream(client.getInputStream())
                    val request = readRequest(input) ?: return@use
                    val (status, responseBody) = route(request)
                    respond(client.getOutputStream(), status, responseBody)
                }
            } catch (_: Exception) {
                if (closed) break
            }
        }
    }

    private fun route(request: Request): Pair<Int, String> {
        val path = request.target.substringBefore('?')
        val query = request.target.substringAfter('?', "")
        if (request.method == "GET" && path.startsWith("/api/backup/download/")) {
            downloadRequests.incrementAndGet()
            val current = record.get()
            val content = uploadedBackupJson.lastOrNull()
            return if (current != null && path == "/api/backup/download/${current.id}" && content != null) {
                200 to content
            } else {
                200 to """{"code":404,"message":"备份记录不存在或已被清理","data":null}"""
            }
        }
        if (request.method == "DELETE" && path.matches(Regex("/api/backup/\\d+"))) {
            deleteRequests.incrementAndGet()
            val current = record.get()
            return if (current != null && path == "/api/backup/${current.id}") {
                record.set(null)
                200 to ok("null")
            } else {
                200 to """{"code":404,"message":"备份记录不存在或已被清理","data":null}"""
            }
        }
        return when (path) {
            "/api/announce/list" -> 200 to ok("{}")
            "/api/auth/user/login", "/api/auth/user/register" -> 200 to ok(
                """{"token":"cloud-token","expiresIn":3600,"user":{"id":9,"username":"cloud_user","emailMasked":"","emailBound":false,"avatarUrl":""}}"""
            )
            "/api/auth/refresh" -> 200 to ok("""{"token":"cloud-token","expiresIn":3600}""")
            "/api/auth/logout" -> 200 to ok("null")
            "/api/backup/list" -> {
                lastListQuery.set(query)
                val current = record.get()
                if (rejectAuthentication.get()) {
                    401 to """{"code":401,"message":"登录状态已失效","data":null}"""
                } else if (current == null) {
                    200 to ok("""{"total":0,"records":[]}""")
                } else {
                    200 to ok(
                        """{"total":1,"records":[{"id":${current.id},"fileName":"${current.fileName}","fileSize":${current.fileSize},"backupType":1,"version":"1.0","totalDays":12,"totalTemplates":3,"totalActions":8,"totalVolumeKg":1234.5,"remark":"设备端云备份","createTime":"2026-12-15T06:30:00"}]}"""
                    )
                }
            }
            "/api/backup/upload" -> {
                uploadAuthorization.set(request.headers["authorization"])
                if (rejectAuthentication.get()) {
                    return 401 to """{"code":401,"message":"登录状态已失效","data":null}"""
                }
                val bodyText = String(request.body, StandardCharsets.UTF_8)
                uploadBodies += bodyText
                val filePart = extractFilePart(request.headers["content-type"].orEmpty(), request.body)
                    ?: return 500 to """{"code":500,"message":"缺少备份文件","data":null}"""
                uploadedBackupJson += String(filePart, StandardCharsets.UTF_8)
                if (failFirstUpload.compareAndSet(true, false)) {
                    500 to """{"code":500,"message":"模拟网络中断","data":null}"""
                } else {
                    val fileName = extractFileName(request.headers["content-type"].orEmpty(), request.body)
                    val stored = StoredRecord(901, fileName, filePart.size.toLong())
                    lastUploadedSize.set(stored.fileSize)
                    record.set(stored)
                    200 to ok(
                        """{"id":901,"fileName":"${stored.fileName}","fileSize":${stored.fileSize},"backupType":1,"version":"1.0","totalDays":12,"totalTemplates":3,"totalActions":8,"totalVolumeKg":1234.5,"remark":"设备端云备份","createTime":"2026-12-15T06:30:00"}"""
                    )
                }
            }
            else -> 200 to """{"code":404,"message":"not found","data":null}"""
        }
    }

    private fun extractFilePart(contentType: String, body: ByteArray): ByteArray? {
        val boundary = contentType.substringAfter("boundary=", "").trim().trim('"')
        if (boundary.isBlank()) return null
        val delimiter = "--$boundary".toByteArray(StandardCharsets.ISO_8859_1)
        val headerEnd = "\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1)
        val start = indexOf(body, delimiter, 0)
        if (start < 0) return null
        val headersEnd = indexOf(body, headerEnd, start + delimiter.size)
        if (headersEnd < 0) return null
        val next = indexOf(body, "\r\n--$boundary".toByteArray(StandardCharsets.ISO_8859_1), headersEnd + headerEnd.size)
        if (next < 0) return null
        return body.copyOfRange(headersEnd + headerEnd.size, next)
    }

    private fun extractFileName(contentType: String, body: ByteArray): String {
        val boundary = contentType.substringAfter("boundary=", "").trim().trim('"')
        val delimiter = "--$boundary".toByteArray(StandardCharsets.ISO_8859_1)
        val start = indexOf(body, delimiter, 0)
        if (start < 0) return "fitnote_backup.json"
        val headerEnd = indexOf(body, "\r\n\r\n".toByteArray(StandardCharsets.ISO_8859_1), start + delimiter.size)
        if (headerEnd < 0) return "fitnote_backup.json"
        val headers = String(body, start, headerEnd - start, StandardCharsets.UTF_8)
        return Regex("filename=\"([^\"]+)\"").find(headers)?.groupValues?.getOrNull(1)
            ?.replace("\"", "_")
            ?: "fitnote_backup.json"
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray, from: Int): Int {
        if (needle.isEmpty()) return from
        var index = from.coerceAtLeast(0)
        val last = haystack.size - needle.size
        while (index <= last) {
            var matched = true
            for (offset in needle.indices) {
                if (haystack[index + offset] != needle[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) return index
            index++
        }
        return -1
    }

    private fun readRequest(input: InputStream): Request? {
        val requestLine = readLine(input) ?: return null
        val pieces = requestLine.split(' ')
        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readLine(input) ?: break
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
        }
        val length = headers["content-length"]?.toIntOrNull() ?: 0
        val body = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(body, offset, length - offset)
            if (read < 0) break
            offset += read
        }
        return Request(
            method = pieces.getOrElse(0) { "" },
            target = pieces.getOrElse(1) { "/" },
            headers = headers,
            body = if (offset == length) body else body.copyOf(offset)
        )
    }

    private fun readLine(input: InputStream): String? {
        val bytes = ArrayList<Byte>()
        while (true) {
            val next = input.read()
            if (next == -1) return if (bytes.isEmpty()) null else String(bytes.toByteArray(), StandardCharsets.ISO_8859_1)
            if (next == '\n'.code) return String(bytes.toByteArray(), StandardCharsets.ISO_8859_1).trimEnd('\r')
            if (next != '\r'.code) bytes.add(next.toByte())
        }
    }

    private fun respond(output: java.io.OutputStream, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        output.write(
            ("HTTP/1.1 $status ${if (status == 200) "OK" else "Error"}\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n")
                .toByteArray(StandardCharsets.UTF_8)
        )
        output.write(bytes)
        output.flush()
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""

    override fun close() {
        if (closed) return
        closed = true
        runCatching { socket.close() }
        worker.join(1_000)
    }
}
