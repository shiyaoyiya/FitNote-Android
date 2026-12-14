package com.fitnote.app.announcements

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementControllerTest {
    private val server = "http://fitnote.test"

    @Test
    fun pagesAppendWithoutDuplicatingIdsAndFailedPageCanBeRetried() = runBlocking {
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(
                listOf(
                    success(page(1, 4, announcement(2, priority = 1), announcement(1))),
                    failure("离线，无法加载下一页"),
                    success(page(2, 4, announcement(1, views = 8), announcement(3)))
                )
            )
        )
        val cache = MemoryAnnouncementCache()
        val controller = AnnouncementController(api, cache, server, now = { 100L })

        controller.selectCategory(AnnouncementCategory.ALL)
        assertTrue(controller.state.value.hasMore)
        assertEquals(listOf(1), api.requestedPages)

        controller.loadMore()
        assertEquals(1, controller.state.value.loadedPage)
        assertEquals(2, controller.state.value.rows.size)
        assertEquals("离线，无法加载下一页", controller.state.value.loadMoreError)

        controller.loadMore()
        assertEquals(listOf(1, 2, 2), api.requestedPages)
        assertEquals(listOf(2L, 1L, 3L), controller.state.value.rows.map { it.announcement.id })
        assertEquals(8, controller.state.value.rows.first { it.announcement.id == 1L }.announcement.viewCount)
        assertNull(controller.state.value.loadMoreError)
        assertEquals(2, controller.state.value.loadedPage)
    }

    @Test
    fun failedNetworkShowsTimestampedCacheButNeverPresentsItAsLive() = runBlocking {
        val cached = announcement(7, title = "离线缓存", views = 4)
        val cache = MemoryAnnouncementCache().apply {
            writeList(
                CachedAnnouncementList(
                    serverUrl = server,
                    category = AnnouncementCategory.SYSTEM,
                    records = listOf(cached),
                    total = 1,
                    cachedAtMillis = 99L
                )
            )
        }
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(
                listOf(
                    failure("无法连接服务器"),
                    success(page(1, 1, announcement(8, title = "实时公告")))
                )
            )
        )
        val controller = AnnouncementController(api, cache, server, now = { 100L })

        controller.selectCategory(AnnouncementCategory.SYSTEM)
        assertTrue(controller.state.value.fromCache)
        assertEquals(99L, controller.state.value.cachedAtMillis)
        assertEquals("无法连接服务器", controller.state.value.loadError)
        assertFalse(controller.state.value.hasMore)
        assertEquals("离线缓存", controller.state.value.rows.single().announcement.title)

        controller.refresh()
        assertFalse(controller.state.value.fromCache)
        assertNull(controller.state.value.loadError)
        assertNull(controller.state.value.cachedAtMillis)
        assertEquals("实时公告", controller.state.value.rows.single().announcement.title)

        val updated = cache.readList(server, AnnouncementCategory.SYSTEM)!!
        assertEquals("实时公告", updated.records.single().title)
        assertEquals(100L, updated.cachedAtMillis)
    }

    @Test
    fun firstLoadFailureWithoutCacheOffersAnErrorInsteadOfInventingData() = runBlocking {
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(listOf(failure("请求超时")))
        )
        val controller = AnnouncementController(api, MemoryAnnouncementCache(), server)

        controller.selectCategory(AnnouncementCategory.ALL)

        assertTrue(controller.state.value.rows.isEmpty())
        assertEquals("请求超时", controller.state.value.loadError)
        assertFalse(controller.state.value.fromCache)
        assertFalse(controller.state.value.hasMore)
    }

    @Test
    fun openingDetailWritesBackViewCountAndReadStateOnlyAfterSuccess() = runBlocking {
        val original = announcement(5, title = "维护完成", views = 3)
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(listOf(success(page(1, 1, original)))),
            details = ArrayDeque(
                listOf(
                    success(original.copy(content = "完整内容", viewCount = 4)),
                    failure("详情暂不可用")
                )
            )
        )
        val cache = MemoryAnnouncementCache()
        val controller = AnnouncementController(api, cache, server, now = { 200L })
        controller.selectCategory(AnnouncementCategory.ALL)
        assertFalse(controller.state.value.rows.single().opened)

        controller.openDetail(5)

        assertEquals(4, controller.state.value.rows.single().announcement.viewCount)
        assertTrue(controller.state.value.rows.single().opened)
        assertEquals(4, cache.readList(server, AnnouncementCategory.ALL)!!.records.single().viewCount)
        assertTrue(cache.isOpened(server, 5))
        assertEquals("完整内容", controller.state.value.detail!!.announcement.content)
        assertFalse(controller.state.value.detail!!.fromCache)

        controller.closeDetail()
        controller.openDetail(5)
        assertEquals("详情暂不可用", controller.state.value.detail!!.error)
        assertTrue(controller.state.value.detail!!.fromCache)
        assertEquals(4, controller.state.value.detail!!.announcement.viewCount)
    }

    @Test
    fun failedFirstDetailRequestDoesNotMarkAnnouncementRead() = runBlocking {
        val original = announcement(6, views = 1)
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(listOf(success(page(1, 1, original)))),
            details = ArrayDeque(listOf(failure("服务失败")))
        )
        val cache = MemoryAnnouncementCache()
        val controller = AnnouncementController(api, cache, server)
        controller.selectCategory(AnnouncementCategory.ALL)

        controller.openDetail(6)

        assertFalse(controller.state.value.rows.single().opened)
        assertFalse(cache.isOpened(server, 6))
        assertEquals("服务失败", controller.state.value.detail!!.error)
        assertEquals(1, controller.state.value.rows.single().announcement.viewCount)
    }

    @Test
    fun refreshingOneCachedDetailDoesNotMakeOtherCachedRowsLookLive() = runBlocking {
        val cached = announcement(9, views = 2)
        val cache = MemoryAnnouncementCache().apply {
            writeList(
                CachedAnnouncementList(
                    server,
                    AnnouncementCategory.SYSTEM,
                    listOf(cached, announcement(10)),
                    12,
                    77L
                )
            )
        }
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(listOf(failure("离线"))),
            details = ArrayDeque(listOf(success(cached.copy(viewCount = 3))))
        )
        val controller = AnnouncementController(api, cache, server, now = { 500L })
        controller.selectCategory(AnnouncementCategory.SYSTEM)

        controller.openDetail(9)

        assertTrue(controller.state.value.fromCache)
        assertEquals(77L, controller.state.value.cachedAtMillis)
        assertFalse(controller.state.value.detail!!.fromCache)
        assertEquals(77L, cache.readList(server, AnnouncementCategory.SYSTEM)!!.cachedAtMillis)
    }

    @Test
    fun cachedCategoriesRemainIsolatedAfterAFailedSwitch() = runBlocking {
        val cache = MemoryAnnouncementCache().apply {
            writeList(
                CachedAnnouncementList(
                    server,
                    AnnouncementCategory.SYSTEM,
                    listOf(announcement(1)),
                    1,
                    50L
                )
            )
        }
        val api = FakeAnnouncementApi(
            pages = ArrayDeque(listOf(failure("离线"), failure("离线")))
        )
        val controller = AnnouncementController(api, cache, server)

        controller.selectCategory(AnnouncementCategory.SYSTEM)
        assertEquals(listOf(1L), controller.state.value.rows.map { it.announcement.id })
        controller.selectCategory(AnnouncementCategory.VERSION)
        assertTrue(controller.state.value.rows.isEmpty())
        assertEquals("离线", controller.state.value.loadError)
    }

    @Test
    fun slowPreviousCategoryCannotOverwriteTheLatestCategorySelection() = runBlocking {
        val api = DeferredAnnouncementApi()
        val controller = AnnouncementController(api, MemoryAnnouncementCache(), server)
        val systemResponse = CompletableDeferred<ApiResult<AnnouncementPage>>()
        val eventResponse = CompletableDeferred<ApiResult<AnnouncementPage>>()
        api.pages[AnnouncementCategory.SYSTEM] = systemResponse
        api.pages[AnnouncementCategory.EVENT] = eventResponse

        val systemJob = launch { controller.selectCategory(AnnouncementCategory.SYSTEM) }
        yield()
        val eventJob = launch { controller.selectCategory(AnnouncementCategory.EVENT) }
        yield()
        eventResponse.complete(success(page(1, 1, announcement(20, title = "活动"))))
        yield()
        systemResponse.complete(success(page(1, 1, announcement(10, title = "迟到的系统公告"))))
        joinAll(systemJob, eventJob)

        assertEquals(AnnouncementCategory.EVENT, controller.state.value.category)
        assertEquals(listOf(20L), controller.state.value.rows.map { it.announcement.id })
    }

    @Test
    fun lateDetailResponseCannotReopenADialogClosedByTheUser() = runBlocking {
        val api = DeferredAnnouncementApi()
        val original = announcement(30, views = 2)
        api.pages[AnnouncementCategory.ALL] = CompletableDeferred(
            success(page(1, 1, original))
        )
        val detail = CompletableDeferred<ApiResult<Announcement>>()
        api.details[30] = detail
        val cache = MemoryAnnouncementCache()
        val controller = AnnouncementController(api, cache, server)
        controller.selectCategory(AnnouncementCategory.ALL)

        val request = launch { controller.openDetail(30) }
        yield()
        controller.closeDetail()
        detail.complete(success(original.copy(viewCount = 3)))
        request.join()

        assertNull(controller.state.value.detail)
        assertEquals(2, controller.state.value.rows.single().announcement.viewCount)
        assertFalse(controller.state.value.rows.single().opened)
        assertFalse(cache.isOpened(server, 30))
    }

    @Test
    fun latePageResponsePreservesCountersWrittenBackByAnOpenDetail() = runBlocking {
        val api = DeferredAnnouncementApi()
        val first = announcement(31, views = 2)
        val second = announcement(32, views = 5)
        api.pages[AnnouncementCategory.ALL] = CompletableDeferred(
            success(page(1, 3, first))
        )
        val nextPage = CompletableDeferred<ApiResult<AnnouncementPage>>()
        api.details[31] = CompletableDeferred(
            success(first.copy(viewCount = 3))
        )
        val cache = MemoryAnnouncementCache()
        val controller = AnnouncementController(api, cache, server)
        controller.selectCategory(AnnouncementCategory.ALL)
        api.pages[AnnouncementCategory.ALL] = nextPage

        val paging = launch { controller.loadMore() }
        yield()
        controller.openDetail(31)
        nextPage.complete(
            success(page(2, 3, first.copy(viewCount = 2), second))
        )
        paging.join()

        val rows = controller.state.value.rows.associateBy { it.announcement.id }
        assertEquals(listOf(31L, 32L), rows.keys.toList())
        assertEquals(3, rows.getValue(31L).announcement.viewCount)
        assertTrue(rows.getValue(31L).opened)
        assertTrue(cache.isOpened(server, 31))
        assertEquals(3, cache.readList(server, AnnouncementCategory.ALL)!!.records.first().viewCount)
    }

    private fun announcement(
        id: Long,
        title: String = "公告 $id",
        views: Int = 0,
        priority: Int = 0
    ) = Announcement(
        id = id,
        title = title,
        content = "$title 第一行\n第二行内容",
        type = 1,
        typeText = "系统公告",
        priority = priority,
        publishTime = "2026-12-15T06:00:00",
        publishAdminName = "FitNote",
        viewCount = views
    )

    private fun page(page: Int, total: Long, vararg records: Announcement) =
        AnnouncementPage(total = total, page = page, records = records.toList())

    private fun success(value: AnnouncementPage): ApiResult<AnnouncementPage> =
        ApiResult.Success(value)

    private fun success(value: Announcement): ApiResult<Announcement> =
        ApiResult.Success(value)

    private fun failure(message: String): ApiResult.Failure =
        ApiResult.Failure(ApiFailureKind.NETWORK, message)
}

private class FakeAnnouncementApi(
    private val pages: ArrayDeque<ApiResult<AnnouncementPage>> = ArrayDeque(),
    private val details: ArrayDeque<ApiResult<Announcement>> = ArrayDeque()
) : AnnouncementApi {
    val requestedPages = mutableListOf<Int>()

    override suspend fun list(
        serverUrl: String,
        page: Int,
        size: Int,
        category: AnnouncementCategory,
        timeoutMillis: Int
    ): ApiResult<AnnouncementPage> {
        requestedPages += page
        return pages.removeFirst()
    }

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Announcement> = details.removeFirst()
}

private class DeferredAnnouncementApi : AnnouncementApi {
    val pages = mutableMapOf<AnnouncementCategory, CompletableDeferred<ApiResult<AnnouncementPage>>>()
    val details = mutableMapOf<Long, CompletableDeferred<ApiResult<Announcement>>>()

    override suspend fun list(
        serverUrl: String,
        page: Int,
        size: Int,
        category: AnnouncementCategory,
        timeoutMillis: Int
    ): ApiResult<AnnouncementPage> = pages.getValue(category).await()

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Announcement> = details.getValue(id).await()
}

private class MemoryAnnouncementCache : AnnouncementCache {
    private val lists = linkedMapOf<Pair<String, AnnouncementCategory>, CachedAnnouncementList>()
    private val opened = mutableSetOf<Pair<String, Long>>()

    override fun readList(serverUrl: String, category: AnnouncementCategory): CachedAnnouncementList? =
        lists[serverUrl to category]

    override fun writeList(list: CachedAnnouncementList) {
        lists[list.serverUrl to list.category] = list
    }

    override fun isOpened(serverUrl: String, id: Long): Boolean = (serverUrl to id) in opened

    override fun markOpened(serverUrl: String, id: Long) {
        opened += serverUrl to id
    }
}
