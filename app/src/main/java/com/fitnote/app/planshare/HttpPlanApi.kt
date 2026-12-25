package com.fitnote.app.planshare

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.UrlConnectionAccountTransport
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * 计划广场独立 HTTP 实现，端点统一挂在 `/api/plan/` 前缀下，不复用模板广场的契约与解析。
 * 传输层、失败分类沿用账号侧既有约定。
 */
class HttpPlanApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport()
) : PlanSquareApi, PlanCommunityApi, PlanSharingApi {

    // region 公开浏览

    override suspend fun list(
        serverUrl: String,
        query: PlanQuery,
        timeoutMillis: Int
    ): ApiResult<PlanPage> {
        val safePage = query.page.coerceAtLeast(1)
        val safeSize = query.size.coerceIn(1, MAX_PAGE_SIZE)
        val parameters = buildList {
            add("page" to safePage.toString())
            add("size" to safeSize.toString())
            query.keyword.trim().takeIf { it.isNotEmpty() }?.let { add("keyword" to it) }
            query.tagId?.let add@{ add("tagId" to it.toString()) }
            add("sort" to "hot")
        }
        val suffix = parameters.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return when (val result = envelope("${serverUrl.trimEnd('/')}/api/plan/square/page?$suffix", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePage(result.value.data, safePage)
        }
    }

    override suspend fun tags(serverUrl: String, timeoutMillis: Int): ApiResult<List<PlanTag>> {
        return when (val result = envelope("${serverUrl.trimEnd('/')}/api/plan/tag/list", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseTags(result.value.data)
        }
    }

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<PlanDetail> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "计划编号无效")
        val url = "${serverUrl.trimEnd('/')}/api/plan/square/$id"
        val token = bearerToken?.takeIf { it.isNotBlank() }
        val initial = envelope(url, timeoutMillis, token)
        // 详情是公开的：过期的可选 token 不能隐藏详情，匿名重试一次交给服务端判定。
        val result = if (initial is ApiResult.Failure &&
            initial.kind == ApiFailureKind.UNAUTHORIZED && token != null
        ) {
            envelope(url, timeoutMillis)
        } else {
            initial
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseDetail(result.value.data)
        }
    }

    override suspend fun detailByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<PlanDetail> {
        val code = shareCode.trim()
        if (code.isEmpty()) return failure(ApiFailureKind.INVALID_ADDRESS, "分享码无效")
        val url = "${serverUrl.trimEnd('/')}/api/plan/share/${encode(code)}"
        val token = bearerToken?.takeIf { it.isNotBlank() }
        val initial = envelope(url, timeoutMillis, token)
        val result = if (initial is ApiResult.Failure &&
            initial.kind == ApiFailureKind.UNAUTHORIZED && token != null
        ) {
            envelope(url, timeoutMillis)
        } else {
            initial
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> when (val parsed = parseDetail(result.value.data)) {
                is ApiResult.Failure -> parsed
                is ApiResult.Success -> ApiResult.Success(parsed.value.copy(shareCode = code))
            }
        }
    }

    override suspend fun downloadByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<PlanDownload> {
        val code = shareCode.trim()
        if (code.isEmpty()) return failure(ApiFailureKind.INVALID_ADDRESS, "分享码无效")
        if (bearerToken.isBlank()) return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再使用这份计划")
        return when (
            val result = envelope(
                "${serverUrl.trimEnd('/')}/api/plan/share/${encode(code)}/download",
                timeoutMillis,
                bearerToken,
                method = "POST"
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseDownload(result.value.data)
        }
    }

    // endregion

    // region 下载

    override suspend fun download(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<PlanDownload> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "计划编号无效")
        if (bearerToken.isBlank()) return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再使用这份计划")
        return when (
            val result = envelope(
                "${serverUrl.trimEnd('/')}/api/plan/square/$id/download",
                timeoutMillis,
                bearerToken,
                method = "POST"
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseDownload(result.value.data)
        }
    }

    // endregion

    // region 我的分享

    override suspend fun share(
        serverUrl: String,
        bearerToken: String,
        request: SharePlanRequest,
        timeoutMillis: Int
    ): ApiResult<PublishedPlan> {
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            addProperty("planData", request.planData)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                "POST",
                "${serverUrl.trimEnd('/')}/api/plan/share",
                bearerToken,
                timeoutMillis,
                body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePublished(result.value.data)
        }
    }

    override suspend fun mine(
        serverUrl: String,
        bearerToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<MyPlanPage> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceIn(1, MAX_PAGE_SIZE)
        val parameters = buildList {
            add("page" to safePage.toString())
            add("size" to safeSize.toString())
            keyword.trim().takeIf { it.isNotEmpty() }?.let { add("keyword" to it) }
        }
        val query = parameters.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return when (
            val result = envelope(
                "GET",
                "${serverUrl.trimEnd('/')}/api/plan/mine/page?$query",
                bearerToken,
                timeoutMillis
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseMinePage(result.value.data, safePage)
        }
    }

    override suspend fun update(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedPlanUpdate,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return unitResult(
            envelope("PUT", "${serverUrl.trimEnd('/')}/api/plan/share/$id", bearerToken, timeoutMillis, body)
        )
    }

    override suspend fun offline(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope("POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/offline", bearerToken, timeoutMillis)
        )
    }

    override suspend fun resubmit(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope("POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/resubmit", bearerToken, timeoutMillis)
        )
    }

    override suspend fun sharePrivate(
        serverUrl: String,
        bearerToken: String,
        request: SharePlanRequest,
        timeoutMillis: Int
    ): ApiResult<PrivatePlanLink> {
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            addProperty("planData", request.planData)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                "POST", "${serverUrl.trimEnd('/')}/api/plan/share/private", bearerToken, timeoutMillis, body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePrivateLink(result.value.data, request.name)
        }
    }

    override suspend fun publish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedPlanUpdate,
        timeoutMillis: Int
    ): ApiResult<PlanPublishResult> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                "POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/publish", bearerToken, timeoutMillis, body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val root = result.value.data?.takeIf { it.isJsonObject }?.asJsonObject
                if (root == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "上架响应格式无效")
                } else {
                    ApiResult.Success(
                        PlanPublishResult(
                            id = root.positiveLong("id") ?: id,
                            status = root.int("status") ?: 0,
                            moderation = root.string("moderation") ?: "MANUAL"
                        )
                    )
                }
            }
        }
    }

    override suspend fun unpublish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope("POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/unpublish", bearerToken, timeoutMillis)
        )
    }

    override suspend fun revoke(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope("POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/revoke", bearerToken, timeoutMillis)
        )
    }

    override suspend fun regenerateLink(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<PrivatePlanLink> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return when (
            val result = envelope(
                "POST", "${serverUrl.trimEnd('/')}/api/plan/share/$id/regen-link", bearerToken, timeoutMillis
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePrivateLink(result.value.data, "")
        }
    }

    override suspend fun report(
        serverUrl: String,
        bearerToken: String,
        targetId: Long,
        reason: Int,
        detail: String,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (targetId <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "内容编号无效")
        val body = JsonObject().apply {
            addProperty("targetType", "plan")
            addProperty("targetId", targetId)
            addProperty("reason", reason)
            if (detail.isNotBlank()) addProperty("detail", detail.trim())
        }
        return unitResult(
            envelope("POST", "${serverUrl.trimEnd('/')}/api/plan/report", bearerToken, timeoutMillis, body)
        )
    }

    private fun parsePrivateLink(data: JsonElement?, fallbackName: String): ApiResult<PrivatePlanLink> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "私密分享响应缺少数据")
        val id = root.positiveLong("id")
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "私密分享响应缺少有效编号")
        val code = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "私密分享响应缺少分享码")
        val url = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "私密分享响应缺少分享链接")
        return ApiResult.Success(
            PrivatePlanLink(
                id = id,
                name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackName,
                shareCode = code,
                shareUrl = url,
                length = root.int("length") ?: 0,
                actionCount = root.int("actionCount") ?: 0,
                totalSets = root.int("totalSets") ?: 0
            )
        )
    }

    // endregion

    // region 信封与解析

    private suspend fun envelope(
        method: String,
        url: String,
        token: String?,
        timeoutMillis: Int,
        body: JsonObject? = null
    ): ApiResult<Envelope> = envelope(url, timeoutMillis, token, method, body)

    private suspend fun envelope(
        url: String,
        timeoutMillis: Int,
        bearerToken: String? = null,
        method: String = "GET",
        body: JsonObject? = null
    ): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = method,
                    url = url,
                    body = body?.toString(),
                    bearerToken = bearerToken?.takeIf { it.isNotBlank() },
                    timeoutMillis = timeoutMillis.coerceAtLeast(1)
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或无权访问", response.status)
        }
        val envelope = runCatching {
            val root = JsonParser.parseString(response.body).asJsonObject
            Envelope(root.int("code"), root.string("message"), root.get("data"))
        }.getOrNull()
        if (response.status !in 200..299) {
            return failure(
                ApiFailureKind.SERVER,
                envelope?.message?.takeIf { it.isNotBlank() } ?: "服务器返回 HTTP ${response.status}",
                response.status
            )
        }
        if (envelope?.code == null) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "服务器响应不是有效的计划广场契约", response.status)
        }
        if (envelope.code != 200) {
            val kind = if (envelope.code == 401 || envelope.code == 403) {
                ApiFailureKind.UNAUTHORIZED
            } else {
                ApiFailureKind.SERVER
            }
            val fallback = if (envelope.code == 404) "计划不存在或已下架" else "服务器拒绝了计划广场请求"
            return failure(kind, envelope.message?.takeIf { it.isNotBlank() } ?: fallback)
        }
        return ApiResult.Success(envelope)
    }

    private fun parsePage(data: JsonElement?, requestedPage: Int): ApiResult<PlanPage> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划广场响应缺少分页数据")
        val total = root.get("total").nonNegativeLong()
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划广场响应缺少有效总数")
        val array = root.get("records")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划广场响应缺少记录数组")
        val plans = array.map { parseSummary(it) }
        if (plans.any { it == null }) return failure(ApiFailureKind.INVALID_RESPONSE, "计划广场响应包含无效计划")
        return ApiResult.Success(PlanPage(total = total, page = requestedPage, plans = plans.filterNotNull()))
    }

    private fun parseTags(data: JsonElement?): ApiResult<List<PlanTag>> {
        val array = data?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划标签响应缺少数组")
        val tags = array.map(::parseTag)
        return if (tags.any { it == null }) {
            failure(ApiFailureKind.INVALID_RESPONSE, "计划标签响应包含无效记录")
        } else {
            ApiResult.Success(tags.filterNotNull())
        }
    }

    private fun parseDetail(data: JsonElement?): ApiResult<PlanDetail> {
        val summary = parseSummary(data ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划详情为空"))
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "计划详情格式无效")
        val root = data.asJsonObject
        val daysArray = root.get("days")?.takeIf { it.isJsonArray }?.asJsonArray
        val days = daysArray?.mapNotNull { dayElement ->
            val day = dayElement.takeIf { it.isJsonObject }?.asJsonObject
                ?: return@mapNotNull null
            val dayNumber = day.int("day") ?: 1
            val kind = day.string("kind") ?: SnapshotDay.KIND_REST
            val actionsArray = day.get("actions")?.takeIf { it.isJsonArray }?.asJsonArray
            val actions = actionsArray?.mapNotNull { actionElement ->
                val action = actionElement.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val name = action.string("name")?.trim().orEmpty()
                val sets = action.int("targetSets") ?: 0
                if (name.isEmpty()) null else PlanDetailAction(name, sets)
            } ?: emptyList()
            PlanDetailDay(
                day = dayNumber,
                kind = kind,
                templateName = day.string("templateName")?.takeIf { it.isNotBlank() },
                color = day.string("color")?.takeIf { it.isNotBlank() },
                actions = actions
            )
        } ?: emptyList()
        // 收藏已下线：服务端即使仍下发 collected / collectCount，这里也直接忽略。
        return ApiResult.Success(PlanDetail(summary = summary, days = days))
    }

    private fun parseDownload(data: JsonElement?): ApiResult<PlanDownload> {
        val element = data ?: return failure(ApiFailureKind.INVALID_RESPONSE, "下载响应缺少计划内容")
        val summary = parseSummary(element)
        val payload = when {
            element.isJsonPrimitive && element.asJsonPrimitive.isString -> element.asString
            element.isJsonObject -> {
                val root = element.asJsonObject
                val raw = root.string("planData")
                if (summary == null && raw.isNullOrBlank()) {
                    return failure(ApiFailureKind.INVALID_RESPONSE, "下载响应缺少计划摘要")
                }
                raw ?: element.toString()
            }
            else -> null
        }
        if (payload.isNullOrBlank()) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "服务器未返回可导入的计划内容")
        }
        return ApiResult.Success(PlanDownload(summary ?: fallbackSummary(payload), payload))
    }

    private fun fallbackSummary(payload: String): PlanSummary =
        PlanSummary(
            id = 0, name = "", description = "", coverColor = PlanSnapshot.DEFAULT_COLOR,
            mode = "cycle", length = 0, trainingDayCount = 0, templateCount = 0,
            actionCount = 0, totalSets = 0, dayStrip = emptyList(),
            viewCount = 0, downloadCount = 0,
            createTime = null, userName = null, tags = emptyList()
        )

    private fun parseMinePage(data: JsonElement?, requestedPage: Int): ApiResult<MyPlanPage> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "我的分享响应缺少分页数据")
        val total = root.get("total").nonNegativeLong()
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "我的分享响应缺少有效总数")
        val array = root.get("records")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "我的分享响应缺少记录数组")
        val records = array.map(::parseMyRecord)
        if (records.any { it == null }) return failure(ApiFailureKind.INVALID_RESPONSE, "我的分享响应包含无效记录")
        return ApiResult.Success(MyPlanPage(total = total, page = requestedPage, records = records.filterNotNull()))
    }

    private fun parsePublished(data: JsonElement?): ApiResult<PublishedPlan> {
        val element = data ?: return failure(ApiFailureKind.INVALID_RESPONSE, "发布响应缺少分享编号")
        if (element.isJsonPrimitive && element.asJsonPrimitive.isNumber) {
            val id = element.asLong.takeIf { it > 0 }
                ?: return failure(ApiFailureKind.INVALID_RESPONSE, "发布响应包含无效的分享编号")
            return ApiResult.Success(PublishedPlan(id))
        }
        val root = element.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "发布响应格式无效")
        val id = root.positiveLong("id") ?: return failure(ApiFailureKind.INVALID_RESPONSE, "发布响应缺少有效分享编号")
        return ApiResult.Success(
            PublishedPlan(
                id = id,
                shareCode = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() },
                shareUrl = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    private fun parseSummary(element: JsonElement): PlanSummary? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.get("id").positiveLong() ?: return null
        val name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val tags = parseTagList(root.get("tags"))
        val strip = parseStrip(root.get("dayStrip"))
        return PlanSummary(
            id = id,
            name = name,
            description = root.string("description").orEmpty(),
            coverColor = root.string("coverColor").orEmpty(),
            mode = root.string("mode") ?: "cycle",
            length = root.int("length") ?: 0,
            trainingDayCount = root.int("trainingDayCount")?.coerceAtLeast(0) ?: 0,
            templateCount = root.int("templateCount")?.coerceAtLeast(0) ?: 0,
            actionCount = root.int("actionCount")?.coerceAtLeast(0) ?: 0,
            totalSets = root.int("totalSets")?.coerceAtLeast(0) ?: 0,
            dayStrip = strip,
            viewCount = root.int("viewCount")?.coerceAtLeast(0) ?: 0,
            downloadCount = root.int("downloadCount")?.coerceAtLeast(0) ?: 0,
            createTime = root.string("createTime")?.takeIf { it.isNotBlank() },
            userName = root.string("userName")?.takeIf { it.isNotBlank() },
            tags = tags
        )
    }

    private fun parseMyRecord(element: JsonElement): MyPlanRecord? {
        val summary = parseSummary(element) ?: return null
        val root = element.asJsonObject
        val rejectDays = root.get("rejectDays")?.takeIf { it.isJsonArray }?.asJsonArray
            ?.mapNotNull { it.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt }
            ?: emptyList()
        return MyPlanRecord(
            id = summary.id,
            name = summary.name,
            description = summary.description,
            coverColor = summary.coverColor,
            mode = summary.mode,
            length = summary.length,
            trainingDayCount = summary.trainingDayCount,
            templateCount = summary.templateCount,
            actionCount = summary.actionCount,
            totalSets = summary.totalSets,
            dayStrip = summary.dayStrip,
            viewCount = summary.viewCount,
            downloadCount = summary.downloadCount,
            createTime = summary.createTime,
            userName = summary.userName,
            tags = summary.tags,
            status = PlanShareStatus.fromCode(root.int("status") ?: -1),
            rejectReason = root.string("rejectReason")?.trim()?.takeIf { it.isNotEmpty() },
            rejectDays = rejectDays,
            auditTime = root.string("auditTime")?.takeIf { it.isNotBlank() },
            shareCode = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() },
            shareUrl = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() },
            visibility = root.int("visibility") ?: 1
        )
    }

    private fun parseTagList(element: JsonElement?): List<PlanTag> {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull(::parseTag)
    }

    private fun parseTag(element: JsonElement): PlanTag? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.positiveLong("id") ?: return null
        val name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return PlanTag(id = id, name = name, color = root.string("color").orEmpty())
    }

    private fun parseStrip(element: JsonElement?): List<PlanStripDay> {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { item ->
            val root = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val day = root.int("day") ?: return@mapNotNull null
            val kind = root.string("kind") ?: return@mapNotNull null
            PlanStripDay(
                day = day,
                kind = kind,
                templateName = root.string("templateName")?.takeIf { it.isNotBlank() },
                color = root.string("color")?.takeIf { it.isNotBlank() }
            )
        }
    }

    private fun unitResult(result: ApiResult<Envelope>): ApiResult<Unit> = when (result) {
        is ApiResult.Failure -> result
        is ApiResult.Success -> ApiResult.Success(Unit)
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.positiveLong(key: String): Long? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.positiveLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.nonNegativeLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it >= 0 }

    private fun failureFor(error: Throwable): ApiResult.Failure =
        com.fitnote.app.account.HttpFailureClassifier.classify(error)

    private fun failure(kind: ApiFailureKind, message: String, status: Int? = null): ApiResult.Failure =
        ApiResult.Failure(kind, message, status)

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private data class Envelope(
        val code: Int?,
        val message: String?,
        val data: JsonElement?
    )

    private companion object {
        const val MAX_PAGE_SIZE = 100
    }
}
