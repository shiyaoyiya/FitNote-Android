package com.fitnote.app.planshare

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.data.PlanShareImportEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSquareControllerTest {

    private val server = "http://127.0.0.1:8088"

    private fun summary(id: Long, name: String = "计划 $id") = PlanSummary(
        id = id, name = name, description = "", coverColor = "#378BFF", mode = "cycle", length = 3,
        trainingDayCount = 2, templateCount = 1, actionCount = 2, totalSets = 8,
        dayStrip = emptyList(), viewCount = 10, downloadCount = 1,
        createTime = null, userName = "作者", tags = emptyList()
    )

    private fun validSnapshot() = PlanSnapshot(
        version = 1, mode = "cycle", length = 2,
        days = listOf(
            SnapshotDay(1, SnapshotDay.KIND_TRAINING, "胸部", "#378BFF", listOf(SnapshotAction("卧推", 4))),
            SnapshotDay(2, SnapshotDay.KIND_REST, null, null, emptyList())
        )
    )

    private inner class FakeSquareApi : PlanSquareApi {
        var listHandler: (PlanQuery) -> ApiResult<PlanPage> = { ApiResult.Success(PlanPage(0, 1, emptyList())) }
        var tagsHandler: () -> ApiResult<List<PlanTag>> = { ApiResult.Success(emptyList()) }
        var detailHandler: (Long, String?) -> ApiResult<PlanDetail> =
            { id, _ -> ApiResult.Success(PlanDetail(summary(id), emptyList())) }
        val listCalls = mutableListOf<PlanQuery>()

        override suspend fun list(serverUrl: String, query: PlanQuery, timeoutMillis: Int): ApiResult<PlanPage> {
            listCalls.add(query)
            return listHandler(query)
        }

        override suspend fun tags(serverUrl: String, timeoutMillis: Int) = tagsHandler()

        override suspend fun detail(serverUrl: String, id: Long, bearerToken: String?, timeoutMillis: Int) =
            detailHandler(id, bearerToken)
    }

    private inner class FakeCommunityApi : PlanCommunityApi {
        var downloadHandler: (Long, String) -> ApiResult<PlanDownload> =
            { _, _ -> ApiResult.Failure(ApiFailureKind.SERVER, "未配置") }

        override suspend fun download(serverUrl: String, id: Long, bearerToken: String, timeoutMillis: Int) =
            downloadHandler(id, bearerToken)
    }

    private inner class FakeOperations(var prior: PlanShareImportEntity? = null) : PlanImportOperations {
        var appliedCount = 0
        var appliedRemoteId: Long? = null

        override suspend fun planImport(snapshot: PlanSnapshot) =
            PlanImportPlan(emptyList(), emptyList())

        override suspend fun applyImport(
            serverUrl: String, remotePlanId: Long, snapshot: PlanSnapshot, plan: PlanImportPlan
        ) = RoomPlanImportCoordinator.ApplyResult(emptyList(), snapshot.mode, snapshot.length)
            .also { appliedCount++; appliedRemoteId = remotePlanId }

        override suspend fun priorImport(serverUrl: String, remotePlanId: Long) = prior
    }

    private inner class MemoryCache : PlanSquareCache {
        var cachedList: CachedPlanList? = null
        override fun readList(serverUrl: String, query: PlanQuery) = cachedList?.takeIf { it.serverUrl == serverUrl }
        override fun writeList(value: CachedPlanList) { cachedList = value }
        override fun readTags(serverUrl: String) = null
        override fun writeTags(value: CachedPlanTags) = Unit
        override fun readDetail(serverUrl: String, id: Long) = null
        override fun writeDetail(value: CachedPlanDetail) = Unit
    }

    private fun controller(
        api: FakeSquareApi = FakeSquareApi(),
        community: FakeCommunityApi = FakeCommunityApi(),
        operations: FakeOperations = FakeOperations(),
        cache: PlanSquareCache = MemoryCache(),
        token: String? = null
    ) = PlanSquareController(api, community, operations, cache, server, token)

    @Test
    fun loadPopulatesLiveList() = runBlocking {
        val api = FakeSquareApi().apply {
            listHandler = { ApiResult.Success(PlanPage(2, 1, listOf(summary(11), summary(12)))) }
        }
        val controller = controller(api = api)

        controller.load()
        val state = controller.state.value
        assertEquals(2, state.plans.size)
        assertEquals(2L, state.total)
        assertFalse(state.loading)
        assertFalse(state.fromCache)
    }

    @Test
    fun searchDeduplicatesAndPaginates() = runBlocking {
        val records = (1..43).map { summary(it.toLong()) }
        val api = FakeSquareApi().apply {
            listHandler = { query ->
                val start = (query.page - 1) * query.size
                ApiResult.Success(PlanPage(records.size.toLong(), query.page, records.drop(start).take(query.size)))
            }
        }
        val controller = controller(api = api)

        controller.search("训练")
        assertEquals(20, controller.state.value.plans.size)
        assertTrue(controller.state.value.hasMore)

        controller.loadMore()
        assertEquals(40, controller.state.value.plans.size)
        assertTrue(controller.state.value.hasMore)

        controller.loadMore()
        assertEquals(43, controller.state.value.plans.size)
        assertFalse(controller.state.value.hasMore)
    }

    @Test
    fun offlineFallsBackToCache() = runBlocking {
        val good = FakeSquareApi().apply {
            listHandler = { ApiResult.Success(PlanPage(1, 1, listOf(summary(1)))) }
        }
        val cache = MemoryCache()
        controller(api = good, cache = cache).load()

        val offline = FakeSquareApi().apply {
            listHandler = { ApiResult.Failure(ApiFailureKind.NETWORK, "离线") }
        }
        val offlineController = controller(api = offline, cache = cache)
        offlineController.load()

        val state = offlineController.state.value
        assertTrue(state.fromCache)
        assertEquals(1, state.plans.size)
        assertEquals("离线", state.loadError)
    }

    @Test
    fun requestImportRequiresLogin() = runBlocking {
        val controller = controller()
        controller.requestImport()
        assertNotNull(controller.state.value.importError)
        assertTrue(controller.state.value.importPreview == null)
    }

    @Test
    fun requestImportParsesSnapshotAndFlagsRepeat() = runBlocking {
        val api = FakeSquareApi().apply {
            listHandler = { ApiResult.Success(PlanPage(1, 1, listOf(summary(11)))) }
        }
        val community = FakeCommunityApi().apply {
            downloadHandler = { _, _ ->
                ApiResult.Success(PlanDownload(summary(11), PlanSnapshotCodec.encode(validSnapshot())))
            }
        }
        val operations = FakeOperations(
            prior = PlanShareImportEntity("p1", server, 11L, 0L, "[]")
        )
        val c = controller(api, community, operations)
        c.updateSource(server, "jwt", "user-1")
        c.load()
        c.openDetail(11L)

        c.requestImport()
        val preview = c.state.value.importPreview
        assertNotNull(preview)
        assertTrue(preview!!.repeated)
        assertEquals("cycle", preview.snapshot.mode)
    }

    @Test
    fun invalidDownloadPayloadIsRejectedWithoutPreview() = runBlocking {
        val api = FakeSquareApi().apply {
            listHandler = { ApiResult.Success(PlanPage(1, 1, listOf(summary(11)))) }
        }
        val community = FakeCommunityApi().apply {
            downloadHandler = { _, _ -> ApiResult.Success(PlanDownload(summary(11), "not-json")) }
        }
        val c = controller(api, community = community)
        c.updateSource(server, "jwt", "user-1")
        c.load()
        c.openDetail(11L)

        c.requestImport()
        assertTrue(c.state.value.importPreview == null)
        assertNotNull(c.state.value.importError)
    }

    @Test
    fun confirmImportAppliesPlanAndClearsPreview() = runBlocking {
        val api = FakeSquareApi().apply {
            listHandler = { ApiResult.Success(PlanPage(1, 1, listOf(summary(11)))) }
        }
        val community = FakeCommunityApi().apply {
            downloadHandler = { _, _ ->
                ApiResult.Success(PlanDownload(summary(11), PlanSnapshotCodec.encode(validSnapshot())))
            }
        }
        val operations = FakeOperations()
        val c = controller(api, community = community, operations = operations)
        c.updateSource(server, "jwt", "user-1")
        c.load()
        c.openDetail(11L)

        c.requestImport()
        assertNotNull(c.state.value.importPreview)
        c.confirmImport()

        assertEquals(1, operations.appliedCount)
        assertEquals(11L, operations.appliedRemoteId)
        assertTrue(c.state.value.importPreview == null)
        assertNotNull(c.state.value.importMessage)
    }
}
