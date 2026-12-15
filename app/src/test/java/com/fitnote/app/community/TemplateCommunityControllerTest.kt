package com.fitnote.app.community

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateCommunityControllerTest {
    private val server = "http://fitnote.test"
    private val token = "token-alice"
    private val userId = "42"

    @Test
    fun failedCollectionNeverPretendsTheTemplateWasCollected() = runBlocking {
        val browser = SquareApiStub()
        val operations = CommunityOperationsStub().apply {
            collectionResult = failure("服务拒绝收藏")
        }
        val controller = signedInController(browser, operations)
        controller.load()
        controller.openDetail(101)

        controller.toggleCollection()

        val detail = controller.state.value.detail!!
        assertFalse(detail.collected)
        assertEquals(2, detail.summary.collectCount)
        assertEquals("服务拒绝收藏", controller.state.value.collectionError)
        assertTrue(controller.state.value.favorites.isEmpty())
        assertFalse(controller.state.value.collectionBusy)
    }

    @Test
    fun detailResponseIsAuthoritativeForMembershipAndPopulatesFavorites() = runBlocking {
        val browser = SquareApiStub().apply { detailCollected = true }
        val operations = CommunityOperationsStub()

        val controller = signedInController(browser, operations)
        controller.load()
        controller.openDetail(101)

        assertTrue(controller.state.value.detail!!.collected)
        assertEquals(listOf(101L), controller.state.value.favorites.map { it.template.id })
        assertEquals(1, operations.rememberedDetails)
    }

    @Test
    fun successfulCollectionAndRemovalFollowServerConfirmations() = runBlocking {
        val operations = CommunityOperationsStub().apply {
            collectionResult = ApiResult.Success(CommunityCollectionResult(true, 3, favorite(collectCount = 3)))
        }
        val controller = signedInController(SquareApiStub(), operations)
        controller.load()
        controller.openDetail(101)

        controller.toggleCollection()
        assertTrue(controller.state.value.detail!!.collected)
        assertEquals(3, controller.state.value.detail!!.summary.collectCount)
        assertEquals(listOf(101L), controller.state.value.favorites.map { it.template.id })

        operations.collectionResult =
            ApiResult.Success(CommunityCollectionResult(false, 2, favorite(collectCount = 2)))
        controller.toggleCollection()
        assertFalse(controller.state.value.detail!!.collected)
        assertEquals(2, controller.state.value.detail!!.summary.collectCount)
        assertTrue(controller.state.value.favorites.isEmpty())
    }

    @Test
    fun importRequiresConfirmationAndRepeatedClicksIssueOneDownload() = runBlocking {
        val gate = CompletableDeferred<ApiResult<CommunityImportResult>>()
        val operations = CommunityOperationsStub().apply {
            confirmHandler = { gate.await() }
        }
        val controller = signedInController(SquareApiStub(), operations)
        controller.load()
        controller.openDetail(101)

        controller.requestImport()
        assertEquals("上肢推", controller.state.value.importPreview?.templateName)
        assertEquals(0, operations.confirmCalls)

        val first = launch { controller.confirmImport() }
        yield()
        val second = launch { controller.confirmImport() }
        yield()
        gate.complete(
            ApiResult.Success(CommunityImportResult("community:abc", "上肢推", 10))
        )
        first.join()
        second.join()

        assertEquals(1, operations.confirmCalls)
        assertNull(controller.state.value.importPreview)
        assertEquals(10, controller.state.value.detail!!.summary.downloadCount)
        assertEquals("已导入本地模板「上肢推」", controller.state.value.importMessage)
        assertFalse(controller.state.value.importing)
    }

    @Test
    fun failedImportKeepsDownloadCountAndCanBeRetried() = runBlocking {
        val operations = CommunityOperationsStub().apply {
            confirmHandler = { failure("下载失败，本地模板未改变") }
        }
        val controller = signedInController(SquareApiStub(), operations)
        controller.load()
        controller.openDetail(101)
        controller.requestImport()

        controller.confirmImport()

        assertEquals(9, controller.state.value.detail!!.summary.downloadCount)
        assertEquals("下载失败，本地模板未改变", controller.state.value.importError)
        assertEquals("上肢推", controller.state.value.importPreview?.templateName)
        assertFalse(controller.state.value.importing)
    }

    @Test
    fun signedOutUserGetsExplicitLoginStateWithoutRemoteMutation() = runBlocking {
        val operations = CommunityOperationsStub()
        val controller = TemplateSquareController(
            api = SquareApiStub(),
            cache = EmptySquareCache(),
            serverUrl = server,
            community = operations
        )
        controller.load()
        controller.openDetail(101)

        controller.requestImport()
        controller.toggleCollection()

        assertEquals("登录后才能导入社区模板", controller.state.value.importError)
        assertEquals("登录后才能收藏模板", controller.state.value.collectionError)
        assertEquals(0, operations.collectionCalls)
        assertEquals(0, operations.confirmCalls)
    }

    private fun signedInController(
        browser: SquareApiStub,
        operations: CommunityOperationsStub
    ): TemplateSquareController = TemplateSquareController(
        api = browser,
        cache = EmptySquareCache(),
        serverUrl = server,
        bearerToken = token,
        community = operations
    ).also { it.updateSource(server, token, userId) }

    private class SquareApiStub : TemplateSquareApi {
        private val summary = summary()
        var detailCollected = false
        override suspend fun list(
            serverUrl: String,
            query: SquareQuery,
            timeoutMillis: Int
        ): ApiResult<SquarePage> = ApiResult.Success(SquarePage(1, 1, listOf(summary)))

        override suspend fun tags(
            serverUrl: String,
            timeoutMillis: Int
        ): ApiResult<List<TemplateTag>> = ApiResult.Success(emptyList())

        override suspend fun detail(
            serverUrl: String,
            id: Long,
            bearerToken: String?,
            timeoutMillis: Int
        ): ApiResult<SquareTemplateDetail> = ApiResult.Success(
            SquareTemplateDetail(
                summary = summary,
                actions = listOf(TemplateActionPreview("哑铃卧推", 4)),
                totalSets = 4,
                collected = detailCollected,
                templateData = """{"name":"上肢推","actions":["哑铃卧推"],"actionSets":{"哑铃卧推":4}}"""
            )
        )
    }

    private class CommunityOperationsStub : TemplateCommunityOperations {
        var collectionResult: ApiResult<CommunityCollectionResult> =
            ApiResult.Success(CommunityCollectionResult(true, 3, favorite(collectCount = 3)))
        var confirmHandler: suspend (CommunityImportPreview) -> ApiResult<CommunityImportResult> = {
            ApiResult.Success(CommunityImportResult("community:abc", it.templateName, 10))
        }
        var collectionCalls = 0
        var confirmCalls = 0
        var rememberedDetails = 0

        override suspend fun previewImport(
            serverUrl: String,
            detail: SquareTemplateDetail
        ): ApiResult<CommunityImportPreview> = ApiResult.Success(preview())

        override suspend fun confirmImport(
            serverUrl: String,
            accessToken: String,
            userId: String,
            detail: SquareTemplateDetail,
            preview: CommunityImportPreview
        ): ApiResult<CommunityImportResult> {
            confirmCalls++
            return confirmHandler(preview)
        }

        override suspend fun setCollected(
            serverUrl: String,
            accessToken: String,
            userId: String,
            template: SquareTemplate,
            collect: Boolean
        ): ApiResult<CommunityCollectionResult> {
            collectionCalls++
            return collectionResult
        }

        override fun favorites(serverUrl: String, userId: String): List<CommunityFavorite> =
            emptyList()

        override fun recordAuthoritativeDetail(
            serverUrl: String,
            userId: String,
            detail: SquareTemplateDetail
        ) {
            rememberedDetails++
        }
    }

    private class EmptySquareCache : TemplateSquareCache {
        override fun readList(serverUrl: String, query: SquareQuery): CachedSquareList? = null
        override fun writeList(value: CachedSquareList) = Unit
        override fun readTags(serverUrl: String): CachedTemplateTags? = null
        override fun writeTags(value: CachedTemplateTags) = Unit
        override fun readDetail(serverUrl: String, id: Long): CachedTemplateDetail? = null
        override fun writeDetail(value: CachedTemplateDetail) = Unit
    }

    private companion object {
        fun summary() = SquareTemplate(
            id = 101,
            name = "上肢推",
            description = "胸部训练",
            coverColor = "#379bff",
            actionCount = 1,
            totalSets = 4,
            isOfficial = 1,
            sortWeight = 3,
            viewCount = 7,
            collectCount = 2,
            downloadCount = 9,
            createTime = "2026-12-15T06:00:00",
            userName = "教练甲",
            tags = emptyList()
        )

        fun favorite(collectCount: Int) = CommunityFavorite(
            serverUrl = "http://fitnote.test",
            userId = "42",
            template = summary().copy(collectCount = collectCount),
            confirmedAtMillis = 100
        )

        fun preview() = CommunityImportPreview(
            serverUrl = "http://fitnote.test",
            remoteTemplateId = 101,
            templateName = "上肢推",
            color = "#379BFF",
            existingTemplateId = null,
            existingTemplateReason = null,
            actions = listOf(
                CommunityImportAction("哑铃卧推", 4, "local-bench", "哑铃卧推", false)
            )
        )

        fun failure(message: String): ApiResult.Failure =
            ApiResult.Failure(ApiFailureKind.NETWORK, message)
    }
}
