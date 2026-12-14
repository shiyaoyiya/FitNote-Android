package com.fitnote.app.feedback

enum class FeedbackCategory(val code: Int, val label: String) {
    SUGGESTION(1, "产品建议"),
    BUG(2, "Bug 反馈"),
    DATA(3, "数据问题"),
    OTHER(4, "其他");

    companion object {
        fun fromCode(code: Int): FeedbackCategory? = entries.firstOrNull { it.code == code }
    }
}

data class FeedbackForm(
    val category: Int = FeedbackCategory.SUGGESTION.code,
    val title: String = "",
    val content: String = ""
)

data class FeedbackFormErrors(
    val category: String? = null,
    val title: String? = null,
    val content: String? = null
) {
    val isValid: Boolean get() = category == null && title == null && content == null
}

data class FeedbackDraft(
    val category: Int,
    val title: String,
    val content: String
)

data class PendingFeedback(
    val draft: FeedbackDraft,
    val baselineIds: Set<Long>
)

interface FeedbackPendingStore {
    fun read(identity: String): PendingFeedback?
    fun write(identity: String, pending: PendingFeedback)
    fun clear()
}

data class FeedbackItem(
    val id: Long,
    val categoryCode: Int,
    val categoryText: String,
    val title: String,
    val content: String,
    val screenshotUrls: String = "",
    val statusCode: Int,
    val statusText: String,
    val handlerAdminName: String = "",
    val handleReply: String = "",
    val handleTime: String = "",
    val createTime: String = ""
)

data class FeedbackPage(
    val items: List<FeedbackItem>,
    val total: Long
)

object FeedbackRules {
    const val TITLE_MAX_LENGTH = 200
    const val CONTENT_MIN_LENGTH = 10
    const val CONTENT_MAX_LENGTH = 1000

    fun normalized(form: FeedbackForm): FeedbackForm = form.copy(
        title = form.title.trim(),
        content = form.content.trim()
    )

    fun validate(form: FeedbackForm): FeedbackFormErrors {
        val clean = normalized(form)
        return FeedbackFormErrors(
            category = if (FeedbackCategory.fromCode(form.category) == null) "请选择反馈分类" else null,
            title = when {
                clean.title.isBlank() -> "请填写标题"
                clean.title.length > TITLE_MAX_LENGTH -> "标题不超过 ${TITLE_MAX_LENGTH} 个字符"
                else -> null
            },
            content = when {
                clean.content.length < CONTENT_MIN_LENGTH -> "描述不少于 $CONTENT_MIN_LENGTH 个字符"
                clean.content.length > CONTENT_MAX_LENGTH -> "描述不超过 $CONTENT_MAX_LENGTH 个字符"
                else -> null
            }
        )
    }
}

sealed interface FeedbackSubmitState {
    data object Idle : FeedbackSubmitState
    data object Submitting : FeedbackSubmitState
    data class Success(val id: Long, val message: String) : FeedbackSubmitState
    data class Invalid(val message: String) : FeedbackSubmitState
    data class Failed(
        val message: String,
        val canRetry: Boolean = true,
        val requiresLogin: Boolean = false
    ) : FeedbackSubmitState

    data class Unknown(val message: String) : FeedbackSubmitState
    data object Verifying : FeedbackSubmitState
}

data class FeedbackUiState(
    val form: FeedbackForm = FeedbackForm(),
    val validationErrors: FeedbackFormErrors = FeedbackRules.validate(FeedbackForm()),
    val showValidation: Boolean = false,
    val submit: FeedbackSubmitState = FeedbackSubmitState.Idle,
    val items: List<FeedbackItem> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val hasLoaded: Boolean = false,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val listError: String? = null,
    val loadMoreError: Boolean = false,
    val stale: Boolean = false,
    val lastUpdatedAtMillis: Long? = null
)

fun categoryLabel(code: Int): String =
    FeedbackCategory.fromCode(code)?.label ?: "其他"

fun statusLabel(code: Int): String = when (code) {
    0 -> "待处理"
    1 -> "处理中"
    2 -> "已解决"
    3 -> "已拒绝"
    else -> "未知"
}
