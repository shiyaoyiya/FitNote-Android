package com.fitnote.app.community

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

class TemplateSquareControllerTest {
    private val server = "http://fitnote.test"

    @Test
    fun paginationDeduplicatesCardsPreservesCurrentStateAndIgnoresRepeatedClicks() = runBlocking {
        val secondPage = CompletableDeferred<ApiResult<SquarePage>>()
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                when (query.page) {
                    1 -> success(page(1, 4, template(1, "甲"), template(2, "乙", views = 10)))
                    else -> secondPage.await()
                }
            }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)

        controller.load()
        val firstClick = launch { controller.loadMore() }
        yield()
        val secondClick = launch { controller.loadMore() }
        yield()
        secondPage.complete(
            success(
                page(
                    2,
                    4,
                    template(2, "乙", views = 99),
                    template(3, "丙"),
                    template(3, "丙重复")
                )
            )
        )
        joinAll(firstClick, secondClick)

        assertEquals(listOf(1L, 2L, 3L), controller.state.value.templates.map { it.id })
        assertEquals(10, controller.state.value.templates.first { it.id == 2L }.viewCount)
        assertEquals(2, controller.state.value.loadedPage)
        assertEquals(1, api.listCalls.count { it.page == 2 })
        assertFalse(controller.state.value.loadingMore)
        assertNull(controller.state.value.loadMoreError)
    }

    @Test
    fun failedNextPageKeepsExistingRowsAndRetriesTheSamePage() = runBlocking {
        var pageTwoAttempts = 0
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                if (query.page == 1) {
                    success(page(1, 3, template(1, "甲"), template(2, "乙")))
                } else {
                    pageTwoAttempts++
                    if (pageTwoAttempts == 1) {
                        failure("下一页暂时不可用")
                    } else {
                        success(page(2, 3, template(2, "重复卡"), template(3, "丙")))
                    }
                }
            }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)
        controller.load()

        controller.loadMore()
        assertEquals(listOf(1L, 2L), controller.state.value.templates.map { it.id })
        assertEquals(1, controller.state.value.loadedPage)
        assertEquals("下一页暂时不可用", controller.state.value.loadMoreError)
        assertFalse(controller.state.value.loadingMore)

        controller.loadMore()
        assertEquals(listOf(1L, 2L, 3L), controller.state.value.templates.map { it.id })
        assertEquals(2, controller.state.value.loadedPage)
        assertNull(controller.state.value.loadMoreError)
        assertEquals(2, api.listCalls.count { it.page == 2 })
    }

    @Test
    fun searchUsesReadOnlyServerQueryAndNeverLoadsDetails() = runBlocking {
        val records = listOf(
            template(1, "推拉腿基础", tags = listOf(TemplateTag(1, "胸部"))),
            template(2, "核心稳定", tags = listOf(TemplateTag(2, "核心"))),
            template(3, "下肢力量", tags = listOf(TemplateTag(3, "腿部"))),
            template(4, "有氧耐力", tags = listOf(TemplateTag(3, "腿部")))
        )
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                assertEquals(3L, query.tagId)
                val rows = when (query.keyword) {
                    "卧推" -> records.take(1)
                    "腿部" -> records.drop(2)
                    "推拉" -> records.take(1)
                    else -> records
                }
                success(SquarePage(total = records.size.toLong(), page = query.page, templates = rows))
            }
            detailHandler = { error("只读列表搜索不得请求详情") }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)
        controller.selectTag(3)
        controller.selectSort(SquareSort.HOT)

        controller.search("卧推")
        assertEquals(listOf(1L), controller.state.value.templates.map { it.id })
        assertEquals("卧推", controller.state.value.query.keyword)
        assertTrue(api.listCalls.any {
            it.page == 1 && it.keyword == "卧推" && it.tagId == 3L && it.sort == SquareSort.HOT
        })

        controller.search("腿部")
        assertEquals(listOf(3L, 4L), controller.state.value.templates.map { it.id })
        assertTrue(api.listCalls.any { it.keyword == "腿部" && it.tagId == 3L && it.sort == SquareSort.HOT })

        controller.search("推拉")
        assertEquals(listOf(1L), controller.state.value.templates.map { it.id })
        assertTrue(api.detailRequests.isEmpty())
    }

    @Test
    fun searchUsesServerPagesAndDeduplicatesResults() = runBlocking {
        val records = (1..43).map { template(it.toLong(), "训练模板 $it") }
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                val start = (query.page - 1) * query.size
                success(SquarePage(records.size.toLong(), query.page, records.drop(start).take(query.size)))
            }
            detailHandler = { error("名称命中的模板不应读取详情") }
        }
        val cache = MemoryTemplateSquareCache()
        val controller = TemplateSquareController(api, cache, server)

        controller.search("训练")
        assertEquals(20, controller.state.value.templates.size)
        assertEquals(43L, controller.state.value.total)
        assertTrue(controller.state.value.hasMore)
        assertEquals(1, api.listCalls.size)

        controller.loadMore()
        assertEquals(40, controller.state.value.templates.size)
        assertTrue(controller.state.value.hasMore)
        assertEquals(2, api.listCalls.size)

        val offlineApi = ScriptedSquareApi().apply {
            listHandler = { failure("离线") }
            tagsHandler = { failure("离线") }
        }
        val offline = TemplateSquareController(offlineApi, cache, server)
        offline.search("训练")
        assertTrue(offline.state.value.fromCache)
        assertEquals(43L, offline.state.value.total)
        assertEquals(20, offline.state.value.templates.size)

        controller.loadMore()
        assertEquals(43, controller.state.value.templates.size)
        assertFalse(controller.state.value.hasMore)
        assertEquals(3, api.listCalls.size)

        controller.loadMore()
        assertEquals(43, controller.state.value.templates.size)
        assertEquals(3, api.listCalls.size)
    }

    @Test
    fun failedRefreshUsesTimestampedCacheAndRetryRestoresLiveData() = runBlocking {
        var clock = 100L
        var fail = false
        val api = ScriptedSquareApi().apply {
            listHandler = {
                if (fail) failure("无法连接服务器")
                else success(page(1, 1, template(if (clock == 100L) 1 else 2, if (clock == 100L) "缓存" else "实时")))
            }
            tagsHandler = {
                if (fail) failure("离线")
                else success(listOf(TemplateTag(1, "胸部")))
            }
        }
        val cache = MemoryTemplateSquareCache()
        val controller = TemplateSquareController(api, cache, server, now = { clock })

        controller.load()
        assertEquals(100L, cache.readList(server, SquareQuery())!!.cachedAtMillis)
        fail = true
        clock = 150L
        controller.refresh()

        val offline = controller.state.value
        assertTrue(offline.fromCache)
        assertEquals(100L, offline.cachedAtMillis)
        assertEquals("无法连接服务器", offline.loadError)
        assertEquals(listOf(1L), offline.templates.map { it.id })
        assertFalse(offline.hasMore)
        assertEquals("离线", offline.tagsError)
        assertTrue(offline.tagsFromCache)

        fail = false
        clock = 200L
        controller.refresh()
        val live = controller.state.value
        assertFalse(live.fromCache)
        assertNull(live.loadError)
        assertEquals(listOf(2L), live.templates.map { it.id })
        assertEquals(200L, cache.readList(server, SquareQuery())!!.cachedAtMillis)
    }

    @Test
    fun firstFailureWithoutCacheIsAnErrorInsteadOfInventedTemplates() = runBlocking {
        val api = ScriptedSquareApi().apply {
            listHandler = { failure("请求超时") }
            tagsHandler = { failure("请求超时") }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)

        controller.load()

        assertTrue(controller.state.value.templates.isEmpty())
        assertEquals("请求超时", controller.state.value.loadError)
        assertFalse(controller.state.value.fromCache)
        assertFalse(controller.state.value.loading)
    }

    @Test
    fun detailShowsMetadataWritesBackViewsAndFallsBackOnlyAfterFailure() = runBlocking {
        var clock = 80L
        var detailFailure = false
        val listed = template(1, "上肢推", views = 10).copy(
            userName = "列表作者",
            tags = listOf(TemplateTag(1, "胸部"))
        )
        val full = listed.copy(viewCount = 11, downloadCount = 9, totalSets = 8)
        val actions = listOf(TemplateActionPreview("哑铃卧推", 4), TemplateActionPreview("哑铃飞鸟", 4))
        val api = ScriptedSquareApi().apply {
            listHandler = { success(page(1, 1, listed)) }
            detailHandler = {
                if (detailFailure) failure("详情服务暂不可用")
                else success(detail(full, actions))
            }
        }
        val cache = MemoryTemplateSquareCache()
        val controller = TemplateSquareController(api, cache, server, now = { clock })
        controller.load()

        controller.openDetail(1)

        val fresh = controller.state.value.detail!!
        assertFalse(fresh.loading)
        assertFalse(fresh.fromCache)
        assertNull(fresh.error)
        assertEquals("列表作者", fresh.summary.authorLabel)
        assertEquals(actions, fresh.actions)
        assertEquals(8, fresh.totalSets)
        assertEquals(11, controller.state.value.templates.single().viewCount)
        assertNull(cache.readDetail(server, 1)?.detail?.collected?.takeIf { it })

        controller.closeDetail()
        detailFailure = true
        clock = 120L
        controller.openDetail(1)
        val cached = controller.state.value.detail!!
        assertTrue(cached.fromCache)
        assertEquals("详情服务暂不可用", cached.error)
        assertEquals(actions, cached.actions)
        assertEquals(11, cached.summary.viewCount)
        assertEquals(80L, cache.readDetail(server, 1)!!.cachedAtMillis)
    }

    @Test
    fun lateListAndDetailResponsesCannotOverwriteTheLatestSelectionOrClosedDialog() = runBlocking {
        val hot = CompletableDeferred<ApiResult<SquarePage>>()
        val latest = CompletableDeferred<ApiResult<SquarePage>>()
        val detailGate = CompletableDeferred<ApiResult<SquareTemplateDetail>>()
        var latestCalls = 0
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                when (query.sort) {
                    SquareSort.HOT -> hot.await()
                    SquareSort.LATEST -> if (query.page == 1 && query.tagId == null && latestCalls++ == 0) {
                        latest.await()
                    } else {
                        success(page(1, 1, template(9, "列表模板", views = 2)))
                    }
                }
            }
            detailHandler = { detailGate.await() }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)
        val oldJob = launch { controller.selectSort(SquareSort.HOT) }
        yield()
        val newJob = launch { controller.selectSort(SquareSort.LATEST) }
        yield()
        latest.complete(success(page(1, 1, template(20, "最新"))))
        yield()
        hot.complete(success(page(1, 1, template(10, "迟到"))))
        joinAll(oldJob, newJob)

        assertEquals(SquareSort.LATEST, controller.state.value.query.sort)
        assertEquals(listOf(20L), controller.state.value.templates.map { it.id })

        controller.selectTag(null)
        assertEquals(listOf(9L), controller.state.value.templates.map { it.id })
        val firstClick = launch { controller.openDetail(9) }
        yield()
        val secondClick = launch { controller.openDetail(9) }
        yield()
        assertEquals(1, api.detailRequests.count { it == 9L })
        controller.closeDetail()
        detailGate.complete(success(detail(template(9, "列表模板", views = 3), emptyList())))
        joinAll(firstClick, secondClick)

        assertNull(controller.state.value.detail)
        assertEquals(2, controller.state.value.templates.single().viewCount)
        assertTrue(controller.state.value.templates.single().id == 9L)
    }

    @Test
    fun latePaginationCannotRegressCountersWrittenBackByAnOpenDetail() = runBlocking {
        val secondPage = CompletableDeferred<ApiResult<SquarePage>>()
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                if (query.page == 1) {
                    success(page(1, 2, template(31, "甲", views = 2)))
                } else {
                    secondPage.await()
                }
            }
            detailHandler = {
                success(detail(template(31, "甲", views = 3), listOf(TemplateActionPreview("卧推", 4))))
            }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)
        controller.load()
        val paging = launch { controller.loadMore() }
        yield()
        controller.openDetail(31)
        secondPage.complete(
            success(page(2, 2, template(31, "甲旧值", views = 2), template(32, "乙")))
        )
        paging.join()

        val rows = controller.state.value.templates.associateBy { it.id }
        assertEquals(listOf(31L, 32L), rows.keys.toList())
        assertEquals(3, rows.getValue(31L).viewCount)
        assertEquals("甲", rows.getValue(31L).name)
        assertEquals(3, controller.state.value.detail!!.summary.viewCount)
    }

    @Test
    fun changingServerDropsOldRowsAndUsesTheNewSessionForDetail() = runBlocking {
        val api = ScriptedSquareApi().apply {
            listHandler = {
                success(
                    page(
                        1,
                        1,
                        if (currentServer == server) template(1, "旧服务器")
                        else template(2, "新服务器")
                    )
                )
            }
            detailHandler = { id ->
                success(detail(template(id, "新服务器", views = 4), emptyList()))
            }
        }
        val controller = TemplateSquareController(api, MemoryTemplateSquareCache(), server)
        controller.load()
        assertEquals(listOf(1L), controller.state.value.templates.map { it.id })

        controller.updateSource("http://new.fitnote.test", "jwt-new-server")
        assertTrue(controller.state.value.templates.isEmpty())
        controller.load()
        controller.openDetail(2)

        assertEquals(listOf(2L), controller.state.value.templates.map { it.id })
        assertEquals(listOf("jwt-new-server"), api.detailTokens)
    }

    @Test
    fun silentRefreshReplacesFirstPageWithoutLoadingAndSwallowsFailures() = runBlocking {
        var failList = false
        var rows = listOf(template(1, "旧一", views = 1), template(2, "旧二"))
        val api = ScriptedSquareApi().apply {
            listHandler = {
                if (failList) failure("维护中")
                else success(page(1, rows.size.toLong(), *rows.toTypedArray()))
            }
        }
        val cache = MemoryTemplateSquareCache()
        val controller = TemplateSquareController(api, cache, server)
        controller.load()
        // 模板广场固定按热门度排序：默认查询即 sort = HOT。
        assertEquals(SquareSort.HOT, controller.state.value.query.sort)
        assertEquals(listOf(1L, 2L), controller.state.value.templates.map { it.id })

        rows = listOf(template(2, "新二", views = 5), template(3, "新三"))
        controller.silentRefresh()
        assertEquals(listOf(2L, 3L), controller.state.value.templates.map { it.id })
        assertEquals("新二", controller.state.value.templates.first().name)
        assertFalse(controller.state.value.loading)
        assertFalse(controller.state.value.fromCache)
        assertNull(controller.state.value.loadError)
        assertEquals(listOf(2L, 3L), cache.readList(server, SquareQuery())!!.templates.map { it.id })

        // 静默刷新失败：保留当前内容、不产生 loading 或错误态。
        failList = true
        controller.silentRefresh()
        assertEquals(listOf(2L, 3L), controller.state.value.templates.map { it.id })
        assertFalse(controller.state.value.loading)
        assertNull(controller.state.value.loadError)
        assertFalse(controller.state.value.fromCache)
    }

    @Test
    fun silentRefreshSkipsPagedListAndClearsOfflineCacheBannerOnSuccess() = runBlocking {
        var failList = false
        val api = ScriptedSquareApi().apply {
            listHandler = { query ->
                when {
                    failList -> failure("离线")
                    query.page == 1 -> success(page(1, 3, template(1, "甲"), template(2, "乙")))
                    else -> success(page(2, 3, template(3, "丙")))
                }
            }
        }
        val cache = MemoryTemplateSquareCache()
        val controller = TemplateSquareController(api, cache, server)
        controller.load()
        controller.loadMore()
        assertEquals(2, controller.state.value.loadedPage)

        // 已加载多页时跳过静默刷新，避免列表长度变化导致滚动位置跳动。
        val callsBefore = api.listCalls.size
        controller.silentRefresh()
        assertEquals(callsBefore, api.listCalls.size)
        assertEquals(2, controller.state.value.loadedPage)

        // 同查询重新加载失败 → 走离线缓存横幅；服务恢复后静默刷新成功清掉横幅。
        controller.search("")
        failList = true
        controller.search("")
        assertTrue(controller.state.value.fromCache)
        assertEquals("离线", controller.state.value.loadError)
        failList = false
        controller.silentRefresh()
        assertFalse(controller.state.value.fromCache)
        assertNull(controller.state.value.loadError)
        assertFalse(controller.state.value.loading)
        assertEquals(listOf(1L, 2L), controller.state.value.templates.map { it.id })
    }

    private fun template(
        id: Long,
        name: String,
        views: Int = 0,
        tags: List<TemplateTag> = emptyList()
    ) = SquareTemplate(
        id = id,
        name = name,
        description = "描述$id",
        coverColor = "#379bff",
        actionCount = 1,
        totalSets = 3,
        isOfficial = 0,
        sortWeight = 0,
        viewCount = views,
        collectCount = 0,
        downloadCount = 5,
        createTime = "2026-12-14T12:00:00",
        userName = "作者$id",
        tags = tags
    )

    private fun detail(summary: SquareTemplate, actions: List<TemplateActionPreview>) =
        SquareTemplateDetail(
            summary = summary,
            actions = actions,
            totalSets = actions.sumOf { it.targetSets }.takeIf { it > 0 } ?: summary.totalSets,
            collected = false
        )

    private fun page(page: Int, total: Long, vararg templates: SquareTemplate) =
        SquarePage(total = total, page = page, templates = templates.toList())

    private fun success(value: SquarePage): ApiResult<SquarePage> = ApiResult.Success(value)

    private fun success(value: SquareTemplateDetail): ApiResult<SquareTemplateDetail> =
        ApiResult.Success(value)

    private fun success(value: List<TemplateTag>): ApiResult<List<TemplateTag>> =
        ApiResult.Success(value)

    private fun failure(message: String): ApiResult.Failure =
        ApiResult.Failure(ApiFailureKind.NETWORK, message)
}

private class ScriptedSquareApi : TemplateSquareApi {
    var currentServer: String = ""
    var listHandler: suspend (SquareQuery) -> ApiResult<SquarePage> = {
        ApiResult.Success(SquarePage(0, it.page, emptyList()))
    }
    var tagsHandler: suspend () -> ApiResult<List<TemplateTag>> = {
        ApiResult.Success(emptyList())
    }
    var detailHandler: suspend (Long) -> ApiResult<SquareTemplateDetail> = {
        ApiResult.Failure(ApiFailureKind.SERVER, "未配置详情")
    }
    val listCalls = mutableListOf<SquareQuery>()
    val detailRequests = mutableListOf<Long>()
    val detailTokens = mutableListOf<String?>()

    override suspend fun list(
        serverUrl: String,
        query: SquareQuery,
        timeoutMillis: Int
    ): ApiResult<SquarePage> {
        currentServer = serverUrl
        listCalls += query
        return listHandler(query)
    }

    override suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>> = tagsHandler()

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<SquareTemplateDetail> {
        detailRequests += id
        detailTokens += bearerToken
        return detailHandler(id)
    }
}

private class MemoryTemplateSquareCache : TemplateSquareCache {
    private val lists = linkedMapOf<Pair<String, SquareQuery>, CachedSquareList>()
    private val tags = linkedMapOf<String, CachedTemplateTags>()
    private val details = linkedMapOf<Pair<String, Long>, CachedTemplateDetail>()

    override fun readList(serverUrl: String, query: SquareQuery): CachedSquareList? =
        lists[serverUrl to query.copy(page = 1)]

    override fun writeList(value: CachedSquareList) {
        lists[value.serverUrl to value.query.copy(page = 1)] = value
    }

    override fun readTags(serverUrl: String): CachedTemplateTags? = tags[serverUrl]

    override fun writeTags(value: CachedTemplateTags) {
        tags[value.serverUrl] = value
    }

    override fun readDetail(serverUrl: String, id: Long): CachedTemplateDetail? =
        details[serverUrl to id]

    override fun writeDetail(value: CachedTemplateDetail) {
        details[value.serverUrl to value.templateId] = value
    }
}
