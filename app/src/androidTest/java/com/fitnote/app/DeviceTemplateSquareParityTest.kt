package com.fitnote.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DeviceTemplateSquareParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun realServerBrowseSearchFilterDetailOfflineAndRetryPreserveRoomTemplates() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val settings = AndroidAccountSettingsStore(context)
        val oldServer = settings.readServerUrl()
        val cachePreferences = context.getSharedPreferences(
            "fitnote_template_square_cache_v1",
            Context.MODE_PRIVATE
        )
        cachePreferences.edit().clear().commit()
        val dao = AppDatabase.get(context).dao()
        val templateId = "square-preserved-template"
        val actionId = "square-preserved-action"
        runBlocking {
            dao.putAction(ActionEntity(actionId, "本地保留动作"))
            dao.putTemplate(TemplateEntity(templateId, "本地保留模板", "#112233", 99))
            dao.putTemplateAction(TemplateActionEntity(templateId, actionId, 0, 4))
        }
        val localTemplates = runBlocking { dao.templates() }
        val localTemplateActions = runBlocking { dao.templateActions() }
        LocalTemplateSquareServer().use { server ->
            try {
                settings.writeServerUrl(server.baseUrl)
                server.fail.set(true)
                server.delayMillis.set(2_000)
                compose.onNode(hasText("我的") and hasClickAction()).performClick()
                compose.onNodeWithTag("template-square-entry").performScrollTo().performClick()
                waitForTag("square-loading")
                waitForTag("square-error")
                compose.onNodeWithText("模板广场加载失败").assertExists()
                server.fail.set(false)
                server.delayMillis.set(0)
                compose.onNodeWithTag("square-error-retry").performClick()
                waitForTag("square-item-101")
                waitForTag("square-tag-dropdown")
                // 排序固定为热门度，页面不再出现搜索按钮、刷新、排序切换与本机收藏入口。
                assertTrue(server.lastListTarget.get().orEmpty().contains("sort=hot"))
                listOf(
                    "square-search-submit",
                    "square-refresh",
                    "square-sort-hot",
                    "square-sort-latest",
                    "square-view-favorites"
                ).forEach { removedTag ->
                    compose.onAllNodesWithTag(removedTag).assertCountEquals(0)
                }

                compose.onNodeWithTag("square-list")
                    .performScrollToNode(hasTestTag("square-load-more"))
                compose.onNodeWithTag("square-load-more").performClick()
                waitForTag("square-item-103")
                compose.onAllNodesWithTag("square-item-102").assertCountEquals(1)

                compose.onNodeWithTag("square-tag-dropdown").performClick()
                compose.onNodeWithTag("square-tag-2").performClick()
                waitUntil {
                    server.lastListTarget.get().orEmpty().contains("tagId=2") &&
                        compose.onAllNodesWithTag("square-item-101").fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithTag("square-item-102").assertExists()

                compose.onNodeWithTag("square-tag-dropdown").performClick()
                compose.onNodeWithTag("square-tag-all").performClick()
                compose.onNodeWithTag("square-search-input").performTextReplacement("完全不存在的动作")
                compose.onNodeWithTag("square-search-input").performImeAction()
                waitForTag("square-empty")
                compose.onNodeWithText("没有找到匹配的模板").assertExists()

                compose.onNodeWithTag("square-search-input").performTextReplacement("卧推")
                compose.onNodeWithTag("square-search-input").performImeAction()
                waitUntil {
                    server.lastListTarget.get().orEmpty().contains("keyword=") &&
                        countNodes("square-item-101") == 1 &&
                        countNodes("square-item-102") == 0 &&
                        countNodes("square-item-103") == 0
                }
                // 有搜索词时清除按钮出现在搜索框内部，点击即清空且不加回按钮。
                waitForTag("square-search-clear")
                assertEquals(7, server.currentViews101)

                compose.onNodeWithTag("square-item-101").performClick()
                waitForTag("square-detail")
                waitForTag("square-detail-action-1")
                compose.onNodeWithTag("square-detail-author")
                    .assertTextContains("作者：教练甲", substring = true)
                compose.onNodeWithTag("square-detail-description")
                    .assertTextContains("胸部训练说明", substring = true)
                compose.onNodeWithTag("square-detail-tags")
                    .assertTextContains("胸部", substring = true)
                compose.onNodeWithTag("square-detail-counts")
                    .assertTextContains("下载 9", substring = true)
                compose.onNodeWithTag("square-detail-counts")
                    .assertTextContains("浏览 ", substring = true)
                compose.onNodeWithTag("square-detail-sets")
                    .assertTextContains("目标组数合计 8", substring = true)
                compose.onNodeWithTag("square-detail-action-0")
                    .assertTextContains("哑铃卧推", substring = true)
                    .assertTextContains("4 组", substring = true)
                compose.onNodeWithTag("square-detail-action-1")
                    .assertTextContains("哑铃飞鸟", substring = true)
                assertEquals(8, server.currentViews101)
                compose.onNodeWithTag("square-detail-close").performClick()
                compose.waitForIdle()

                // 静默刷新失败不打扰：切到本地模板再切回，后台刷新失败但列表原样保留，无错误/缓存横幅。
                server.fail.set(true)
                val listCallsBefore = server.listCalls.get()
                compose.onNodeWithTag("template-tab-0").performClick()
                waitForTag("template-local-list")
                compose.onNodeWithTag("template-tab-1").performClick()
                waitForTag("square-item-101")
                waitUntil { server.listCalls.get() > listCallsBefore }
                compose.waitForIdle()
                compose.onNodeWithTag("square-item-101").assertExists()
                compose.onAllNodesWithTag("square-cache-banner").assertCountEquals(0)
                compose.onAllNodesWithTag("square-error").assertCountEquals(0)

                // 主动搜索失败时走离线缓存横幅：已有该查询缓存 → 列表仍可见，横幅带重试刷新。
                compose.onNodeWithTag("square-search-input").performTextReplacement("卧推")
                compose.onNodeWithTag("square-search-input").performImeAction()
                waitForTag("square-cache-banner")
                compose.onNodeWithTag("square-item-101").assertExists()
                server.fail.set(false)
                compose.onNodeWithTag("square-cache-retry").performClick()
                waitUntil {
                    countNodes("square-cache-banner") == 0 &&
                        countNodes("square-error") == 0 &&
                        countNodes("square-item-101") == 1
                }
                compose.onNodeWithTag("square-item-101").assertExists()

                // 服务彻底断开后再切走切回：静默刷新失败不弹错，列表保持原样。
                server.close()
                compose.onNodeWithTag("template-tab-0").performClick()
                waitForTag("template-local-list")
                compose.onNodeWithTag("template-tab-1").performClick()
                waitForTag("square-item-101")
                compose.waitForIdle()
                compose.onNodeWithTag("square-item-101").assertExists()
                compose.onAllNodesWithTag("square-error").assertCountEquals(0)

                assertEquals(localTemplates, runBlocking { dao.templates() })
                assertEquals(localTemplateActions, runBlocking { dao.templateActions() })
                assertTrue(runBlocking { dao.templates() }.any { it.id == templateId })
            } finally {
                settings.writeServerUrl(oldServer)
                cachePreferences.edit().clear().commit()
            }
        }
    }

    private fun waitForTag(tag: String) {
        waitUntil { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun countNodes(tag: String): Int =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun waitUntil(condition: () -> Boolean) {
        compose.waitUntil(10_000, condition)
    }
}

private class LocalTemplateSquareServer : Closeable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl: String = "http://127.0.0.1:${socket.localPort}"
    val fail = AtomicBoolean(false)
    val delayMillis = AtomicLong(0)
    val lastListTarget = AtomicReference<String?>()
    val listCalls = AtomicInteger(0)
    private val views101 = AtomicInteger(7)
    private val views102 = AtomicInteger(3)
    private val views103 = AtomicInteger(1)
    val currentViews101: Int get() = views101.get()

    @Volatile
    private var closed = false

    private val worker = thread(name = "fitnote-template-square-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 3_000
                    val input = BufferedInputStream(client.getInputStream())
                    val requestLine = readLine(input).orEmpty()
                    val target = requestLine.split(' ').getOrNull(1).orEmpty()
                    val path = target.substringBefore('?')
                    val query = target.substringAfter('?', "")
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                    }
                    if (path == "/api/template/square/page") {
                        listCalls.incrementAndGet()
                        lastListTarget.set(query)
                    }
                    val (status, body) = if (fail.get() && path.startsWith("/api/template/")) {
                        500 to """{"code":500,"message":"模板广场服务维护中","data":null}"""
                    } else {
                        route(path, parseQuery(query))
                    }
                    val delay = delayMillis.get()
                    if (delay > 0) Thread.sleep(delay)
                    respond(client.getOutputStream(), status, body)
                }
            } catch (_: Exception) {
                if (closed) break
            }
        }
    }

    private fun route(path: String, query: Map<String, String>): Pair<Int, String> = when (path) {
        "/api/template/tag/list" -> 200 to ok(
            """[{"id":1,"name":"胸部","color":"#f00"},{"id":2,"name":"腿部","color":"#0f0"}]"""
        )
        "/api/template/square/page" -> {
            val all = query["size"] == "50"
            val records = when {
                query["keyword"] == "卧推" -> listOf(squareRecord101())
                query["keyword"] == "完全不存在的动作" -> emptyList()
                query["tagId"] == "2" -> listOf(squareRecord102())
                all -> listOf(squareRecord101(), squareRecord102(), squareRecord103())
                query["page"] == "2" -> listOf(squareRecord102(), squareRecord103())
                else -> listOf(squareRecord101(), squareRecord102())
            }
            val total = when {
                query["keyword"] == "卧推" -> 1
                query["keyword"] == "完全不存在的动作" -> 0
                query["tagId"] == "2" -> 1
                query["page"] == "2" -> 2
                all -> 3
                else -> 3
            }
            val body = """{"total":$total,"records":[${records.joinToString(",")}]}"""
            200 to ok(body)
        }
        "/api/template/square/101" -> {
            val views = views101.incrementAndGet()
            val data = squareRecord101(views).dropLast(1) +
                ""","templateData":"{\"actions\":[\"哑铃卧推\",\"哑铃飞鸟\"],\"actionSets\":{\"哑铃卧推\":4,\"哑铃飞鸟\":4}}"}"""
            200 to ok(data)
        }
        "/api/template/square/102" -> {
            val views = views102.incrementAndGet()
            val data = squareRecord102(views).dropLast(1) +
                ""","templateData":"{\"actions\":[{\"name\":\"杠铃深蹲\",\"sets\":5}]}"}"""
            200 to ok(data)
        }
        "/api/template/square/103" -> {
            val views = views103.incrementAndGet()
            val data = squareRecord103(views).dropLast(1) +
                ""","templateData":"{\"actions\":[{\"name\":\"卷腹\",\"sets\":3}]}"}"""
            200 to ok(data)
        }
        else -> 404 to """{"code":404,"message":"模板不存在或已下架","data":null}"""
    }

    private fun squareRecord101(views: Int = 7) =
        """{"id":101,"name":"上肢推","description":"胸部训练说明","coverColor":"#379bff","actionCount":2,"totalSets":8,"isOfficial":1,"sortWeight":5,"viewCount":$views,"collectCount":2,"downloadCount":9,"createTime":"2026-12-15T06:00:00","userName":"教练甲","tags":[{"id":1,"name":"胸部","color":"#f00"}]}"""

    private fun squareRecord102(views: Int = 3) =
        """{"id":102,"name":"下肢日","description":"腿部训练","coverColor":"#52c41a","actionCount":1,"totalSets":5,"isOfficial":0,"sortWeight":2,"viewCount":$views,"collectCount":0,"downloadCount":4,"createTime":"2026-12-14T06:00:00","userName":"教练乙","tags":[{"id":2,"name":"腿部","color":"#0f0"}]}"""

    private fun squareRecord103(views: Int = 1) =
        """{"id":103,"name":"核心稳定","description":"核心训练","coverColor":"#faad14","actionCount":1,"totalSets":3,"isOfficial":0,"sortWeight":1,"viewCount":$views,"collectCount":0,"downloadCount":1,"createTime":"2026-12-13T06:00:00","userName":"教练丙","tags":[{"id":3,"name":"核心","color":"#00f"}]}"""

    override fun close() {
        if (closed) return
        closed = true
        runCatching { socket.close() }
        worker.join(1_000)
    }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split('&').filter { it.isNotBlank() }.associate { pair ->
            val (key, value) = pair.split('=', limit = 2)
            URLDecoder.decode(key, StandardCharsets.UTF_8) to
                URLDecoder.decode(value, StandardCharsets.UTF_8)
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
