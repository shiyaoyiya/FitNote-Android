package com.fitnote.app.trainingtext

import com.fitnote.app.domain.SetType

const val MAX_TRAINING_TEXT_CHARS = 200_000

data class TrainingTextStage(
    val reps: Int,
    val weightKg: Double
)

data class TrainingTextSet(
    val type: SetType,
    val stages: List<TrainingTextStage>
) {
    val reps: Int get() = stages.first().reps
    val weightKg: Double get() = stages.first().weightKg
}

data class TrainingTextIssue(
    val line: Int,
    val message: String
)

enum class TrainingTextMatch {
    EXACT,
    FUZZY,
    AMBIGUOUS,
    NEW
}

data class TrainingTextCandidate(
    val actionId: String,
    val name: String,
    val categoryName: String
)

data class TrainingTextActionPreview(
    val key: String,
    val sourceName: String,
    val sets: List<TrainingTextSet>,
    val match: TrainingTextMatch,
    val candidates: List<TrainingTextCandidate>,
    val recommendedActionId: String?
)

data class TrainingTextPreview(
    val token: String,
    val date: String,
    val actions: List<TrainingTextActionPreview>,
    val issues: List<TrainingTextIssue>
) {
    val canConfirm: Boolean get() = issues.isEmpty() && actions.isNotEmpty()
}

sealed interface TrainingTextActionDecision {
    data class Existing(val actionId: String) : TrainingTextActionDecision
    data class Create(val name: String, val categoryId: String) : TrainingTextActionDecision
}

data class TrainingTextImportRequest(
    val decisions: Map<String, TrainingTextActionDecision> = emptyMap()
)

sealed interface TrainingTextImportResult {
    data class Imported(
        val entries: Int,
        val newActions: Int,
        val repeatedConfirmation: Boolean
    ) : TrainingTextImportResult

    data class Rejected(val message: String) : TrainingTextImportResult
}
