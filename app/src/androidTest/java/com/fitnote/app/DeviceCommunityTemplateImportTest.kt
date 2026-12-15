package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.community.CommunityFavorite
import com.fitnote.app.community.ExistingTemplateReason
import com.fitnote.app.community.RoomTemplateCommunityOperations
import com.fitnote.app.community.SquareTemplate
import com.fitnote.app.community.SquareTemplateDetail
import com.fitnote.app.community.TemplateActionPreview
import com.fitnote.app.community.TemplateCommunityApi
import com.fitnote.app.community.TemplateFavoriteStore
import com.fitnote.app.community.TemplateImportLinkStore
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceCommunityTemplateImportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val server = "http://fitnote.test"
    private val payload =
        """{"name":"上肢推","color":"#123456","actions":["哑铃卧推","哑铃飞鸟"],"actionSets":{"哑铃卧推":4,"哑铃飞鸟":3}}"""

    @Test
    fun confirmedImportMapsActionsReusesStableIdentityAndSurvivesRenaming() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putAction(ActionEntity("local-bench", "哑铃卧推"))
            dao.putTemplate(TemplateEntity("local-existing", "上肢推", "#000000", 0))
            dao.putTemplateAction(TemplateActionEntity("local-existing", "local-bench", 0, 2))
            val api = CommunityApiStub(payload)
            val favorites = MemoryFavoriteStore()
            val links = MemoryLinkStore()
            val operations = RoomTemplateCommunityOperations(api, db, favorites, links, now = { 100 })
            val detail = detail()

            val preview = (operations.previewImport(server, detail) as ApiResult.Success).value
            assertEquals(ExistingTemplateReason.SAME_NAME, preview.existingTemplateReason)
            assertEquals("local-existing", preview.existingTemplateId)
            assertEquals("local-bench", preview.actions[0].localActionId)
            assertFalse(preview.actions[0].createsAction)
            assertTrue(preview.actions[1].createsAction)
            assertEquals(0, api.downloadCalls)
            assertEquals(listOf("local-bench" to 2), dao.templateActions().map { it.actionId to it.targetSets })

            val first = operations.confirmImport(server, "token", "42", detail, preview)
            assertTrue(first is ApiResult.Success)
            assertEquals(1, api.downloadCalls)
            assertEquals("token", api.lastToken)
            assertEquals(listOf("local-existing"), dao.templates().map { it.id })
            val importedTemplate = dao.templates().single()
            assertEquals("上肢推", importedTemplate.name)
            assertEquals("#123456", importedTemplate.color)
            val importedLinks = dao.templateActions()
                .filter { it.templateId == importedTemplate.id }
                .sortedBy { it.position }
            assertEquals(listOf("local-bench", importedLinks[1].actionId), importedLinks.map { it.actionId })
            assertEquals(listOf(4, 3), importedLinks.map { it.targetSets })
            assertEquals(2, dao.actions().size)
            assertEquals("哑铃飞鸟", dao.actions().first { it.id == importedLinks[1].actionId }.name)

            dao.putTemplate(importedTemplate.copy(name = "我改过的上肢日"))
            val secondPreview = (operations.previewImport(server, detail) as ApiResult.Success).value
            assertEquals(ExistingTemplateReason.LINKED_COMMUNITY_TEMPLATE, secondPreview.existingTemplateReason)
            assertEquals("local-existing", secondPreview.existingTemplateId)
            assertTrue(operations.confirmImport(server, "token", "42", detail, secondPreview) is ApiResult.Success)
            assertEquals(1, dao.templates().size)
            assertEquals(2, dao.templateActions().size)
            assertEquals("上肢推", dao.templates().single().name)
        } finally {
            db.close()
        }
    }

    @Test
    fun serviceFailureAndLocalTransactionFailureLeaveEveryTemplateFactUntouched() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putAction(ActionEntity("local-bench", "哑铃卧推"))
            dao.putTemplate(TemplateEntity("local-existing", "上肢推", "#000000", 0))
            dao.putTemplateAction(TemplateActionEntity("local-existing", "local-bench", 0, 2))
            val beforeTemplates = dao.templates()
            val beforeLinks = dao.templateActions()
            val beforeActions = dao.actions()

            val api = CommunityApiStub(payload).apply {
                downloadResult = ApiResult.Failure(ApiFailureKind.NETWORK, "下载失败")
            }
            val operations = RoomTemplateCommunityOperations(
                api, db, MemoryFavoriteStore(), MemoryLinkStore(), now = { 100 }
            )
            val detail = detail()
            val preview = (operations.previewImport(server, detail) as ApiResult.Success).value

            val failed = operations.confirmImport(server, "token", "42", detail, preview)
            assertEquals("下载失败", (failed as ApiResult.Failure).message)
            assertEquals(beforeTemplates, dao.templates())
            assertEquals(beforeLinks, dao.templateActions())
            assertEquals(beforeActions, dao.actions())

            val rolledBack = operations.importWithFaultInjection(
                serverUrl = server,
                remoteId = 202,
                summary = detail.summary.copy(id = 202, name = "回滚模板"),
                templateData = """{"name":"回滚模板","actions":["哑铃卧推"],"actionSets":{"哑铃卧推":4}}""",
                beforeCommit = { throw IllegalStateException("模拟写入最后一步失败") }
            )
            assertTrue(rolledBack is ApiResult.Failure)
            assertEquals(beforeTemplates, dao.templates())
            assertEquals(beforeLinks, dao.templateActions())
            assertEquals(beforeActions, dao.actions())
        } finally {
            db.close()
        }
    }

    @Test
    fun favoritesAreScopedToTheServerAndSignedInAccount() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val store = MemoryFavoriteStore()
            val api = CommunityApiStub(payload)
            val operations = RoomTemplateCommunityOperations(api, db, store, MemoryLinkStore(), now = { 50 })
            val summary = detail().summary

            val collected = operations.setCollected(server, "token", "42", summary, true)
            assertTrue(collected is ApiResult.Success)
            assertNotNull(store.read(server, "42").singleOrNull())
            assertTrue(store.read(server, "another-user").isEmpty())
            assertTrue(store.read("http://other.fitnote.test", "42").isEmpty())

            api.collectionResult = ApiResult.Failure(ApiFailureKind.NETWORK, "服务不可用")
            val failed = operations.setCollected(server, "token", "42", summary.copy(collectCount = 3), false)
            assertTrue(failed is ApiResult.Failure)
            assertEquals(1, store.read(server, "42").size)
        } finally {
            db.close()
        }
    }

    private fun detail() = SquareTemplateDetail(
        summary = SquareTemplate(
            id = 101,
            name = "上肢推",
            description = "胸部训练",
            coverColor = "#abcdef",
            actionCount = 2,
            totalSets = 7,
            isOfficial = 1,
            sortWeight = 3,
            viewCount = 8,
            collectCount = 2,
            downloadCount = 9,
            createTime = "2026-12-15T06:00:00",
            userName = "教练甲",
            tags = emptyList()
        ),
        actions = listOf(TemplateActionPreview("哑铃卧推", 4), TemplateActionPreview("哑铃飞鸟", 3)),
        totalSets = 7,
        collected = false,
        templateData = payload
    )
}

private class CommunityApiStub(payload: String) : TemplateCommunityApi {
    var downloadResult: ApiResult<String> = ApiResult.Success(payload)
    var collectionResult: ApiResult<Unit> = ApiResult.Success(Unit)
    var downloadCalls = 0
    var lastToken: String? = null

    override suspend fun download(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<String> {
        downloadCalls++
        lastToken = bearerToken
        return downloadResult
    }

    override suspend fun collect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = collectionResult

    override suspend fun uncollect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = collectionResult
}

private class MemoryFavoriteStore : TemplateFavoriteStore {
    private val values = mutableListOf<CommunityFavorite>()

    override fun read(serverUrl: String, userId: String): List<CommunityFavorite> =
        values.filter { it.serverUrl == serverUrl && it.userId == userId }
            .sortedByDescending { it.confirmedAtMillis }

    override fun upsert(favorite: CommunityFavorite) {
        values.removeAll {
            it.serverUrl == favorite.serverUrl &&
                it.userId == favorite.userId &&
                it.template.id == favorite.template.id
        }
        values += favorite
    }

    override fun remove(serverUrl: String, userId: String, templateId: Long) {
        values.removeAll {
            it.serverUrl == serverUrl && it.userId == userId && it.template.id == templateId
        }
    }
}

private class MemoryLinkStore : TemplateImportLinkStore {
    private val values = mutableMapOf<Pair<String, Long>, String>()

    override fun read(serverUrl: String, remoteTemplateId: Long): String? =
        values[serverUrl to remoteTemplateId]

    override fun write(serverUrl: String, remoteTemplateId: Long, localTemplateId: String) {
        values[serverUrl to remoteTemplateId] = localTemplateId
    }
}
