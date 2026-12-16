package com.fitnote.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AndroidAccountProfileCache
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.AndroidSecureSessionStore
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceAccountSecurityTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun passwordRecoveryExplainsTheMaskedEmailAndOnlyResetsAfterFullVerification() {
        LocalSecurityServer().use { server ->
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            AndroidAccountSettingsStore(context).writeServerUrl(server.baseUrl)
            AndroidSecureSessionStore(context).clear()
            AndroidAccountProfileCache(context).clear()

            ActivityScenario.launch(MainActivity::class.java).use {
                compose.waitForIdle()
                compose.onNode(hasText("账号与连接") and hasClickAction()).performClick()
                waitForText("account-recovery-title", "忘记密码")
                compose.onNodeWithTag("account-recovery-username-input")
                    .performScrollTo()
                    .performTextReplacement("device_user")
                compose.onNodeWithTag("account-recovery-precheck")
                    .performScrollTo()
                    .performClick()
                waitForText("account-recovery-email-hint", "d*********@example.com")

                compose.onNodeWithTag("account-recovery-email-input")
                    .performScrollTo()
                    .performTextReplacement("device@example.com")
                compose.onNodeWithTag("account-recovery-new-password-input")
                    .performScrollTo()
                    .performTextReplacement("NewDevice1")
                compose.onNodeWithTag("account-recovery-confirm-password-input")
                    .performScrollTo()
                    .performTextReplacement("NewDevice1")
                compose.onNodeWithTag("account-recovery-submit")
                    .performScrollTo()
                    .performClick()
                waitForText("account-message", "密码已重置")

                assertEquals("device_user", server.resetUsername)
                assertEquals("device@example.com", server.resetEmail)
                assertNull(AndroidSecureSessionStore(context).read())
            }
        }
    }

    private fun waitForText(tag: String, expected: String) {
        compose.waitUntil(8_000) {
            runCatching {
                compose.onNodeWithTag(tag).assertTextContains(expected, substring = true)
            }.isSuccess
        }
    }
}

private class LocalSecurityServer : Closeable {
    private val socket = ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    @Volatile
    private var closed = false
    @Volatile
    var resetUsername: String? = null
    @Volatile
    var resetEmail: String? = null
    private val worker = thread(name = "fitnote-security-contract", isDaemon = true) {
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
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    val bodyBytes = ByteArray(contentLength)
                    var received = 0
                    while (received < contentLength) {
                        val count = input.read(bodyBytes, received, contentLength - received)
                        if (count < 0) break
                        received += count
                    }
                    val body = String(bodyBytes, StandardCharsets.UTF_8)
                    val data = when {
                        path == "/api/auth/user/forgot-password/precheck" && method == "POST" ->
                            """{"username":"device_user","maskedEmail":"d*********@example.com","emailBound":true}"""
                        path == "/api/auth/user/reset-password" && method == "POST" -> {
                            resetUsername = Regex("\"username\"\\s*:\\s*\"([^\"]+)\"")
                                .find(body)?.groupValues?.getOrNull(1)
                            resetEmail = Regex("\"email\"\\s*:\\s*\"([^\"]+)\"")
                                .find(body)?.groupValues?.getOrNull(1)
                            "null"
                        }
                        path == "/api/announce/list" -> "{}"
                        else -> null
                    }
                    val responseBody = if (data == null) {
                        """{"code":404,"message":"not found","data":null}"""
                    } else {
                        """{"code":200,"message":"success","data":$data}"""
                    }
                    respond(client, responseBody.toByteArray(StandardCharsets.UTF_8))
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

    private fun respond(client: java.net.Socket, bytes: ByteArray) {
        val head = "HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        client.getOutputStream().apply {
            write(head.toByteArray(StandardCharsets.UTF_8))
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
