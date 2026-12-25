package com.fitnote.app

import android.util.Base64
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AccountProfile
import com.fitnote.app.account.AccountRepository
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.AndroidAccountProfileCache
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.AndroidSecureSessionStore
import com.fitnote.app.account.AvatarUpload
import com.fitnote.app.account.HttpAccountApi
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceAccountProfileTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun profileAndAvatarSurviveOfflineEncryptedAndLogoutRemovesThem() = runBlocking {
        LocalProfileServer().use { server ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val settings = AndroidAccountSettingsStore(context)
            val sessions = AndroidSecureSessionStore(context)
            val cache = AndroidAccountProfileCache(context)
            settings.writeServerUrl(server.baseUrl)
            sessions.clear()
            cache.clear()
            sessions.write(session(server.baseUrl))
            val repository = AccountRepository(
                HttpAccountApi(), settings, sessions, profileCache = cache
            )

            repository.restoreSession()
            repository.refreshProfile()

            val fresh = repository.state.value.profile!!
            assertFalse(fresh.isCached)
            assertEquals("铁人", fresh.profile.nickname)
            assertArrayEquals(pngBytes(), fresh.avatarBytes)

            repository.updateNickname("设备昵称")
            assertEquals("设备昵称", repository.state.value.profile!!.profile.nickname)
            assertEquals("设备昵称", cache.read(server.baseUrl, "9")!!.profile.nickname)

            repository.uploadAvatar(AvatarUpload(pngBytes(), "image/png", "avatar.png"))
            assertEquals("/avatars/new.png", repository.state.value.profile!!.profile.avatarUrl)
            assertArrayEquals(pngBytes(), repository.state.value.profile!!.avatarBytes)
            assertEquals("/avatars/new.png", sessions.read()!!.user.avatarUrl)

            val directory = java.io.File(context.filesDir, "account_profile_cache")
            val ciphertext = directory.listFiles()!!.joinToString("") { it.readBytes().toString(Charsets.ISO_8859_1) }
            assertFalse(ciphertext.contains("设备昵称"))
            assertFalse(ciphertext.contains(pngBytes().toString(Charsets.ISO_8859_1)))

            server.close()
            repository.refreshProfile()
            val offline = repository.state.value.profile!!
            assertTrue(offline.isCached)
            assertEquals("设备昵称", offline.profile.nickname)
            assertArrayEquals(pngBytes(), offline.avatarBytes)
            assertTrue(repository.state.value.message!!.contains("缓存"))

            repository.logout()
            assertNull(repository.state.value.profile)
            assertNull(cache.read(server.baseUrl, "9"))
            assertNull(sessions.read())
        }
    }

    @Test
    fun accountScreenShowsConfirmedProfileLocalTotalsAndCachedAvatarOffline() {
        LocalProfileServer().use { server ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val settings = AndroidAccountSettingsStore(context)
            val sessions = AndroidSecureSessionStore(context)
            val cache = AndroidAccountProfileCache(context)
            settings.writeServerUrl(server.baseUrl)
            sessions.clear()
            cache.clear()
            sessions.write(session(server.baseUrl))
            runBlocking {
                val repository = AccountRepository(
                    HttpAccountApi(), settings, sessions, profileCache = cache
                )
                repository.restoreSession()
                repository.refreshProfile()
                assertFalse(repository.state.value.profile!!.isCached)
            }

            val db = AppDatabase.get(context)
            val dao = db.dao()
            runBlocking {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearActions()
                dao.putActions(listOf(ActionEntity("profile-bench", "卧推")))
                dao.putDays(listOf(DayEntity(LocalDate.now().toString())))
                val entry = EntryEntity(
                    "profile-entry", LocalDate.now().toString(), actionId = "profile-bench",
                    position = 0, type = "NORMAL"
                )
                dao.putEntries(listOf(entry))
                dao.putStages(listOf(StageEntity("profile-stage", entry.id, 0, 5, 10.0)))
            }

            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                compose.waitForIdle()
                compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
                waitForTagText("account-profile-source", "已与服务器同步")
                compose.onNodeWithTag("account-profile-nickname").assertTextContains("铁人", substring = true)
                compose.onNodeWithTag("account-profile-email").assertTextContains("t***@example.com", substring = true)
                compose.onNodeWithTag("account-profile-registered")
                    .assertTextContains("2026-01-02 03:04:05", substring = true)
                compose.onNodeWithTag("account-profile-training-totals")
                    .assertTextContains("累计训练 1 天 · 50 kg", substring = true)
                compose.onNodeWithTag("account-profile-avatar").fetchSemanticsNode()

                server.close()
                scenario.recreate()
                compose.waitForIdle()
                compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
                waitForTagText("account-profile-source", "离线缓存")
                compose.onNodeWithTag("account-profile-nickname").assertTextContains("铁人", substring = true)
                compose.onNodeWithTag("account-profile-avatar").fetchSemanticsNode()

                compose.onNodeWithTag("account-logout").performScrollTo().performClick()
                compose.waitForIdle()
                assertNull(cache.read(server.baseUrl, "9"))
                assertNull(sessions.read())
            }
        }
    }

    private fun waitForTagText(tag: String, expected: String) {
        compose.waitUntil(8_000) {
            runCatching {
                compose.onNodeWithTag(tag).assertTextContains(expected, substring = true)
            }.isSuccess
        }
    }

    private fun session(serverUrl: String) = AccountSession(
        serverUrl = serverUrl,
        accessToken = "device-profile-token",
        refreshToken = "device-profile-token",
        expiresAtMillis = Long.MAX_VALUE,
        user = AccountUser(id = "9", username = "device_user")
    )

    private fun pngBytes(): ByteArray = Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
        Base64.DEFAULT
    )
}

private class LocalProfileServer : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    @Volatile
    private var closed = false
    @Volatile
    private var nickname = "铁人"
    @Volatile
    private var avatarUrl = "/avatars/avatar.png"
    private val png = Base64.decode(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=",
        Base64.DEFAULT
    )
    private val worker = thread(name = "fitnote-profile-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 3_000
                    val input = BufferedInputStream(client.getInputStream())
                    val requestLine = readLine(input).orEmpty()
                    val parts = requestLine.split(' ')
                    val method = parts.getOrNull(0).orEmpty()
                    val path = parts.getOrNull(1).orEmpty().substringBefore('?')
                    var contentLength = 0
                    val headers = mutableListOf<String>()
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                        headers += header
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    val requestBody = ByteArray(contentLength)
                    var received = 0
                    while (received < contentLength) {
                        val count = input.read(requestBody, received, contentLength - received)
                        if (count < 0) break
                        received += count
                    }
                    if (path == "/avatars/avatar.png") {
                        respond(client, "image/png", png)
                    } else {
                        val data = when {
                            path == "/api/user/profile" && method == "PUT" -> {
                                val requested = Regex("\"nickname\"\\s*:\\s*\"([^\"]+)\"")
                                    .find(String(requestBody, StandardCharsets.UTF_8))?.groupValues?.getOrNull(1)
                                if (requested != null) nickname = requested
                                profileJson()
                            }
                            path == "/api/user/avatar" && method == "POST" -> {
                                avatarUrl = "/avatars/new.png"
                                "\"/avatars/new.png\""
                            }
                            path == "/api/announce/list" -> "{}"
                            path == "/api/auth/user/register" || path == "/api/auth/user/login" ->
                                """{"token":"device-profile-token","expiresIn":3600,"user":{"id":9,"username":"device_user","emailMasked":"","emailBound":false}}"""
                            path == "/api/user/profile" -> profileJson()
                            path == "/api/auth/logout" -> "null"
                            else -> null
                        }
                        if (data == null) {
                            respond(client, "application/json", """{"code":404,"message":"not found","data":null}""".toByteArray())
                        } else {
                            respond(
                                client,
                                "application/json",
                                """{"code":200,"message":"success","data":$data,"timestamp":1}""".toByteArray(StandardCharsets.UTF_8)
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                if (!closed) continue
            }
        }
    }

    private fun profileJson(): String =
        """{"id":9,"username":"device_user","nickname":"$nickname","avatarUrl":"$avatarUrl","emailMasked":"t***@example.com","emailBound":true,"registerTime":"2026-01-02T03:04:05"}"""

    override fun close() {
        closed = true
        runCatching { socket.close() }
        worker.join(1_000)
    }

    private fun respond(client: java.net.Socket, contentType: String, bytes: ByteArray) {
        val response = "HTTP/1.1 200 OK\r\nContent-Type: $contentType\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        client.getOutputStream().apply {
            write(response.toByteArray(StandardCharsets.UTF_8))
            write(bytes)
            flush()
        }
    }

    private fun readLine(input: InputStream): String? {
        val bytes = ArrayList<Byte>()
        while (true) {
            val next = input.read()
            if (next == -1) return if (bytes.isEmpty()) null else String(bytes.toByteArray())
            if (next == '\n'.code) return String(bytes.toByteArray()).trimEnd('\r')
            if (next != '\r'.code) bytes.add(next.toByte())
        }
    }
}
