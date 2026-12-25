package com.fitnote.app.community

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns authenticated sharing state away from training facts. It reads a frozen snapshot of
 * local templates for publishing, while every management mutation is confirmed by the server
 * before the visible list changes.
 */
class TemplateSharingController(
    private val api: TemplateSharingApi,
    private val localSource: LocalTemplateShareSource,
    serverUrl: String,
    bearerToken: String? = null,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS
) {
    private var serverUrl: String = serverUrl
    private var bearerToken: String? = bearerToken?.takeIf { it.isNotBlank() }
    private var loadGeneration = 0L
    private var sharesGeneration = 0L
    private var tagsGeneration = 0L

    private val _state = MutableStateFlow(
        TemplateSharingUiState(
            serverUrl = serverUrl,
            signedIn = bearerToken != null
        )
    )
    val state: StateFlow<TemplateSharingUiState> = _state.asStateFlow()

    suspend fun load() {
        val generation = ++loadGeneration
        val token = bearerToken
        _state.value = _state.value.copy(
            serverUrl = serverUrl,
            signedIn = token != null,
            localLoading = true,
            localError = null,
            sharesLoading = token != null,
            sharesError = null
        )
        val loadedTemplates = runCatching { localSource.list() }
        if (generation != loadGeneration) return
        loadedTemplates.fold(
            onSuccess = { templates ->
                _state.value = _state.value.copy(
                    localTemplates = templates,
                    localLoading = false,
                    localError = null
                )
            },
            onFailure = { error ->
                _state.value = _state.value.copy(
                    localLoading = false,
                    localError = error.message?.takeIf { it.isNotBlank() } ?: "无法读取本地模板"
                )
            }
        )
        if (token == null) {
            _state.value = _state.value.copy(
                shares = emptyList(),
                total = 0,
                loadedPage = 0,
                sharesLoading = false,
                loadingMore = false,
                tags = emptyList(),
                form = null,
                pendingOffline = null
            )
            return
        }
        loadFirstSharePage(keyword = _state.value.keyword, keepExisting = false)
        loadTags()
    }

    suspend fun search(keyword: String) {
        if (bearerToken == null) return
        val clean = keyword.trim()
        _state.value = _state.value.copy(keyword = clean)
        loadFirstSharePage(clean, keepExisting = false)
    }

    suspend fun refresh() {
        if (bearerToken == null) return
        loadFirstSharePage(_state.value.keyword, keepExisting = true)
        loadTags()
    }

    suspend fun loadMore() {
        val current = _state.value
        val token = bearerToken ?: return
        if (current.loadingMore || current.sharesLoading || !current.hasMore) return
        val generation = sharesGeneration
        val nextPage = current.loadedPage + 1
        _state.value = current.copy(loadingMore = true, loadMoreError = null)
        when (
            val result = api.mine(
                serverUrl = serverUrl,
                bearerToken = token,
                page = nextPage,
                size = PAGE_SIZE,
                keyword = current.keyword,
                timeoutMillis = timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                if (generation != sharesGeneration) return
                val latest = _state.value
                val merged = appendUnique(latest.shares, result.value.records)
                val total = maxOf(latest.total, result.value.total, merged.size.toLong())
                val finished = result.value.records.isEmpty() ||
                    merged.size == latest.shares.size ||
                    merged.size.toLong() >= total
                _state.value = latest.copy(
                    shares = merged,
                    total = total,
                    loadedPage = nextPage,
                    loadingMore = false,
                    loadMoreError = null
                )
            }

            is ApiResult.Failure -> {
                if (generation != sharesGeneration) return
                _state.value = _state.value.copy(
                    loadingMore = false,
                    loadMoreError = result.message
                )
            }
        }
    }

    fun beginPublish(localTemplateId: String) {
        if (bearerToken == null) {
            _state.value = _state.value.copy(
                message = "请先登录账号再发布模板；本地训练和模板不受影响",
                messageIsError = true
            )
            return
        }
        val source = _state.value.localTemplates.firstOrNull { it.id == localTemplateId } ?: return
        _state.value = _state.value.copy(
            form = TemplateShareForm(
                mode = ShareFormMode.PUBLISH,
                recordId = null,
                sourceTemplateId = source.id,
                sourceName = source.name,
                actionCount = source.actionCount,
                totalSets = source.totalSets,
                templateData = source.templateData,
                name = source.name,
                description = "",
                coverColor = source.color,
                tagIds = emptyList()
            ),
            message = null,
            messageIsError = false
        )
    }

    fun beginEdit(recordId: Long) {
        if (bearerToken == null) return
        val record = _state.value.shares.firstOrNull { it.id == recordId } ?: return
        _state.value = _state.value.copy(
            form = TemplateShareForm(
                mode = ShareFormMode.EDIT,
                recordId = record.id,
                sourceTemplateId = null,
                sourceName = record.name,
                actionCount = record.actionCount,
                totalSets = record.totalSets,
                templateData = null,
                name = record.name,
                description = record.description,
                coverColor = record.coverColor,
                tagIds = record.tags.map { it.id }
            ),
            message = null,
            messageIsError = false
        )
    }

    fun updateFields(
        name: String,
        description: String,
        coverColor: String,
        tagIds: List<Long>
    ) {
        val form = _state.value.form ?: return
        if (form.submitting) return
        _state.value = _state.value.copy(
            form = form.copy(
                name = name,
                description = description,
                coverColor = coverColor,
                tagIds = tagIds.distinct(),
                fieldErrors = emptyMap(),
                serverError = null
            )
        )
    }

    fun cancelForm() {
        val form = _state.value.form ?: return
        if (form.submitting) return
        _state.value = _state.value.copy(form = null)
    }

    suspend fun submitForm() {
        val current = _state.value
        val form = current.form ?: return
        if (form.submitting) return
        val token = bearerToken
        if (token == null) {
            _state.value = current.copy(
                form = form.copy(serverError = "登录状态无效，请重新登录")
            )
            return
        }
        val errors = validate(form)
        if (errors.isNotEmpty()) {
            _state.value = current.copy(form = form.copy(fieldErrors = errors, serverError = null))
            return
        }
        _state.value = current.copy(
            form = form.copy(submitting = true, fieldErrors = emptyMap(), serverError = null),
            message = null,
            messageIsError = false
        )
        when (form.mode) {
            ShareFormMode.PUBLISH -> submitPublish(form.copy(submitting = true), token)
            ShareFormMode.PUBLISH_RECORD -> submitPublishRecord(form.copy(submitting = true), token)
            ShareFormMode.EDIT -> submitUpdate(form.copy(submitting = true), token)
        }
    }

    private suspend fun submitPublish(form: TemplateShareForm, token: String) {
        val result = api.share(
            serverUrl = serverUrl,
            bearerToken = token,
            request = ShareTemplateRequest(
                name = form.name.trim(),
                description = form.description.trim(),
                coverColor = form.coverColor.trim().uppercase(),
                actionCount = form.actionCount,
                totalSets = form.totalSets,
                templateData = requireNotNull(form.templateData),
                tagIds = form.tagIds
            ),
            timeoutMillis = timeoutMillis
        )
        when (result) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    form = null,
                    lastPublished = result.value,
                    message = "已提交分享，等待审核",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> showFormFailure(form, result)
        }
    }

    private suspend fun submitPublishRecord(form: TemplateShareForm, token: String) {
        val recordId = form.recordId ?: return
        val result = api.publish(
            serverUrl = serverUrl,
            bearerToken = token,
            id = recordId,
            request = SharedTemplateUpdate(
                name = form.name.trim(),
                description = form.description.trim(),
                coverColor = form.coverColor.trim().uppercase(),
                tagIds = form.tagIds
            ),
            timeoutMillis = timeoutMillis
        )
        when (result) {
            is ApiResult.Success -> {
                val message = if (result.value.moderation == "PASS") {
                    "已发布到广场"
                } else {
                    "已提交广场审核，审核期间链接仍可正常分享"
                }
                _state.value = _state.value.copy(
                    form = null,
                    message = message,
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> showFormFailure(form, result)
        }
    }

    private suspend fun submitUpdate(form: TemplateShareForm, token: String) {
        val recordId = form.recordId ?: return
        val result = api.update(
            serverUrl = serverUrl,
            bearerToken = token,
            id = recordId,
            request = SharedTemplateUpdate(
                name = form.name.trim(),
                description = form.description.trim(),
                coverColor = form.coverColor.trim().uppercase(),
                tagIds = form.tagIds
            ),
            timeoutMillis = timeoutMillis
        )
        when (result) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    form = null,
                    message = "修改已提交，等待重新审核",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> showFormFailure(form, result)
        }
    }

    private fun showFormFailure(form: TemplateShareForm, failure: ApiResult.Failure) {
        val mapped = serverFieldError(failure.message)
        _state.value = _state.value.copy(
            form = form.copy(
                submitting = false,
                fieldErrors = mapped ?: emptyMap(),
                serverError = failure.message
            ),
            message = null,
            messageIsError = false
        )
    }

    suspend fun resubmit(recordId: Long) {
        val current = _state.value
        val token = bearerToken ?: return
        if (current.busyShareId != null) return
        val record = current.shares.firstOrNull { it.id == recordId } ?: return
        if (record.status != SharedTemplateStatus.REJECTED &&
            record.status != SharedTemplateStatus.OFFLINE
        ) {
            return
        }
        _state.value = current.copy(busyShareId = recordId, message = null, messageIsError = false)
        when (val result = api.resubmit(serverUrl, token, recordId, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = "已重新提交审核",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = result.message,
                    messageIsError = true
                )
            }
        }
    }

    fun requestOffline(recordId: Long) {
        val record = _state.value.shares.firstOrNull { it.id == recordId } ?: return
        if (record.status != SharedTemplateStatus.PENDING &&
            record.status != SharedTemplateStatus.APPROVED
        ) {
            return
        }
        _state.value = _state.value.copy(pendingOffline = record)
    }

    fun cancelOffline() {
        if (_state.value.busyShareId != null) return
        _state.value = _state.value.copy(pendingOffline = null)
    }

    suspend fun confirmOffline() {
        val current = _state.value
        val token = bearerToken ?: return
        val record = current.pendingOffline ?: return
        if (current.busyShareId != null) return
        _state.value = current.copy(busyShareId = record.id, message = null, messageIsError = false)
        when (val result = api.takeOffline(serverUrl, token, record.id, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    pendingOffline = null,
                    busyShareId = null,
                    message = "分享已下架，本地原模板和训练记录未改变",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = result.message,
                    messageIsError = true
                )
            }
        }
    }

    /** 私密分享：不填广场表单，提交即同步机审，通过立刻出码。 */
    suspend fun sharePrivateLink(localTemplateId: String) {
        val token = bearerToken
        if (token == null) {
            _state.value = _state.value.copy(
                message = "请先登录账号再分享模板；本地训练和模板不受影响",
                messageIsError = true
            )
            return
        }
        val current = _state.value
        if (current.privateShareBusy) return
        val source = current.localTemplates.firstOrNull { it.id == localTemplateId } ?: return
        _state.value = current.copy(privateShareBusy = true, message = null, messageIsError = false)
        val result = api.sharePrivate(
            serverUrl = serverUrl,
            bearerToken = token,
            request = ShareTemplateRequest(
                name = source.name.ifBlank { "未命名模板" }.take(50),
                description = "",
                coverColor = source.color.trim().uppercase().takeIf { HEX_COLOR.matches(it) } ?: "#378BFF",
                actionCount = source.actionCount.coerceAtLeast(1),
                totalSets = source.totalSets.coerceAtLeast(1),
                templateData = source.templateData,
                tagIds = emptyList()
            ),
            timeoutMillis = timeoutMillis
        )
        when (result) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    privateShareBusy = false,
                    privateShare = PrivateLinkShare(
                        id = result.value.id,
                        name = result.value.name.ifBlank { source.name },
                        shareCode = result.value.shareCode,
                        shareUrl = result.value.shareUrl,
                        actionCount = source.actionCount,
                        totalSets = source.totalSets
                    )
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    privateShareBusy = false,
                    message = result.message,
                    messageIsError = true
                )
            }
        }
    }

    fun dismissPrivateShare() {
        if (_state.value.privateShareBusy) return
        _state.value = _state.value.copy(privateShare = null)
    }

    /** 私链分享的复制文本（离线分享兜底：链接 + 分享码）。 */
    fun privateShareText(): String? {
        val share = _state.value.privateShare ?: return null
        return buildString {
            appendLine("FitNote 模板分享：${share.name}")
            appendLine("分享码：${share.shareCode}")
            append("链接：${share.shareUrl}")
        }
    }

    /** 失效当前私链（原分享码立即停止解析）。 */
    suspend fun revokePrivateLink() {
        val current = _state.value
        val token = bearerToken ?: return
        val share = current.privateShare ?: return
        if (current.privateShareBusy) return
        _state.value = current.copy(privateShareBusy = true, message = null, messageIsError = false)
        when (val result = api.revoke(serverUrl, token, share.id, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    privateShare = null,
                    privateShareBusy = false,
                    message = "链接已失效，对方无法再通过旧链接查看",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    privateShareBusy = false,
                    message = result.message,
                    messageIsError = true
                )
            }
        }
    }

    /** 重新生成私链分享码（旧码作废）。 */
    suspend fun regeneratePrivateLink() {
        val current = _state.value
        val token = bearerToken ?: return
        val share = current.privateShare ?: return
        if (current.privateShareBusy) return
        _state.value = current.copy(privateShareBusy = true, message = null, messageIsError = false)
        when (val result = api.regenerateLink(serverUrl, token, share.id, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    privateShareBusy = false,
                    privateShare = share.copy(
                        shareCode = result.value.shareCode,
                        shareUrl = result.value.shareUrl
                    ),
                    message = "已生成新链接，旧链接已作废",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    privateShareBusy = false,
                    message = result.message,
                    messageIsError = true
                )
            }
        }
    }

    /** 把已有（私链）分享申请上架广场：先补全展示信息表单，提交后秒过直接上架、存疑进人工队列，不影响私链使用。 */
    suspend fun publishRecord(recordId: Long) {
        val current = _state.value
        if (bearerToken == null) {
            _state.value = current.copy(message = "请先登录账号再发布到广场", messageIsError = true)
            return
        }
        val record = current.shares.firstOrNull { it.id == recordId } ?: return
        _state.value = current.copy(
            form = TemplateShareForm(
                mode = ShareFormMode.PUBLISH_RECORD,
                recordId = record.id,
                sourceTemplateId = null,
                sourceName = record.name,
                actionCount = record.actionCount,
                totalSets = record.totalSets,
                templateData = null,
                name = record.name,
                description = record.description,
                coverColor = record.coverColor.ifBlank { "#378BFF" },
                tagIds = record.tags.map { it.id }
            ),
            message = null,
            messageIsError = false
        )
    }

    /** 从广场撤回：链接保留、原分享码继续有效。 */
    suspend fun unpublishRecord(recordId: Long) {
        val current = _state.value
        val token = bearerToken ?: return
        if (current.busyShareId != null) return
        _state.value = current.copy(busyShareId = recordId, message = null, messageIsError = false)
        when (val result = api.unpublish(serverUrl, token, recordId, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = "已从广场撤回，链接仍可继续分享",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(busyShareId = null, message = result.message, messageIsError = true)
            }
        }
    }

    /** 失效「我的分享」里某条记录的链接。 */
    suspend fun revokeRecord(recordId: Long) {
        val current = _state.value
        val token = bearerToken ?: return
        if (current.busyShareId != null) return
        _state.value = current.copy(busyShareId = recordId, message = null, messageIsError = false)
        when (val result = api.revoke(serverUrl, token, recordId, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = "链接已失效",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(busyShareId = null, message = result.message, messageIsError = true)
            }
        }
    }

    /** 重新生成「我的分享」里某条记录的分享码。 */
    suspend fun regenerateRecordLink(recordId: Long) {
        val current = _state.value
        val token = bearerToken ?: return
        if (current.busyShareId != null) return
        _state.value = current.copy(busyShareId = recordId, message = null, messageIsError = false)
        when (val result = api.regenerateLink(serverUrl, token, recordId, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    busyShareId = null,
                    message = "已生成新链接，旧链接已作废",
                    messageIsError = false
                )
                loadFirstSharePage(_state.value.keyword, keepExisting = true)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(busyShareId = null, message = result.message, messageIsError = true)
            }
        }
    }

    /** 举报模板内容（需登录）。 */
    suspend fun reportTemplate(targetId: Long, reason: Int, detail: String) {
        val token = bearerToken
        if (token == null) {
            _state.value = _state.value.copy(message = "请先登录账号再举报", messageIsError = true)
            return
        }
        when (val result = api.report(serverUrl, token, targetId, reason, detail, timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(message = "举报已提交，我们会尽快核实", messageIsError = false)
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(message = result.message, messageIsError = true)
            }
        }
    }

    fun shareText(recordId: Long): String? {
        val record = _state.value.shares.firstOrNull { it.id == recordId } ?: return null
        if (!record.status.canCopyShareInfo && !record.isLinkOnly) return null
        val code = record.shareCode?.takeIf { it.isNotBlank() }
            ?: _state.value.lastPublished
                ?.takeIf { it.id == record.id }
                ?.shareCode
                ?.takeIf { it.isNotBlank() }
        val link = record.shareUrl?.takeIf { it.isNotBlank() }
            ?: _state.value.lastPublished
                ?.takeIf { it.id == record.id }
                ?.shareUrl
                ?.takeIf { it.isNotBlank() }
            ?: "${serverUrl.trimEnd('/')}/api/template/square/${record.id}"
        return buildString {
            appendLine("FitNote 模板分享：${record.name}")
            if (code != null) append("分享码：").append(code).append('\n')
            append("链接：").append(link)
            append("\n服务器：").append(serverUrl)
        }
    }

    fun dismissMessage() {
        _state.value = _state.value.copy(message = null)
    }

    fun updateSource(newServerUrl: String, newBearerToken: String?) {
        val safeToken = newBearerToken?.takeIf { it.isNotBlank() }
        if (newServerUrl == serverUrl && safeToken == bearerToken) return
        serverUrl = newServerUrl
        bearerToken = safeToken
        loadGeneration++
        sharesGeneration++
        tagsGeneration++
        _state.value = TemplateSharingUiState(
            serverUrl = newServerUrl,
            signedIn = safeToken != null
        )
    }

    private suspend fun loadFirstSharePage(keyword: String, keepExisting: Boolean) {
        val token = bearerToken ?: return
        val generation = ++sharesGeneration
        val current = _state.value
        _state.value = current.copy(
            shares = if (keepExisting) current.shares else emptyList(),
            total = if (keepExisting) current.total else 0,
            loadedPage = if (keepExisting) current.loadedPage else 0,
            sharesLoading = true,
            loadingMore = false,
            sharesError = null,
            loadMoreError = null
        )
        when (
            val result = api.mine(
                serverUrl = serverUrl,
                bearerToken = token,
                page = 1,
                size = PAGE_SIZE,
                keyword = keyword,
                timeoutMillis = timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                if (generation != sharesGeneration) return
                val records = appendUnique(emptyList(), result.value.records)
                _state.value = _state.value.copy(
                    shares = records,
                    total = maxOf(result.value.total, records.size.toLong()),
                    loadedPage = 1,
                    sharesLoading = false,
                    sharesError = null
                )
            }

            is ApiResult.Failure -> {
                if (generation != sharesGeneration) return
                _state.value = _state.value.copy(
                    sharesLoading = false,
                    sharesError = result.message
                )
            }
        }
    }

    private suspend fun loadTags() {
        val generation = ++tagsGeneration
        _state.value = _state.value.copy(tagsError = null)
        when (val result = api.tags(serverUrl, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != tagsGeneration) return
                _state.value = _state.value.copy(tags = result.value, tagsError = null)
            }

            is ApiResult.Failure -> {
                if (generation != tagsGeneration) return
                _state.value = _state.value.copy(tagsError = result.message)
            }
        }
    }

    private fun validate(form: TemplateShareForm): Map<ShareField, String> = buildMap {
        val name = form.name.trim()
        val description = form.description.trim()
        val color = form.coverColor.trim()
        when {
            name.isEmpty() -> put(ShareField.NAME, "名称必填")
            name.length > MAX_NAME_LENGTH -> put(ShareField.NAME, "名称不超过50字")
        }
        when {
            description.isEmpty() -> put(ShareField.DESCRIPTION, "描述必填")
            description.length > MAX_DESCRIPTION_LENGTH ->
                put(ShareField.DESCRIPTION, "描述不超过2000字")
        }
        if (!HEX_COLOR.matches(color)) put(ShareField.COVER_COLOR, "封面色需为 #RRGGBB")
        if (form.tagIds.any { it <= 0L } || form.tagIds.distinct().size != form.tagIds.size) {
            put(ShareField.TAGS, "标签选择无效")
        }
        if (form.mode == ShareFormMode.PUBLISH) {
            if (form.actionCount < 1) put(ShareField.SOURCE, "模板至少需要 1 个动作")
            if (form.totalSets < 1) put(ShareField.SOURCE, "模板总组数至少为 1")
            if (form.templateData.isNullOrBlank()) put(ShareField.SOURCE, "模板内容为空，无法发布")
        }
        if (form.mode == ShareFormMode.PUBLISH_RECORD && (form.recordId == null || form.recordId <= 0L)) {
            put(ShareField.SOURCE, "分享记录无效，请刷新后重试")
        }
    }

    private fun serverFieldError(message: String): Map<ShareField, String>? = when {
        message.contains("名称") -> mapOf(ShareField.NAME to message)
        message.contains("描述") || message.contains("介绍") -> mapOf(ShareField.DESCRIPTION to message)
        message.contains("封面") || message.contains("颜色") -> mapOf(ShareField.COVER_COLOR to message)
        message.contains("标签") -> mapOf(ShareField.TAGS to message)
        message.contains("动作") || message.contains("组数") || message.contains("模板数据") ->
            mapOf(ShareField.SOURCE to message)
        else -> null
    }

    private fun appendUnique(
        existing: List<SharedTemplateRecord>,
        incoming: List<SharedTemplateRecord>
    ): List<SharedTemplateRecord> {
        val result = existing.toMutableList()
        val indices = existing.mapIndexed { index, item -> item.id to index }.toMap().toMutableMap()
        incoming.forEach { record ->
            val index = indices[record.id]
            if (index == null) {
                indices[record.id] = result.size
                result += record
            } else {
                result[index] = record
            }
        }
        return result
    }

    private companion object {
        const val PAGE_SIZE = 20
        const val DEFAULT_TIMEOUT_MILLIS = 6_000
        const val MAX_NAME_LENGTH = 50
        const val MAX_DESCRIPTION_LENGTH = 2_000
        val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")
    }
}
