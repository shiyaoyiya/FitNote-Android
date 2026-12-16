package com.fitnote.app.feedback

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.ArrayDeque

class FeedbackRepositoryTest {
    private class ScriptedApi : FeedbackApi {
        val submitResults = ArrayDeque<suspend (FeedbackDraft) -> ApiResult<Long>>()
        val mineResults = ArrayDeque<suspend (Int, Int) -> ApiResult<FeedbackPage>>()
        val submitted = mutableListOf<FeedbackDraft>()
        val requestedPages = mutableListOf<Pair<Int, Int>>()

        override suspend fun submit(
            serverUrl: String,
            accessToken: String,
            draft: FeedbackDraft,
            timeoutMillis: Int
        ): ApiResult<Long> {
            submitted += draft
            return submitResults.removeFirst()(draft)
        }

        override suspend fun mine(
            serverUrl: String,
            accessToken: String,
            page: Int,
            size: Int,
            timeoutMillis: Int
        ): ApiResult<FeedbackPage> {
            requestedPages += page to size
            return mineResults.removeFirst()(page, size)
        }
    }

    private val session = AccountSession(
        serverUrl = "https://fitnote.example",
        accessToken = "token-a",
        refreshToken = "refresh-a",
        expiresAtMillis = Long.MAX_VALUE,
        user = AccountUser(id = "7", username = "tester")
    )
    private val server = "https://fitnote.example"

    private fun repository(
        api: FeedbackApi,
        sessionValue: AccountSession? = session,
        pendingStore: FeedbackPendingStore? = null
    ) = FeedbackRepository(
        api = api,
        serverProvider = { server },
        sessionProvider = { sessionValue },
        pageSize = 2,
        now = { 1234L },
        pendingStore = pendingStore
    )

    @Test
    fun formRulesMatchTheOriginalCategoriesLengthsAndRequiredFields() {
        val valid = FeedbackForm(1, "  同步问题  ", "  第一次同步失败后重试仍然失败  ")
        assertTrue(FeedbackRules.validate(valid).isValid)
        assertEquals("同步问题", FeedbackRules.normalized(valid).title)
        assertEquals("第一次同步失败后重试仍然失败", FeedbackRules.normalized(valid).content)

        assertFalse(FeedbackRules.validate(FeedbackForm(1, "   ", "这条描述已经超过十个字")).isValid)
        assertFalse(FeedbackRules.validate(FeedbackForm(1, "标题", "太短了")).isValid)
        assertFalse(FeedbackRules.validate(FeedbackForm(1, "标".repeat(201), "这条描述已经超过十个字")).isValid)
        assertFalse(FeedbackRules.validate(FeedbackForm(1, "标题", "文".repeat(1001))).isValid)
        assertFalse(FeedbackRules.validate(FeedbackForm(9, "标题", "这条描述已经超过十个字")).isValid)
        assertTrue(FeedbackRules.validate(FeedbackForm(4, "标题", "文".repeat(1000))).isValid)
    }

    @Test
    fun invalidInputNeverCallsTheApiAndSuccessClearsTheFormAfterShowingTheCreatedRecord() = runBlocking {
        val api = ScriptedApi()
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(9, title = "同步问题")), 1))
        }
        api.submitResults += { ApiResult.Success(9L) }
        val repo = repository(api)
        repo.updateTitle("   ")
        repo.updateContent("   ")
        repo.submit()
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Invalid)
        assertTrue(api.submitted.isEmpty())

        repo.updateTitle("  同步问题  ")
        repo.updateContent("  第一次同步失败后重试仍然失败  ")
        repo.submit()

        assertEquals(FeedbackDraft(1, "同步问题", "第一次同步失败后重试仍然失败"), api.submitted.single())
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Success)
        assertEquals("", repo.state.value.form.title)
        assertEquals("", repo.state.value.form.content)
        assertEquals(listOf(9L), repo.state.value.items.map { it.id })
        assertEquals(1234L, repo.state.value.lastUpdatedAtMillis)
    }

    @Test
    fun concurrentTapsProduceOnlyOneSubmission() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val api = ScriptedApi()
        api.submitResults += {
            entered.complete(Unit)
            release.await()
            ApiResult.Success(5L)
        }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")

        val first = async { repo.submit() }
        entered.await()
        val second = async { repo.submit() }
        yield()
        assertEquals(1, api.submitted.size)
        release.complete(Unit)
        first.await()
        second.await()

        assertEquals(1, api.submitted.size)
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Success)
    }

    @Test
    fun ambiguousTimeoutBlocksResubmissionUntilTheNewRecordIsFoundInACompleteScan() = runBlocking {
        val api = ScriptedApi()
        api.submitResults += {
            ApiResult.Failure(ApiFailureKind.TIMEOUT, "服务器响应超时", null)
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(7, title = "旧记录"), item(8, title = "旧记录")), 2))
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(7, title = "旧记录")), 3))
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(8, title = "旧记录")), 3))
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(
                FeedbackPage(
                    listOf(item(9, title = "标题", content = "这条描述已经超过十个字")),
                    3
                )
            )
        }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")

        repo.submit()

        assertTrue(repo.state.value.submit is FeedbackSubmitState.Unknown)
        assertEquals("标题", repo.state.value.form.title)
        repo.submit()
        assertEquals(1, api.submitted.size)

        repo.verifyUncertainSubmission()

        assertEquals(listOf(1 to 2, 1 to 2, 2 to 2, 3 to 2), api.requestedPages)
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Success)
        assertEquals("", repo.state.value.form.title)
        assertEquals(listOf(7L, 8L, 9L), repo.state.value.items.map { it.id })
        assertEquals(1, api.submitted.size)
    }

    @Test
    fun uncertainSubmissionStaysBlockedWhenVerificationCannotReachTheServer() = runBlocking {
        val api = ScriptedApi()
        api.submitResults += { ApiResult.Failure(ApiFailureKind.NETWORK, "连接中断", null) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Failure(ApiFailureKind.NETWORK, "仍然离线", null) }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")
        repo.submit()

        repo.verifyUncertainSubmission()

        assertTrue(repo.state.value.submit is FeedbackSubmitState.Unknown)
        assertEquals(1, api.submitted.size)
        assertTrue(repo.state.value.submit.let { it is FeedbackSubmitState.Unknown && it.message.contains("仍然离线") })
    }

    @Test
    fun verifiedAbsenceAllowsAnExplicitRetryButNeverAutoSubmitsTwice() = runBlocking {
        val api = ScriptedApi()
        api.submitResults += { ApiResult.Failure(ApiFailureKind.TIMEOUT, "超时", null) }
        api.submitResults += { ApiResult.Success(21L) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(listOf(item(8, title = "旧记录")), 1)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")
        repo.submit()

        repo.verifyUncertainSubmission()
        assertEquals(1, api.submitted.size)
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Failed)
        assertTrue((repo.state.value.submit as FeedbackSubmitState.Failed).canRetry)

        repo.submit()
        assertEquals(2, api.submitted.size)
        assertTrue(repo.state.value.submit is FeedbackSubmitState.Success)
    }

    @Test
    fun anOlderIdenticalRecordOutsideTheVisiblePageIsNotMistakenForThisSubmission() = runBlocking {
        val identical = item(
            7,
            title = "标题",
            content = "这条描述已经超过十个字"
        )
        val api = ScriptedApi()
        api.submitResults += { ApiResult.Failure(ApiFailureKind.TIMEOUT, "超时", null) }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(identical), 1))
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(identical), 1))
        }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")

        repo.submit()
        repo.verifyUncertainSubmission()

        assertTrue(repo.state.value.submit is FeedbackSubmitState.Failed)
        assertEquals(1, api.submitted.size)
    }

    @Test
    fun anIncompleteBoundedScanKeepsTheSubmissionUnknownAndBlocksRetry() = runBlocking {
        val api = ScriptedApi()
        api.submitResults += { ApiResult.Failure(ApiFailureKind.TIMEOUT, "超时", null) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        repeat(1000) {
            api.mineResults += { page: Int, _: Int ->
                ApiResult.Success(FeedbackPage(listOf(item(page.toLong(), title = "历史 $page")), 2001))
            }
        }
        val repo = repository(api)
        repo.updateTitle("标题")
        repo.updateContent("这条描述已经超过十个字")
        repo.submit()

        repo.verifyUncertainSubmission()
        repo.submit()

        assertTrue(repo.state.value.submit is FeedbackSubmitState.Unknown)
        assertEquals(1, api.submitted.size)
        assertEquals(1001, api.requestedPages.size)
    }

    @Test
    fun pendingVerificationAndItsFullBaselineSurviveRepositoryRecreation() = runBlocking {
        val store = MemoryPendingStore()
        val firstApi = ScriptedApi()
        firstApi.submitResults += { ApiResult.Failure(ApiFailureKind.TIMEOUT, "超时", null) }
        firstApi.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(7, title = "旧记录")), 1))
        }
        val first = repository(firstApi, pendingStore = store)
        first.onIdentityChanged("7:server")
        first.updateTitle("标题")
        first.updateContent("这条描述已经超过十个字")
        first.submit()
        assertTrue(first.state.value.submit is FeedbackSubmitState.Unknown)

        val secondApi = ScriptedApi()
        secondApi.mineResults += { _: Int, _: Int ->
            ApiResult.Success(
                FeedbackPage(
                    listOf(
                        item(8, title = "标题", content = "这条描述已经超过十个字"),
                        item(7, title = "旧记录")
                    ),
                    2
                )
            )
        }
        val restored = repository(secondApi, pendingStore = store)
        restored.onIdentityChanged("7:server")

        assertTrue(restored.state.value.submit is FeedbackSubmitState.Unknown)
        assertEquals("标题", restored.state.value.form.title)
        restored.submit()
        assertTrue(secondApi.submitted.isEmpty())

        restored.verifyUncertainSubmission()
        assertTrue(restored.state.value.submit is FeedbackSubmitState.Success)
        assertNull(store.read("7:server"))
    }

    @Test
    fun paginationDeduplicatesAndRetriesTheSamePageAfterFailure() = runBlocking {
        val api = ScriptedApi()
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(10), item(9)), 4))
        }
        api.mineResults += { _: Int, _: Int -> ApiResult.Failure(ApiFailureKind.NETWORK, "第二页离线", null) }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(9), item(8)), 4))
        }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(7)), 4))
        }
        val repo = repository(api)
        repo.refresh()
        repo.loadMore()

        assertEquals(listOf(10L, 9L), repo.state.value.items.map { it.id })
        assertTrue(repo.state.value.loadMoreError)
        assertTrue(repo.state.value.stale)
        assertEquals(1, repo.state.value.loadedPage)

        repo.loadMore()
        assertEquals(listOf(10L, 9L, 8L), repo.state.value.items.map { it.id })
        assertEquals(2, repo.state.value.loadedPage)
        repo.loadMore()
        assertEquals(listOf(10L, 9L, 8L, 7L), repo.state.value.items.map { it.id })
        assertEquals(3, repo.state.value.loadedPage)
        assertFalse(repo.state.value.hasMore)
        assertEquals(listOf(1 to 2, 2 to 2, 2 to 2, 3 to 2), api.requestedPages)
    }

    @Test
    fun failedRefreshKeepsLoadedDetailsButMarksThemStaleUntilRetrySucceeds() = runBlocking {
        val api = ScriptedApi()
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(listOf(item(1)), 1)) }
        api.mineResults += { _: Int, _: Int -> ApiResult.Failure(ApiFailureKind.NETWORK, "服务器离线", null) }
        api.mineResults += { _: Int, _: Int ->
            ApiResult.Success(FeedbackPage(listOf(item(1, reply = "已修复")), 1))
        }
        val repo = repository(api)
        repo.refresh()
        repo.refresh()

        assertEquals(listOf(1L), repo.state.value.items.map { it.id })
        assertTrue(repo.state.value.stale)
        assertEquals("服务器离线", repo.state.value.listError)

        repo.refresh()
        assertEquals("已修复", repo.state.value.items.single().handleReply)
        assertFalse(repo.state.value.stale)
        assertNull(repo.state.value.listError)
    }

    @Test
    fun logoutOrAccountSwitchClearsPersonalStateAndIgnoresAnOldInflightResponse() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val api = ScriptedApi()
        api.mineResults += { _: Int, _: Int ->
            entered.complete(Unit)
            release.await()
            ApiResult.Success(FeedbackPage(listOf(item(1, title = "旧账号隐私")), 1))
        }
        val repo = repository(api)
        api.mineResults += { _: Int, _: Int -> ApiResult.Success(FeedbackPage(emptyList(), 0)) }
        val pending = async { repo.refresh() }
        entered.await()

        repo.onIdentityChanged("8:tester-b")
        release.complete(Unit)
        pending.await()

        assertTrue(repo.state.value.items.isEmpty())
        assertFalse(repo.state.value.hasLoaded)

        repo.refresh()
        assertTrue(repo.state.value.items.isEmpty())
        assertTrue(repo.state.value.hasLoaded)
        repo.onIdentityChanged(null)
        assertTrue(repo.state.value.items.isEmpty())
    }

    private fun item(
        id: Long,
        title: String = "记录 $id",
        reply: String = "",
        content: String = "完整反馈正文"
    ) = FeedbackItem(
        id = id,
        categoryCode = 1,
        categoryText = "产品建议",
        title = title,
        content = content,
        statusCode = if (reply.isBlank()) 0 else 2,
        statusText = if (reply.isBlank()) "待处理" else "已解决",
        handleReply = reply,
        createTime = "2026-12-14T10:00:00"
    )
}

private class MemoryPendingStore : FeedbackPendingStore {
    private val values = mutableMapOf<String, PendingFeedback>()

    override fun read(identity: String): PendingFeedback? = values[identity]

    override fun write(identity: String, pending: PendingFeedback) {
        values[identity] = pending
    }

    override fun clear() {
        values.clear()
    }
}
