package com.fitnote.app.notifications

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationControllerTest {
    private class FakeApi : NotificationApi {
        var onList: suspend (Int, Int) -> ApiResult<NotificationPage> = { _, _ ->
            ApiResult.Success(NotificationPage(0, emptyList()))
        }
        var onCounts: suspend () -> ApiResult<NotificationUnreadCounts> = {
            ApiResult.Success(NotificationUnreadCounts(0))
        }
        var onRead: suspend (Long) -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        var onReadAll: suspend () -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        val listPages = mutableListOf<Int>()
        val readIds = mutableListOf<Long>()
        var readAllCalls = 0

        override suspend fun list(
            serverUrl: String,
            accessToken: String,
            page: Int,
            size: Int,
            timeoutMillis: Int
        ): ApiResult<NotificationPage> {
            listPages += page
            return onList(page, size)
        }

        override suspend fun unreadCounts(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ) = onCounts()

        override suspend fun markRead(
            serverUrl: String,
            accessToken: String,
            id: Long,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            readIds += id
            return onRead(id)
        }

        override suspend fun markAllRead(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            readAllCalls++
            return onReadAll()
        }
    }

    private class FakeResolver : NotificationTargetResolver {
        var result: TargetResolution = TargetResolution.Available(NotificationTarget.InboxFallback)
        val targets = mutableListOf<NotificationTarget>()

        override suspend fun resolve(
            serverUrl: String,
            accessToken: String,
            target: NotificationTarget
        ): TargetResolution {
            targets += target
            return result
        }
    }

    private fun session(id: String = "7", token: String = "token") = SessionState.Authenticated(
        AccountSession(
            serverUrl = "http://server",
            accessToken = token,
            refreshToken = token,
            expiresAtMillis = Long.MAX_VALUE,
            user = AccountUser(id = id, username = "u$id")
        )
    )

    private fun item(
        id: Long,
        type: Int = 1,
        read: Boolean = false,
        relatedId: Long? = 100L + id,
        label: String? = "模板$id"
    ) = NotificationItem(
        id = id,
        type = type,
        kind = NotificationKind.fromCode(type),
        typeText = NotificationKind.fromCode(type).defaultLabel,
        title = "通知$id",
        content = "内容$id",
        relatedId = relatedId,
        relatedLabel = label,
        isRead = read,
        createTime = "2026-12-16T01:00:00"
    )

    @Test
    fun signedOutInboxMakesNoRequestsAndDoesNotExposeAnotherAccountsRows() = runBlocking {
        val api = FakeApi()
        val resolver = FakeResolver()
        val controller = NotificationController(api, resolver)

        assertFalse(controller.updateAccount("http://server", SessionState.SignedOut()))
        controller.refresh()
        controller.markAllRead()

        assertFalse(controller.state.value.signedIn)
        assertTrue(controller.state.value.items.isEmpty())
        assertTrue(api.listPages.isEmpty())
        assertEquals(0, api.readAllCalls)
    }

    @Test
    fun paginationDeduplicatesRowsAndShowsServerNotificationUnreadCount() = runBlocking {
        val api = FakeApi()
        api.onList = { page, _ ->
            ApiResult.Success(
                if (page == 1) NotificationPage(3, listOf(item(3, type = 3), item(2, type = 5, read = true)))
                else NotificationPage(3, listOf(item(2, type = 5, read = true), item(1, type = 3)))
            )
        }
        api.onCounts = {
            ApiResult.Success(NotificationUnreadCounts(total = 1))
        }
        val controller = NotificationController(api, FakeResolver(), pageSize = 2)
        assertTrue(controller.updateAccount("http://server/", session()))

        controller.refresh()
        val first = controller.state.value
        assertEquals(listOf(3L, 2L), first.items.map { it.id })
        assertEquals(1L, first.unreadCount)
        assertTrue(first.hasMore)
        assertEquals(NotificationKind.FEEDBACK_RESULT, first.items.first().kind)

        controller.loadMore()

        val second = controller.state.value
        assertEquals(listOf(3L, 2L, 1L), second.items.map { it.id })
        assertEquals(1L, second.unreadCount)
        assertEquals(3L, second.total)
        assertFalse(second.hasMore)
        assertEquals(listOf(1, 2), api.listPages)
    }

    @Test
    fun openingRequiresAnAvailableTargetAndServerConfirmedReadBeforeNavigation() = runBlocking {
        val api = FakeApi()
        val resolver = FakeResolver()
        val target = NotificationTarget.TemplateShare(103L, "模板3")
        resolver.result = TargetResolution.Available(target)
        api.onList = { _, _ -> ApiResult.Success(NotificationPage(1, listOf(item(3)))) }
        api.onCounts = { ApiResult.Success(NotificationUnreadCounts(1)) }
        api.onRead = { ApiResult.Failure(ApiFailureKind.NETWORK, "连接重置") }
        val controller = NotificationController(api, resolver)
        controller.updateAccount("http://server", session())
        controller.refresh()

        controller.open(item(3))

        val failed = controller.state.value
        assertFalse(failed.items.single().isRead)
        assertEquals(1L, failed.unreadCount)
        assertNull(failed.navigation)
        assertTrue(failed.actionError!!.contains("连接重置"))

        api.onRead = { ApiResult.Success(Unit) }
        controller.open(item(3))

        val opened = controller.state.value
        assertTrue(opened.items.single().isRead)
        assertEquals(0L, opened.unreadCount)
        assertEquals(target, opened.navigation!!.target)
        assertEquals(listOf(3L, 3L), api.readIds)
        assertEquals(target, resolver.targets.last())
        controller.navigationConsumed(opened.navigation!!.serial)
        assertNull(controller.state.value.navigation)
    }

    @Test
    fun deletedTargetAndFailedLookupNeverMarkReadOrNavigate() = runBlocking {
        val api = FakeApi()
        val resolver = FakeResolver()
        api.onList = { _, _ -> ApiResult.Success(NotificationPage(1, listOf(item(4)))) }
        api.onCounts = { ApiResult.Success(NotificationUnreadCounts(1)) }
        val controller = NotificationController(api, resolver)
        controller.updateAccount("http://server", session())
        controller.refresh()

        resolver.result = TargetResolution.Missing("关联分享已删除")
        controller.open(item(4))
        assertFalse(controller.state.value.items.single().isRead)
        assertEquals(4L, controller.state.value.selected?.id)
        assertTrue(controller.state.value.actionError!!.contains("关联分享已删除"))
        assertTrue(api.readIds.isEmpty())
        assertNull(controller.state.value.navigation)

        controller.dismissDetail()
        resolver.result = TargetResolution.Failed(ApiFailureKind.NETWORK, "读取失败")
        controller.open(item(4))
        assertFalse(controller.state.value.items.single().isRead)
        assertTrue(controller.state.value.actionError!!.contains("读取失败"))
        assertTrue(api.readIds.isEmpty())
    }

    @Test
    fun unknownNotificationFallsBackToSafeInboxDetailAfterReadIsConfirmed() = runBlocking {
        val api = FakeApi()
        api.onList = { _, _ ->
            ApiResult.Success(NotificationPage(1, listOf(item(7, type = 99, relatedId = null))))
        }
        api.onCounts = { ApiResult.Success(NotificationUnreadCounts(1)) }
        val controller = NotificationController(api, FakeResolver())
        controller.updateAccount("http://server", session())
        controller.refresh()

        controller.open(controller.state.value.items.single())

        assertEquals(listOf(7L), api.readIds)
        assertTrue(controller.state.value.items.single().isRead)
        assertEquals(7L, controller.state.value.selected?.id)
        assertNull(controller.state.value.navigation)
    }

    @Test
    fun markAllChangesLocalReadStateOnlyAfterTheServerConfirms() = runBlocking {
        val api = FakeApi()
        api.onList = { _, _ ->
            ApiResult.Success(NotificationPage(2, listOf(item(1), item(2, read = true))))
        }
        api.onCounts = { ApiResult.Success(NotificationUnreadCounts(2)) }
        api.onReadAll = { ApiResult.Failure(ApiFailureKind.NETWORK, "离线") }
        val controller = NotificationController(api, FakeApiResolver())
        controller.updateAccount("http://server", session())
        controller.refresh()

        controller.markAllRead()
        assertTrue(controller.state.value.items.any { !it.isRead })
        assertEquals(2L, controller.state.value.unreadCount)

        api.onReadAll = { ApiResult.Success(Unit) }
        controller.markAllRead()
        assertTrue(controller.state.value.items.all { it.isRead })
        assertEquals(0L, controller.state.value.unreadCount)
        assertEquals(2, api.readAllCalls)
    }

    private class FakeApiResolver : NotificationTargetResolver {
        override suspend fun resolve(
            serverUrl: String,
            accessToken: String,
            target: NotificationTarget
        ) = TargetResolution.Available(target)
    }

    @Test
    fun staleAccountResponsesAreDiscardedAndUnauthorizedExpiresOnlyTheMatchingSession() = runBlocking {
        val api = FakeApi()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        api.onList = { _, _ ->
            started.complete(Unit)
            gate.await()
            ApiResult.Success(NotificationPage(1, listOf(item(1))))
        }
        api.onCounts = { ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "过期") }
        var expired: AccountSession? = null
        val controller = NotificationController(
            api,
            FakeResolver(),
            onSessionExpired = { session, _ -> expired = session }
        )
        val first = session(id = "7", token = "token-a")
        controller.updateAccount("http://server", first)
        val job = launch(Dispatchers.Default) { controller.refresh() }
        withTimeout(2_000) { started.await() }

        controller.updateAccount("http://server", session(id = "8", token = "token-b"))
        gate.complete(Unit)
        job.join()

        assertTrue(controller.state.value.items.isEmpty())
        controller.updateAccount("http://server", first)
        api.onList = { _, _ -> ApiResult.Success(NotificationPage(0, emptyList())) }
        api.onCounts = { ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "过期") }
        controller.refresh()

        assertEquals(first.session, expired)
        assertTrue(controller.state.value.needsLogin)
        assertTrue(controller.state.value.listError!!.contains("重新登录"))
    }

    @Test
    fun destinationPlannerMapsKnownObjectsAndDegradesMissingIdentifiers() {
        assertEquals(
            NotificationTarget.TemplateShare(9L, "分享"),
            NotificationDestinations.plan(item(1, type = 2, relatedId = 9L, label = "分享"))
        )
        assertEquals(
            NotificationTarget.Feedback(10L, "反馈"),
            NotificationDestinations.plan(item(1, type = 3, relatedId = 10L, label = "反馈"))
        )
        assertEquals(
            NotificationTarget.InboxFallback,
            NotificationDestinations.plan(item(1, type = 4, relatedId = 11L, label = "公告"))
        )
        assertEquals(
            NotificationTarget.CloudBackup(12L, "备份"),
            NotificationDestinations.plan(item(1, type = 5, relatedId = 12L, label = "备份"))
        )
        assertEquals(
            NotificationTarget.PlanShare(13L, "计划分享"),
            NotificationDestinations.plan(item(1, type = 6, relatedId = 13L, label = "计划分享"))
        )
        assertEquals(
            NotificationTarget.InboxFallback,
            NotificationDestinations.plan(item(1, type = 5, relatedId = null))
        )
        assertEquals(
            NotificationTarget.InboxFallback,
            NotificationDestinations.plan(item(1, type = 77, relatedId = 1))
        )
    }
}
