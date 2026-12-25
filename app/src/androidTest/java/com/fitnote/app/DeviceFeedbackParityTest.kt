package com.fitnote.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.AndroidSecureSessionStore
import com.fitnote.app.account.SessionState
import com.fitnote.app.feedback.FeedbackScreen
import com.fitnote.app.feedback.FeedbackSubmitState
import com.fitnote.app.feedback.FeedbackUiState
import com.fitnote.app.ui.theme.FitNoteTheme
import com.google.gson.JsonParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

@RunWith(AndroidJUnit4::class)
class DeviceFeedbackParityTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    private var server: LocalFeedbackServer? = null

    @Before
    fun clearAccountState() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AndroidSecureSessionStore(context).clear()
        context.getSharedPreferences("fitnote_account_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
        app.activityRule.scenario.recreate()
        app.waitForIdle()
    }

    @After
    fun cleanup() {
        server?.close()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AndroidSecureSessionStore(context).clear()
        context.getSharedPreferences("fitnote_account_preferences", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun realHttpAccountSubmitPaginatedMineAndOfficialReplyWorkThroughUi() {
        val local = LocalFeedbackServer().also { server = it }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        com.fitnote.app.account.AndroidAccountSettingsStore(context).writeServerUrl(local.baseUrl)
        app.activityRule.scenario.recreate()
        app.waitForIdle()
        app.onNode(hasText("账号与连接") and hasClickAction()).performClick()
        app.waitForIdle()
        app.onNodeWithText("注册").performScrollTo().performClick()
        app.onNodeWithTag("account-username").performScrollTo()
            .performTextReplacement("feedback_user")
        app.onNodeWithTag("account-password").performScrollTo().performTextReplacement("secret1")
        app.onNodeWithTag("account-confirm-password").performScrollTo().performTextReplacement("secret1")
        app.onNodeWithTag("account-register-email").performScrollTo()
            .performTextReplacement("feedback@example.com")
        app.onNodeWithTag("account-submit").performScrollTo().performClick()
        app.waitUntil(8_000) {
            app.onNodeWithTag("account-profile-panel").fetchSemanticsNodeOrNull() != null
        }

        Espresso.pressBack()
        app.waitForIdle()
        app.onNode(hasText("反馈") and hasClickAction()).performClick()
        app.onNodeWithText("我的反馈").performClick()
        app.waitUntil(8_000) {
            runCatching {
                app.onNodeWithTag("feedback-count").assertTextContains("共 2 条", substring = true)
            }.isSuccess
        }
        app.onNodeWithTag("feedback-item-101").performScrollTo().assertIsDisplayed()
        app.onNodeWithTag("feedback-status-101").assertTextContains("已解决")
        app.onNodeWithTag("feedback-toggle-101").performScrollTo().performClick()
        app.onNodeWithTag("feedback-reply-101").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("已在 1.2 版本修复").assertIsDisplayed()
        app.onNodeWithTag("feedback-load-more").performScrollTo().performClick()
        app.waitUntil(8_000) {
            runCatching {
                app.onNodeWithTag("feedback-item-100").assertIsDisplayed()
            }.isSuccess
        }

        app.onNodeWithText("提交反馈").performClick()
        app.onNodeWithTag("feedback-category-3").performScrollTo().performClick()
        app.onNodeWithTag("feedback-title").performScrollTo()
            .performTextReplacement("历史训练同步异常")
        app.onNodeWithTag("feedback-content").performScrollTo()
            .performTextReplacement("昨天训练保存成功，但今天打开反馈页面仍然无法同步。")
        app.onNodeWithTag("feedback-submit").performScrollTo().performClick()
        app.waitUntil(8_000) {
            local.submissions.size == 1 &&
                app.onNodeWithTag("feedback-item-201").fetchSemanticsNodeOrNull() != null
        }
        app.onNodeWithTag("feedback-item-201").performScrollTo().assertIsDisplayed()
        app.onNodeWithTag("feedback-status-201").assertTextContains("待处理")

        assertEquals(1, local.submissions.size)
        val submitted = local.submissions.single()
        assertEquals(3, submitted["category"]?.asInt)
        assertEquals("历史训练同步异常", submitted["title"]?.asString)
        assertEquals("昨天训练保存成功，但今天打开反馈页面仍然无法同步。", submitted["content"]?.asString)
        assertTrue(local.authorizations.all { it == "Bearer feedback-device-token" })
    }
}

@RunWith(AndroidJUnit4::class)
class FeedbackStateUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun signedOutGuideKeepsLocalModeAndRoutesToLogin() {
        var loginCalls = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                FeedbackScreen(
                    accountState = SessionState.SignedOut(),
                    state = FeedbackUiState(),
                    onIdentityChanged = {},
                    onBack = {},
                    onLogin = { loginCalls += 1 },
                    onCategoryChange = {},
                    onTitleChange = {},
                    onContentChange = {},
                    onSubmit = {},
                    onVerify = {},
                    onRefresh = {},
                    onLoadMore = {}
                )
            }
        }

        compose.onNodeWithTag("feedback-login-guide").assertIsDisplayed()
        compose.onNodeWithText("不登录仍可正常使用本地训练、统计和备份", substring = true)
            .assertIsDisplayed()
        compose.onNodeWithTag("feedback-go-login").performClick()
        assertEquals(1, loginCalls)
    }

    @Test
    fun formValidatesTextAndUncertainSubmissionOnlyOffersVerification() {
        val session = AccountSession(
            serverUrl = "https://fitnote.example",
            accessToken = "t",
            refreshToken = "r",
            expiresAtMillis = Long.MAX_VALUE,
            user = AccountUser(id = "8", username = "tester")
        )
        var submitted = 0
        var verified = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                FeedbackScreen(
                    accountState = SessionState.Authenticated(session),
                    state = FeedbackUiState(
                        form = com.fitnote.app.feedback.FeedbackForm(1, "标题", "太短"),
                        validationErrors = com.fitnote.app.feedback.FeedbackRules.validate(
                            com.fitnote.app.feedback.FeedbackForm(1, "标题", "太短")
                        ),
                        showValidation = true,
                        submit = FeedbackSubmitState.Unknown("提交结果尚未确认，请刷新核对")
                    ),
                    onIdentityChanged = {},
                    onBack = {},
                    onLogin = {},
                    onCategoryChange = {},
                    onTitleChange = {},
                    onContentChange = {},
                    onSubmit = { submitted += 1 },
                    onVerify = { verified += 1 },
                    onRefresh = {},
                    onLoadMore = {}
                )
            }
        }

        compose.onNodeWithText("描述不少于 10 个字符").assertIsDisplayed()
        compose.onNodeWithTag("feedback-title-count", useUnmergedTree = true).assertTextContains("2/200")
        compose.onNodeWithTag("feedback-submit").assertDoesNotExist()
        compose.onNodeWithTag("feedback-verify-submission").performScrollTo().performClick()
        assertEquals(0, submitted)
        assertEquals(1, verified)
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.fetchSemanticsNodeOrNull() =
    runCatching { fetchSemanticsNode() }.getOrNull()

private class LocalFeedbackServer : Closeable {
    private data class Record(
        val id: Long,
        val category: Int,
        val categoryText: String,
        val title: String,
        val content: String,
        val status: Int,
        val statusText: String,
        val reply: String,
        val handler: String
    )

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val baseUrl = "http://127.0.0.1:${socket.localPort}"
    val submissions = CopyOnWriteArrayList<com.google.gson.JsonObject>()
    val authorizations = CopyOnWriteArrayList<String>()
    private val records = CopyOnWriteArrayList(
        listOf(
            Record(101, 2, "Bug 反馈", "同步失败", "完整反馈正文与复现步骤", 2, "已解决", "已在 1.2 版本修复", "值班同学"),
            Record(100, 1, "产品建议", "增加筛选", "希望可以按状态筛选自己的反馈", 1, "处理中", "", "")
        )
    )
    @Volatile
    private var closed = false
    private val worker = thread(name = "fitnote-feedback-contract", isDaemon = true) {
        while (!closed) {
            try {
                socket.accept().use { client ->
                    client.soTimeout = 3_000
                    val input = BufferedInputStream(client.getInputStream())
                    val requestLine = readLine(input).orEmpty()
                    val target = requestLine.split(' ').getOrNull(1).orEmpty()
                    val path = target.substringBefore('?')
                    var contentLength = 0
                    var authorization = ""
                    while (true) {
                        val header = readLine(input) ?: break
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                        if (header.startsWith("Authorization:", ignoreCase = true)) {
                            authorization = header.substringAfter(':').trim()
                        }
                    }
                    val rawBody = ByteArray(contentLength).also { bytes ->
                        var read = 0
                        while (read < bytes.size) {
                            val count = input.read(bytes, read, bytes.size - read)
                            if (count < 0) break
                            read += count
                        }
                    }.toString(StandardCharsets.UTF_8)
                    if (path.startsWith("/api/feedback/")) authorizations += authorization
                    val body = when (path) {
                        "/api/announce/list" -> ok("{}")
                        "/api/auth/user/register", "/api/auth/user/login" ->
                            ok("""{"token":"feedback-device-token","expiresIn":3600,"user":{"id":42,"username":"feedback_user","emailMasked":"f*********@example.com","emailBound":true}}""")
                        "/api/feedback/submit" -> {
                            val json = JsonParser.parseString(rawBody).asJsonObject
                            submissions += json
                            val id = 201L
                            records.add(
                                0,
                                Record(
                                    id,
                                    json["category"].asInt,
                                    com.fitnote.app.feedback.categoryLabel(json["category"].asInt),
                                    json["title"].asString,
                                    json["content"].asString,
                                    0,
                                    "待处理",
                                    "",
                                    ""
                                )
                            )
                            ok(id.toString())
                        }
                        "/api/feedback/mine" -> {
                            val requestedPage = target.substringAfter("page=", "1")
                                .substringBefore('&').toIntOrNull() ?: 1
                            val pageRecords = records.drop((requestedPage - 1) * 1).take(1)
                            val encoded = pageRecords.joinToString(",") { record ->
                                val reply = record.reply.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "null"
                                val handler = record.handler.takeIf { it.isNotBlank() }?.let { "\"$it\"" } ?: "null"
                                """{"id":${record.id},"category":${record.category},"categoryText":"${record.categoryText}","title":"${record.title}","content":"${record.content}","status":${record.status},"statusText":"${record.statusText}","handlerAdminName":$handler,"handleReply":$reply,"handleTime":${if(record.reply.isBlank()) "null" else "\"2026-12-14T09:30:00\""},"createTime":"2026-12-14T08:00:00"}"""
                            }
                            ok("""{"total":${records.size},"records":[$encoded]}""")
                        }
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
