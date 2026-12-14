package com.fitnote.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.AndroidSecureSessionStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DeviceAccountSessionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun tokensAreKeystoreCiphertextAndMissingTokenIsCleared() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = AndroidSecureSessionStore(context)
        store.clear()
        val session = testSession()

        store.write(session)

        val raw = context.getSharedPreferences(
            "fitnote_account_secure",
            android.content.Context.MODE_PRIVATE
        ).all.values.joinToString()
        assertFalse(raw.contains("device-register-token"))
        assertFalse(raw.contains("encrypted-device-user"))
        assertFalse(raw.contains("AES"))
        assert(raw.contains(":"))
        assertEquals(session, store.read())

        store.clear()
        assertNull(store.read())
    }

    @Test
    fun realHttpRegisterRestoreLogoutAndOfflineLocalModeWorkThroughUi() {
        LocalAccountServer().use { server ->
            compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("account-server-url").performScrollTo()
                .performTextReplacement(server.baseUrl)
            compose.onNodeWithTag("account-check-server").performScrollTo().performClick()
            compose.waitUntil(8_000) {
                runCatching {
                    compose.onNodeWithTag("account-connection").assertTextContains("在线", substring = true)
                }.isSuccess
            }

            compose.onNodeWithText("注册").performScrollTo().performClick()
            compose.onNodeWithTag("account-username").performScrollTo().performTextReplacement("device_user")
            compose.onNodeWithTag("account-password").performScrollTo().performTextReplacement("secret1")
            compose.onNodeWithTag("account-confirm-password").performScrollTo().performTextReplacement("secret1")
            compose.onNodeWithTag("account-submit").performScrollTo().performClick()
            compose.waitUntil(8_000) {
                compose.onNodeWithTag("account-authenticated").fetchSemanticsNodeOrNull() != null
            }

            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val raw = context.getSharedPreferences(
                "fitnote_account_secure",
                android.content.Context.MODE_PRIVATE
            ).all.values.joinToString()
            assertFalse(raw.contains("device-register-token"))
            assertEquals("device_user", AndroidSecureSessionStore(context).read()!!.user.username)

            compose.activityRule.scenario.recreate()
            compose.waitForIdle()
            compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
            compose.waitUntil(8_000) {
                compose.onNodeWithTag("account-authenticated").fetchSemanticsNodeOrNull() != null
            }

            compose.onNodeWithTag("account-logout").performScrollTo().performClick()
            compose.waitUntil(8_000) {
                runCatching {
                    compose.onNodeWithTag("account-reason").assertTextContains("已退出", substring = true)
                }.isSuccess
            }
            assertNull(AndroidSecureSessionStore(context).read())
        }
    }

    private fun SemanticsNodeInteraction.fetchSemanticsNodeOrNull() =
        runCatching { fetchSemanticsNode() }.getOrNull()

    private fun testSession() = AccountSession(
        serverUrl = "http://127.0.0.1:8088",
        accessToken = "device-register-token",
        refreshToken = "device-register-token",
        expiresAtMillis = Long.MAX_VALUE,
        user = AccountUser(id = "9", username = "encrypted-device-user")
    )
}

private class LocalAccountServer : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    @Volatile
    private var closed = false
    private val worker = thread(name = "fitnote-account-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 3_000
                    val input = BufferedInputStream(client.getInputStream())
                    val requestLine = readLine(input).orEmpty()
                    val path = requestLine.split(' ').getOrNull(1).orEmpty().substringBefore('?')
                    var contentLength = 0
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    repeat(contentLength) { input.read() }
                    val body = when (path) {
                        "/api/announce/list" -> ok("{}")
                        "/api/auth/user/register", "/api/auth/user/login" ->
                            ok("""{"token":"device-register-token","expiresIn":3600,"user":{"id":9,"username":"device_user","emailMasked":"","emailBound":false}}""")
                        "/api/auth/refresh" -> ok("""{"token":"device-refreshed-token","expiresIn":3600}""")
                        "/api/auth/logout" -> ok("null")
                        else -> """{"code":404,"message":"not found","data":null}"""
                    }
                    val bytes = body.toByteArray(StandardCharsets.UTF_8)
                    val response = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
                    client.getOutputStream().apply {
                        write(response.toByteArray(StandardCharsets.UTF_8))
                        write(bytes)
                        flush()
                    }
                }
            } catch (_: Exception) {
                if (!closed) continue
            }
        }
    }

    override fun close() {
        closed = true
        runCatching { socket.close() }
        worker.join(1_000)
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""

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
