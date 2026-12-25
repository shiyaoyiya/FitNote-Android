package com.fitnote.app.planshare

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSharingControllerTest {

    private val server = "http://127.0.0.1:8088"

    private fun sampleSnapshot() = PlanSnapshot(
        version = 1, mode = "cycle", length = 2,
        days = listOf(
            SnapshotDay(1, SnapshotDay.KIND_TRAINING, "胸部", "#378BFF", listOf(SnapshotAction("卧推", 4))),
            SnapshotDay(2, SnapshotDay.KIND_REST, null, null, emptyList())
        )
    )

    private fun record(id: Long, status: PlanShareStatus = PlanShareStatus.APPROVED) = MyPlanRecord(
        id = id, name = "计划 $id", description = "", coverColor = "#378BFF", mode = "cycle", length = 3,
        trainingDayCount = 2, templateCount = 1, actionCount = 2, totalSets = 8, dayStrip = emptyList(),
        viewCount = 10, downloadCount = 1, createTime = null, userName = "我",
        tags = emptyList(), status = status, rejectReason = null, rejectDays = emptyList(),
        auditTime = null, shareCode = "ABC${id}", shareUrl = null
    )

    private inner class FakeApi : PlanSharingApi {
        var shareHandler: (SharePlanRequest) -> ApiResult<PublishedPlan> =
            { ApiResult.Success(PublishedPlan(55L)) }
        var mineHandler: (Int, Int, String) -> ApiResult<MyPlanPage> =
            { _, _, _ -> ApiResult.Success(MyPlanPage(0, 1, emptyList())) }
        var updateHandler: (Long, SharedPlanUpdate) -> ApiResult<Unit> = { _, _ -> ApiResult.Success(Unit) }
        var offlineHandler: (Long) -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        var resubmitHandler: (Long) -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        var shareCalls = mutableListOf<SharePlanRequest>()
        var updateCalls = mutableListOf<Pair<Long, SharedPlanUpdate>>()
        var offlineCalls = mutableListOf<Long>()
        var resubmitCalls = mutableListOf<Long>()

        override suspend fun share(
            serverUrl: String, bearerToken: String, request: SharePlanRequest, timeoutMillis: Int
        ) = shareHandler(request).also { shareCalls += request }

        override suspend fun mine(
            serverUrl: String, bearerToken: String, page: Int, size: Int, keyword: String, timeoutMillis: Int
        ) = mineHandler(page, size, keyword)

        override suspend fun update(
            serverUrl: String, bearerToken: String, id: Long, request: SharedPlanUpdate, timeoutMillis: Int
        ) = updateHandler(id, request).also { updateCalls += id to request }

        override suspend fun offline(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int) =
            offlineHandler(id).also { offlineCalls += id }

        override suspend fun resubmit(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int) =
            resubmitHandler(id).also { resubmitCalls += id }

        override suspend fun tags(serverUrl: String, timeoutMillis: Int) =
            ApiResult.Success(listOf(PlanTag(1, "胸部"), PlanTag(2, "腿部")))
    }

    private inner class FakeSource(var result: Result<FrozenLocalPlan>? = null) : LocalPlanShareSource {
        override suspend fun freeze(): Result<FrozenLocalPlan> = result ?: Result.success(
            FrozenLocalPlan(sampleSnapshot(), "cycle", 2)
        )
    }

    private fun controller(api: FakeApi = FakeApi(), source: FakeSource = FakeSource(), token: String? = "jwt") =
        PlanSharingController(api, source, server, token)

    @Test
    fun loadWithoutSessionKeepsListEmpty() = runBlocking {
        val c = controller(token = null)
        c.load()
        assertTrue(c.state.value.shares.isEmpty())
        assertTrue(c.state.value.requiresLogin)
    }

    @Test
    fun mineParsesRecordsAndStatuses() = runBlocking {
        val api = FakeApi().apply {
            mineHandler = { _, _, _ ->
                ApiResult.Success(MyPlanPage(2, 1, listOf(record(21), record(22, PlanShareStatus.REJECTED))))
            }
        }
        val c = controller(api)
        c.load()
        assertEquals(2, c.state.value.shares.size)
        assertEquals(PlanShareStatus.REJECTED, c.state.value.shares[1].status)
    }

    @Test
    fun beginPublishOpensFrozenForm() = runBlocking {
        val c = controller()
        c.beginPublish()
        val form = c.state.value.form
        assertNotNull(form)
        assertEquals(ShareFormMode.PUBLISH, form!!.mode)
        assertNotNull(form.frozenSnapshot)
        assertEquals("#378BFF", form.coverColor)
    }

    @Test
    fun beginPublishReportsInvalidLocalPlan() = runBlocking {
        val source = FakeSource(Result.failure(IllegalArgumentException("循环计划最长 14 天")))
        val c = controller(source = source)
        c.beginPublish()
        assertNotNull(c.state.value.message)
        assertTrue(c.state.value.form == null)
    }

    @Test
    fun longNameIsRejectedBeforeSubmitting() = runBlocking {
        val api = FakeApi()
        val c = controller(api)
        c.beginPublish()
        c.updateFields("名".repeat(51), "描述", "#378BFF", emptyList())
        c.submitForm()
        assertTrue(api.shareCalls.isEmpty())
        assertNotNull(c.state.value.form?.fieldErrors?.get(ShareField.NAME))
    }

    @Test
    fun validPublishSubmitsSnapshotAndClosesForm() = runBlocking {
        val api = FakeApi()
        val c = controller(api)
        c.beginPublish()
        c.updateFields("我的计划", "描述内容", "#18B68C", listOf(1L))
        c.submitForm()
        assertEquals(1, api.shareCalls.size)
        val request = api.shareCalls.first()
        assertEquals("我的计划", request.name)
        assertEquals("#18B68C", request.coverColor)
        assertTrue(request.planData.isNotBlank())
        assertTrue(PlanSnapshotCodec.decode(request.planData).isSuccess)
        assertTrue(c.state.value.form == null)
        assertNotNull(c.state.value.message)
    }

    @Test
    fun offlineAndResubmitReachApi() = runBlocking {
        val api = FakeApi()
        val c = controller(api)
        c.load()
        api.mineHandler = { _, _, _ -> ApiResult.Success(MyPlanPage(2, 1, listOf(record(21), record(22, PlanShareStatus.REJECTED)))) }
        c.refresh()

        c.requestOffline(21)
        c.confirmOffline()
        assertEquals(listOf(21L), api.offlineCalls)

        c.resubmit(22)
        assertEquals(listOf(22L), api.resubmitCalls)
    }

    @Test
    fun updateEditsExistingRecord() = runBlocking {
        val api = FakeApi().apply {
            mineHandler = { _, _, _ -> ApiResult.Success(MyPlanPage(1, 1, listOf(record(21)))) }
        }
        val c = controller(api)
        c.load()
        c.beginEdit(21)
        assertNotNull(c.state.value.form)
        c.updateFields("改名", "新描述", "#8B6CE8", listOf(2L))
        c.submitForm()
        assertEquals(21L, api.updateCalls.first().first)
        assertEquals("改名", api.updateCalls.first().second.name)
    }
}
