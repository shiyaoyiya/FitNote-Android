package com.fitnote.app

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AndroidAccountSettingsStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DeviceAnnouncementParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun realHttpTabsPaginationDetailWritebackAndOfflineCacheWorkThroughUi() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = AndroidAccountSettingsStore(context)
        val oldServer = settings.readServerUrl()
        context.getSharedPreferences("fitnote_announcement_cache_v1", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
        LocalAnnouncementServer().use { server ->
            try {
                settings.writeServerUrl(server.baseUrl)
                compose.onNode(hasText("公告") and hasClickAction()).performClick()
                compose.waitUntil(8_000) {
                    compose.onNodeWithTag("announcement-item-101").fetchSemanticsNodeOrNull() != null
                }

                compose.onNodeWithTag("announcement-item-101").performClick()
                compose.waitUntil(8_000) {
                    runCatching {
                        compose.onNodeWithTag("announcement-detail-views")
                            .assertTextContains("浏览次数 8", substring = true)
                    }.isSuccess
                }
                compose.onNodeWithTag("announcement-detail-views")
                    .assertTextContains("已浏览", substring = true)
                compose.onNodeWithTag("announcement-detail-content")
                    .assertTextContains("完整维护说明", substring = true)
                compose.onNodeWithText("关闭").performClick()
                compose.waitForIdle()
                compose.onNodeWithText("浏览 8").assertExists()
                assertTrue(compose.onAllNodesWithText("已浏览").fetchSemanticsNodes().isNotEmpty())

                compose.onNodeWithTag("announcement-list")
                    .performScrollToNode(hasTestTag("announcement-load-more"))
                compose.onNodeWithTag("announcement-load-more").performClick()
                compose.waitUntil(8_000) {
                    runCatching {
                        compose.onNodeWithText("已显示全部 3 条公告").assertExists()
                    }.isSuccess
                }
                assertTrue(server.lastQuery.get().orEmpty().contains("page=2&size=10"))

                compose.onNodeWithTag("announcement-tab-system").performClick()
                compose.waitUntil(8_000) {
                    compose.onNodeWithTag("announcement-item-201").fetchSemanticsNodeOrNull() != null
                }
                assertTrue(server.lastQuery.get().orEmpty().contains("type=1"))

                server.close()
                compose.onNodeWithTag("announcement-refresh").performClick()
                compose.waitUntil(8_000) {
                    compose.onNodeWithTag("announcement-cache-banner").fetchSemanticsNodeOrNull() != null
                }
                compose.onNodeWithText("当前显示缓存，不是实时公告").assertExists()
                compose.onNodeWithTag("announcement-item-201").assertExists()
            } finally {
                settings.writeServerUrl(oldServer)
                context.getSharedPreferences("fitnote_announcement_cache_v1", android.content.Context.MODE_PRIVATE)
                    .edit().clear().commit()
            }
        }
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.fetchSemanticsNodeOrNull() =
        runCatching { fetchSemanticsNode() }.getOrNull()
}

private class LocalAnnouncementServer : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    val lastQuery = AtomicReference<String?>()

    @Volatile
    private var closed = false

    private val worker = thread(name = "fitnote-announcement-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 3_000
                    val input = BufferedInputStream(client.getInputStream())
                    val requestLine = readLine(input).orEmpty()
                    val target = requestLine.split(' ').getOrNull(1).orEmpty()
                    val path = target.substringBefore('?')
                    val query = target.substringAfter('?', "")
                    lastQuery.set(query)
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                    }
                    val (status, body) = when (path) {
                        "/api/announce/list" -> when {
                            query.contains("type=1") -> 200 to ok(
                                """{"total":1,"records":[{"id":201,"title":"系统维护","content":"维护内容\n第二行","type":1,"typeText":"系统公告","priority":0,"viewCount":2,"publishTime":"2026-12-15T07:00:00"}]}"""
                            )
                            query.contains("page=2") -> 200 to ok(
                                """{"total":3,"records":[{"id":102,"title":"第二公告","content":"重复卡不应出现","type":2,"priority":0,"viewCount":1},{"id":103,"title":"第三公告","content":"分页新内容","type":3,"priority":0,"viewCount":3}]}"""
                            )
                            else -> 200 to ok(
                                """{"total":3,"records":[{"id":101,"title":"置顶维护公告","content":"完整维护说明\n第二行","type":1,"typeText":"系统公告","priority":1,"viewCount":7,"publishTime":"2026-12-15T06:00:00","publishAdminName":"FitNote 管理员"},{"id":102,"title":"第二公告","content":"第二公告摘要","type":2,"typeText":"活动通知","priority":0,"viewCount":1}]}"""
                            )
                        }
                        "/api/announce/101" -> 200 to ok(
                            """{"id":101,"title":"置顶维护公告","content":"完整维护说明\n第二行","type":1,"typeText":"系统公告","priority":1,"viewCount":8,"publishTime":"2026-12-15T06:00:00","publishAdminName":"FitNote 管理员"}"""
                        )
                        else -> 200 to """{"code":404,"message":"公告不存在或已下架","data":null}"""
                    }
                    respond(client.getOutputStream(), status, body)
                }
            } catch (_: Exception) {
                if (closed) break
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { socket.close() }
        worker.join(1_000)
    }

    private fun respond(output: java.io.OutputStream, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val reason = if (status == 200) "OK" else "Error"
        output.write(
            ("HTTP/1.1 $status $reason\r\nContent-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\nConnection: close\r\n\r\n").toByteArray(StandardCharsets.UTF_8)
        )
        output.write(bytes)
        output.flush()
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
