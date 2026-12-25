package com.fitnote.app.community

import androidx.room.withTransaction
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest

class RoomTemplateCommunityOperations(
    private val api: TemplateCommunityApi,
    private val db: AppDatabase,
    private val favoriteStore: TemplateFavoriteStore,
    private val importLinks: TemplateImportLinkStore,
    private val now: () -> Long = System::currentTimeMillis
) : TemplateCommunityOperations {
    private val dao = db.dao()

    override suspend fun previewImport(
        serverUrl: String,
        detail: SquareTemplateDetail
    ): ApiResult<CommunityImportPreview> {
        return try {
            val payload = TemplatePayloadParser.parse(detail.templateData, detail.summary)
            ApiResult.Success(plan(normalizeServer(serverUrl), detail.summary.id, detail.summary, payload, dao.actions(), dao.templates()))
        } catch (error: IllegalArgumentException) {
            invalid(error.message ?: "社区模板内容无效，无法导入")
        }
    }

    override suspend fun confirmImport(
        serverUrl: String,
        accessToken: String,
        userId: String,
        detail: SquareTemplateDetail,
        preview: CommunityImportPreview
    ): ApiResult<CommunityImportResult> {
        if (userId.isBlank() || accessToken.isBlank()) {
            return ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "登录后才能导入社区模板")
        }
        val source = normalizeServer(serverUrl)
        if (preview.serverUrl != source || preview.remoteTemplateId != detail.summary.id) {
            return invalid("导入预览已过期，请关闭后重新打开模板")
        }
        val shareCode = detail.shareCode?.trim()?.takeIf { it.isNotEmpty() }
        val downloaded = when (
            val result = if (shareCode != null) {
                api.downloadByCode(source, shareCode, accessToken, TIMEOUT_MILLIS)
            } else {
                api.download(source, detail.summary.id, accessToken, TIMEOUT_MILLIS)
            }
        ) {
            is ApiResult.Failure -> return result
            is ApiResult.Success -> result.value
        }
        val payload = try {
            TemplatePayloadParser.parse(downloaded, detail.summary)
        } catch (error: IllegalArgumentException) {
            return invalid(error.message ?: "服务器返回的模板内容无效，本地模板未改变")
        }
        if (!sameConfirmedContent(preview, payload)) {
            return invalid("模板内容在确认前发生了变化，请重新预览后再导入")
        }
        return importPayload(
            serverUrl = source,
            remoteId = detail.summary.id,
            summary = detail.summary,
            payload = payload,
            confirmedPreview = preview
        )
    }

    internal suspend fun importWithFaultInjection(
        serverUrl: String,
        remoteId: Long,
        summary: SquareTemplate,
        templateData: String,
        beforeCommit: suspend () -> Unit
    ): ApiResult<CommunityImportResult> {
        val source = normalizeServer(serverUrl)
        val payload = try {
            TemplatePayloadParser.parse(templateData, summary)
        } catch (error: IllegalArgumentException) {
            return invalid(error.message ?: "模板内容无效")
        }
        val preview = try {
            plan(source, remoteId, summary, payload, dao.actions(), dao.templates())
        } catch (error: IllegalArgumentException) {
            return invalid(error.message ?: "模板内容无效")
        }
        return importPayload(source, remoteId, summary, payload, preview, beforeCommit)
    }

    private suspend fun importPayload(
        serverUrl: String,
        remoteId: Long,
        summary: SquareTemplate,
        payload: ParsedCommunityTemplate,
        confirmedPreview: CommunityImportPreview,
        beforeCommit: suspend () -> Unit = {}
    ): ApiResult<CommunityImportResult> {
        return try {
            val result = db.withTransaction {
                val actions = dao.actions()
                val templates = dao.templates()
                val fresh = plan(serverUrl, remoteId, summary, payload, actions, templates)
                require(sameConfirmedContent(confirmedPreview, payload)) {
                    "模板内容在确认前发生了变化，请重新预览后再导入"
                }
                val existing = fresh.existingTemplateId?.let { id -> templates.firstOrNull { it.id == id } }
                val targetId = existing?.id ?: stableId("community", "$serverUrl|$remoteId")
                val timestamp = now()
                val actionsById = actions.associateBy { it.id }
                fresh.actions.filter { it.createsAction }.forEach { mapping ->
                    val actionId = requireNotNull(mapping.localActionId)
                    val existingAction = actionsById[actionId]
                    dao.putAction(
                        existingAction?.copy(
                            name = mapping.remoteName,
                            deletedAt = null,
                            archived = false
                        ) ?: ActionEntity(
                            id = actionId,
                            name = mapping.remoteName,
                            createdAt = timestamp,
                            archived = false
                        )
                    )
                }
                val position = existing?.position
                    ?: (templates.filter { it.deletedAt == null }.maxOfOrNull { it.position }?.plus(1) ?: 0)
                dao.putTemplate(
                    TemplateEntity(
                        id = targetId,
                        name = fresh.templateName,
                        color = fresh.color,
                        position = position,
                        deletedAt = null
                    )
                )
                dao.deleteTemplateActions(targetId)
                dao.putTemplateActions(
                    fresh.actions.mapIndexed { index, mapping ->
                        TemplateActionEntity(
                            templateId = targetId,
                            actionId = requireNotNull(mapping.localActionId),
                            position = index,
                            targetSets = mapping.targetSets
                        )
                    }
                )
                beforeCommit()
                CommunityImportResult(
                    localTemplateId = targetId,
                    templateName = fresh.templateName,
                    downloadCount = summary.downloadCount + 1
                )
            }
            importLinks.write(serverUrl, remoteId, result.localTemplateId)
            ApiResult.Success(result)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            invalid(error.message ?: "导入失败，本地模板未改变")
        }
    }

    override suspend fun setCollected(
        serverUrl: String,
        accessToken: String,
        userId: String,
        template: SquareTemplate,
        collect: Boolean
    ): ApiResult<CommunityCollectionResult> {
        if (userId.isBlank() || accessToken.isBlank()) {
            return ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "登录后才能管理收藏")
        }
        val source = normalizeServer(serverUrl)
        val result = if (collect) {
            api.collect(source, template.id, accessToken, TIMEOUT_MILLIS)
        } else {
            api.uncollect(source, template.id, accessToken, TIMEOUT_MILLIS)
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val count = if (collect) {
                    template.collectCount + 1
                } else {
                    (template.collectCount - 1).coerceAtLeast(0)
                }
                val favorite = if (collect) {
                    CommunityFavorite(
                        serverUrl = source,
                        userId = userId,
                        template = template.copy(collectCount = count),
                        confirmedAtMillis = now()
                    ).also(favoriteStore::upsert)
                } else {
                    favoriteStore.remove(source, userId, template.id)
                    null
                }
                ApiResult.Success(CommunityCollectionResult(collect, count, favorite))
            }
        }
    }

    override fun favorites(serverUrl: String, userId: String): List<CommunityFavorite> =
        if (userId.isBlank()) emptyList() else favoriteStore.read(normalizeServer(serverUrl), userId)

    override suspend fun refreshFavorites(
        serverUrl: String,
        accessToken: String,
        userId: String,
        timeoutMillis: Int
    ): ApiResult<List<CommunityFavorite>> {
        if (accessToken.isBlank() || userId.isBlank()) {
            return ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "登录后才能查看收藏")
        }
        val source = normalizeServer(serverUrl)
        val templates = mutableListOf<SquareTemplate>()
        var pageNumber = 1
        var expectedTotal = Long.MAX_VALUE
        while (templates.size.toLong() < expectedTotal && pageNumber <= MAX_FAVORITE_PAGES) {
            when (val result = api.collections(
                source, pageNumber, FAVORITE_PAGE_SIZE, accessToken, timeoutMillis
            )) {
                is ApiResult.Failure -> return result
                is ApiResult.Success -> {
                    expectedTotal = result.value.total.coerceAtLeast(0)
                    val unique = result.value.templates.filter { row ->
                        templates.none { it.id == row.id }
                    }
                    templates += unique
                    if (result.value.templates.isEmpty() || unique.isEmpty() ||
                        templates.size.toLong() >= expectedTotal
                    ) break
                    pageNumber++
                }
            }
        }
        val favorites = templates.map {
            CommunityFavorite(source, userId, it, now())
        }
        favoriteStore.replace(source, userId, favorites)
        return ApiResult.Success(favorites)
    }

    override fun recordAuthoritativeDetail(
        serverUrl: String,
        userId: String,
        detail: SquareTemplateDetail
    ) {
        if (userId.isBlank()) return
        val source = normalizeServer(serverUrl)
        if (detail.collected) {
            favoriteStore.upsert(
                CommunityFavorite(
                    serverUrl = source,
                    userId = userId,
                    template = detail.summary,
                    confirmedAtMillis = now()
                )
            )
        } else {
            favoriteStore.remove(source, userId, detail.summary.id)
        }
    }

    private fun plan(
        serverUrl: String,
        remoteId: Long,
        summary: SquareTemplate,
        payload: ParsedCommunityTemplate,
        actions: List<ActionEntity>,
        templates: List<TemplateEntity>
    ): CommunityImportPreview {
        val linkedId = importLinks.read(serverUrl, remoteId)
            ?: stableId("community", "$serverUrl|$remoteId")
        val linked = templates.firstOrNull { it.id == linkedId }
        val sameName = templates
            .filter { it.deletedAt == null && it.name.trim() == payload.name }
            .sortedWith(compareBy<TemplateEntity>({ it.position }, { it.id }))
            .firstOrNull()
        val existing = linked ?: sameName
        val reason = when {
            existing == null -> null
            linked != null -> ExistingTemplateReason.LINKED_COMMUNITY_TEMPLATE
            else -> ExistingTemplateReason.SAME_NAME
        }
        val activeActions = actions.filter { it.deletedAt == null && !it.archived }
        val activeActionsById = activeActions.associateBy { it.id }
        val activeByName = activeActions.groupBy { it.name.trim() }
        val mappings = payload.actions.map { remote ->
            val sameNameActions = activeByName[remote.name].orEmpty()
            val matched = sameNameActions.singleOrNull()
            if (matched != null) {
                CommunityImportAction(
                    remoteName = remote.name,
                    targetSets = remote.targetSets,
                    localActionId = matched.id,
                    localActionName = matched.name,
                    createsAction = false
                )
            } else {
                val generatedId = stableId("community-action", "$serverUrl|${remote.name}")
                val existingGenerated = actions.firstOrNull { it.id == generatedId }
                CommunityImportAction(
                    remoteName = remote.name,
                    targetSets = remote.targetSets,
                    localActionId = generatedId,
                    localActionName = existingGenerated?.name ?: remote.name,
                    createsAction = existingGenerated == null
                )
            }
        }
        val resolved = mappings.map { requireNotNull(it.localActionId) }
        require(resolved.size == resolved.distinct().size) {
            "模板映射后包含重复动作，请修正分享模板后再导入"
        }
        return CommunityImportPreview(
            serverUrl = serverUrl,
            remoteTemplateId = remoteId,
            templateName = payload.name.ifBlank { summary.name },
            color = payload.color,
            actions = mappings,
            existingTemplateId = existing?.id,
            existingTemplateReason = reason
        )
    }

    private fun sameConfirmedContent(
        preview: CommunityImportPreview,
        payload: ParsedCommunityTemplate
    ): Boolean =
        preview.templateName == payload.name.ifBlank { preview.templateName } &&
            preview.color == payload.color &&
            preview.actions.map { it.remoteName to it.targetSets } ==
            payload.actions.map { it.name to it.targetSets }

    private fun normalizeServer(raw: String): String = raw.trim().trimEnd('/')

    private fun stableId(prefix: String, value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(32)
        return "$prefix:$hex"
    }

    private fun invalid(message: String): ApiResult.Failure =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, message)

    private companion object {
        const val TIMEOUT_MILLIS = 10_000
        const val FAVORITE_PAGE_SIZE = 100
        const val MAX_FAVORITE_PAGES = 1_000
    }
}

private data class ParsedCommunityTemplate(
    val name: String,
    val color: String,
    val actions: List<TemplateActionPreview>
)

private object TemplatePayloadParser {
    private val colorPattern = Regex("^#[0-9A-F]{6}$")
    private const val DEFAULT_COLOR = "#378BFF"

    fun parse(raw: String, fallback: SquareTemplate): ParsedCommunityTemplate {
        val encoded = raw.trim()
        require(encoded.isNotEmpty()) { "详情缺少模板内容，无法导入" }
        val parsed = runCatching { JsonParser.parseString(encoded) }.getOrNull()
            ?: throw IllegalArgumentException("模板内容不是有效 JSON")
        val rootElement = if (
            parsed.isJsonPrimitive && parsed.asJsonPrimitive.isString
        ) {
            runCatching { JsonParser.parseString(parsed.asString) }.getOrNull()
                ?: throw IllegalArgumentException("模板内容不是有效 JSON")
        } else {
            parsed
        }
        val root = rootElement.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw IllegalArgumentException("模板内容缺少对象结构")
        val name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback.name.trim().takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("模板缺少名称")
        require(name.length <= 50) { "模板名称超过 50 字" }
        val rawColor = root.string("color")?.takeIf { it.isNotBlank() }
            ?: root.string("coverColor")?.takeIf { it.isNotBlank() }
            ?: fallback.coverColor
        val normalizedColor = rawColor.trim().uppercase()
        val color = if (colorPattern.matches(normalizedColor)) {
            normalizedColor
        } else if (colorPattern.matches(DEFAULT_COLOR)) {
            DEFAULT_COLOR
        } else {
            DEFAULT_COLOR
        }
        val actions = parseActions(root)
        require(actions.isNotEmpty()) { "模板不包含可导入的动作" }
        require(actions.all { it.targetSets in 1..20 }) {
            "模板动作的目标组数需在 1 到 20 组之间"
        }
        return ParsedCommunityTemplate(name, color, actions)
    }

    private fun parseActions(root: JsonObject): List<TemplateActionPreview> {
        val targetMap = root.get("actionSets")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: root.get("targetSets")?.takeIf { it.isJsonObject }?.asJsonObject
        val primary = root.get("actions")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionList")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionOrder")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionWeights")?.takeIf { it.isJsonObject }?.asJsonObject?.keySet()
                ?.let { keys -> JsonArray().apply { keys.forEach(::add) } }
            ?: return emptyList()
        val result = linkedMapOf<String, Int>()
        primary.forEach { element ->
            val objectValue = element.takeIf { it.isJsonObject }?.asJsonObject
            val name = when {
                element.isJsonPrimitive && element.asJsonPrimitive.isString -> element.asString
                objectValue != null -> listOf("name", "actionName", "title").firstNotNullOfOrNull {
                    objectValue.string(it)
                } ?: objectValue.get("action")?.takeIf { it.isJsonObject }?.asJsonObject?.string("name")
                else -> null
            }?.trim()?.takeIf { it.isNotEmpty() } ?: return@forEach
            val directSets = objectValue?.let {
                listOf("sets", "targetSets", "targetSet", "setCount").firstNotNullOfOrNull { key ->
                    it.int(key)
                }
            }
            val mappedSets = targetMap?.get(name)?.let(::parseSetValue)
            val sets = directSets ?: mappedSets ?: 0
            if (name !in result) result[name] = sets
        }
        return result.map { (name, sets) -> TemplateActionPreview(name, sets) }
    }

    private fun parseSetValue(element: JsonElement): Int? = when {
        element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
            runCatching { element.asInt }.getOrNull()
        element.isJsonObject -> {
            val value = element.asJsonObject
            listOf("sets", "targetSets", "count").firstNotNullOfOrNull { value.int(it) }
        }
        else -> null
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asInt }.getOrNull() }
}
