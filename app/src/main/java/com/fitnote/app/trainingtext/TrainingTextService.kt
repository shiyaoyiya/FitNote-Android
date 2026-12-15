package com.fitnote.app.trainingtext

import androidx.room.withTransaction
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.SetType
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest
import java.time.LocalDate
import java.util.UUID

class TrainingTextService(private val db: AppDatabase) {
    private val dao = db.dao()

    suspend fun preview(date: String, text: String): TrainingTextPreview {
        require(runCatching { LocalDate.parse(date) }.isSuccess) { "训练日期无效" }
        val parsed = TrainingTextParser.parse(text)
        val active = dao.actions().filter { it.deletedAt == null && !it.archived }
        val actions = parsed.actions.mapIndexed { index, action ->
            val ranked = rankActions(action.sourceName, active)
            val exact = ranked.filter { it.second == 1000 }
            val candidates = ranked.map { (candidate, _) ->
                TrainingTextCandidate(candidate.id, candidate.name, candidate.categoryName)
            }
            val match = when {
                exact.size == 1 -> TrainingTextMatch.EXACT
                ranked.isEmpty() -> TrainingTextMatch.NEW
                ranked.size > 1 -> TrainingTextMatch.AMBIGUOUS
                else -> TrainingTextMatch.FUZZY
            }
            val recommended = when {
                exact.size == 1 -> exact.single().first.id
                ranked.size == 1 -> ranked.single().first.id
                else -> null
            }
            TrainingTextActionPreview(
                key = "action:$index",
                sourceName = action.sourceName,
                sets = action.sets,
                match = match,
                candidates = candidates,
                recommendedActionId = recommended
            )
        }
        val issues = parsed.issues.toMutableList()
        if (actions.isEmpty() && issues.isEmpty()) {
            issues += TrainingTextIssue(0, "没有找到可导入的动作和组")
        }
        return TrainingTextPreview(UUID.randomUUID().toString(), date, actions, issues)
    }

    suspend fun copyDay(date: String): String? {
        val parsedDate = LocalDate.parse(date)
        val entries = dao.entries().filter { it.date == date && !it.isPlaceholder }
        val stagesByEntry = dao.stages().groupBy { it.entryId }
        val effective = entries.mapNotNull { entry ->
            val stages = stagesByEntry[entry.id].orEmpty()
                .filter { it.reps > 0 && it.weightKg.isFinite() }
                .sortedWith(compareBy<StageEntity> { it.position }.thenBy { it.id })
            entry.takeIf { stages.isNotEmpty() }?.let { it to stages }
        }
        if (effective.isEmpty()) return null

        val actionsById = dao.actions().associateBy { it.id }
        val actionOrder = dao.dayActions()
            .filter { it.date == date }
            .groupBy { it.actionId }
            .mapValues { (_, links) -> links.minOf { it.position } }
        val groups = effective.groupBy { it.first.actionId }.entries.sortedWith(
            compareBy<Map.Entry<String, List<Pair<EntryEntity, List<StageEntity>>>>> {
                actionOrder[it.key] ?: Int.MAX_VALUE
            }.thenBy { group ->
                group.value.minOf { it.first.position }
            }.thenBy { it.key }
        )
        val snapshot = dao.dayTemplates()
            .filter { it.date == date && !it.isAerobic }
            .minByOrNull { it.position }
        return buildString {
            append(parsedDate.monthValue).append('月').append(parsedDate.dayOfMonth).append('日')
            snapshot?.name?.takeIf { it.isNotBlank() }?.let { append('：').append(it) }
            groups.forEachIndexed { actionIndex, (actionId, records) ->
                append('\n').append(actionIndex + 1).append(". ")
                    .append(actionsById[actionId]?.name ?: "未知动作")
                records.sortedWith(
                    compareBy<Pair<EntryEntity, List<StageEntity>>> { it.first.position }
                        .thenBy { it.first.createdAt }
                        .thenBy { it.first.id }
                ).forEachIndexed { setIndex, (entry, stages) ->
                    val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
                    append('\n').append("第").append(setIndex + 1).append("组")
                    if (type != SetType.NORMAL) append('[').append(type.label).append(']')
                    append('：')
                    append(stages.joinToString(" + ") { stage ->
                        "${stage.reps}次 × ${TrainingTextParser.formatNumber(stage.weightKg)}kg"
                    })
                }
            }
        }
    }

    suspend fun confirm(
        preview: TrainingTextPreview,
        request: TrainingTextImportRequest
    ): TrainingTextImportResult = try {
        confirmWithFaultInjection(preview, request) {}
    } catch (e: TrainingTextValidationException) {
        TrainingTextImportResult.Rejected(e.message ?: "导入内容无效")
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        TrainingTextImportResult.Rejected("导入失败，原有数据未改变：${e.message ?: "写入错误"}")
    }

    internal suspend fun confirmWithFaultInjection(
        preview: TrainingTextPreview,
        request: TrainingTextImportRequest,
        beforeCommit: suspend () -> Unit
    ): TrainingTextImportResult.Imported = db.withTransaction {
        validatePreview(preview)
        val allActions = dao.actions()
        val activeActions = allActions.filter { it.deletedAt == null && !it.archived }
        val activeById = activeActions.associateBy { it.id }
        val categories = dao.categories().associateBy { it.id }
        val actionCategoryRelations = dao.actionCategories()
        val resolutions = resolveActions(
            preview, request, allActions, activeById, categories, actionCategoryRelations
        )

        var snapshot = dao.dayTemplates()
            .filter { it.date == preview.date && !it.isAerobic }
            .minByOrNull { it.position }
        val existingEntries = dao.entries()
        val existingStages = dao.stages()
        val entryIdsByResolution = resolutions.map { resolution ->
            preview.actions[resolution.previewIndex].sets.mapIndexed { setIndex, _ ->
                entryId(preview.token, resolution.previewIndex, setIndex)
            }
        }
        val alreadyPresent = entryIdsByResolution.flatten().filter { id -> existingEntries.any { it.id == id } }
        if (alreadyPresent.isNotEmpty()) {
            validateRepeatedPreview(
                preview, resolutions, alreadyPresent, entryIdsByResolution.flatten(),
                existingEntries, existingStages
            )
            if (entryIdsByResolution.flatten().all { id -> existingEntries.any { it.id == id } }) {
                return@withTransaction TrainingTextImportResult.Imported(
                    entries = entryIdsByResolution.flatten().size,
                    newActions = 0,
                    repeatedConfirmation = true
                )
            }
        }

        var createdActions = 0
        val actionIdsCreatedThisTransaction = mutableSetOf<String>()
        val resolvedActions = resolutions.map { resolution ->
            when (val target = resolution.target) {
                is ResolvedTarget.Existing -> target.actionId
                is ResolvedTarget.Create -> {
                    val existing = activeActions.firstOrNull {
                        normalize(it.name) == normalize(target.name) &&
                            categoryIds(it, dao.actionCategories()).contains(target.categoryId)
                    }
                    if (existing != null) {
                        existing.id
                    } else {
                        val id = newActionId(target.name, target.categoryId)
                        if (actionIdsCreatedThisTransaction.add(id)) {
                            if (allActions.any { it.id == id }) {
                                throw TrainingTextValidationException("同名动作已删除或归档，请更换确认后的动作名称")
                            }
                            val category = categories.getValue(target.categoryId)
                            dao.putAction(
                                ActionEntity(
                                    id = id,
                                    name = target.name,
                                    categories = category.id,
                                    categoryName = category.name,
                                    createdAt = System.currentTimeMillis(),
                                    isUnilateral = false,
                                    bodyweightMode = "EXTERNAL"
                                )
                            )
                            dao.putActionCategories(listOf(ActionCategoryEntity(id, category.id)))
                            createdActions++
                        }
                        id
                    }
                }
            }
        }

        if (snapshot == null) {
            val dayColor = dao.days().firstOrNull { it.date == preview.date }?.color.orEmpty()
            snapshot = DayTemplateEntity(
                id = snapshotId(preview),
                date = preview.date,
                name = "导入训练",
                color = dayColor.ifBlank { "#378BFF" },
                position = dao.dayTemplates().count { it.date == preview.date }
            )
            dao.putDayTemplates(listOf(snapshot))
        }
        val chosenSnapshot = snapshot
        val existingDayActions = dao.dayActions().toMutableList()
        var dayActionPosition = existingDayActions
            .filter { it.date == preview.date && it.templateId == chosenSnapshot.id }
            .maxOfOrNull { it.position }
            ?.plus(1) ?: 0
        val importedSetCounts = resolutions.groupingBy { resolvedActions[it.previewIndex] }
            .fold(0) { total, resolution ->
                total + preview.actions[resolution.previewIndex].sets.size
            }
        importedSetCounts.forEach { (actionId, importedSets) ->
            val existingIndex = existingDayActions.indexOfFirst {
                it.date == preview.date &&
                    it.templateId == chosenSnapshot.id &&
                    it.actionId == actionId
            }
            val existing = existingDayActions.getOrNull(existingIndex)
            val link = if (existing == null) {
                DayActionEntity(
                    date = preview.date,
                    templateId = chosenSnapshot.id,
                    actionId = actionId,
                    position = dayActionPosition++,
                    targetSets = importedSets
                )
            } else {
                existing.copy(
                    position = if (existing.included) existing.position else dayActionPosition++,
                    targetSets = maxOf(existing.targetSets, importedSets),
                    included = true
                )
            }
            if (link != existing) {
                if (existingIndex >= 0) {
                    existingDayActions[existingIndex] = link
                } else {
                    existingDayActions += link
                }
                dao.putDayActions(listOf(link))
            }
        }

        val workingEntries = dao.entries().toMutableList()
        var insertedEntries = 0
        resolutions.forEach { resolution ->
            val action = preview.actions[resolution.previewIndex]
            val actionId = resolvedActions[resolution.previewIndex]
            action.sets.forEachIndexed { setIndex, set ->
                val id = entryIdsByResolution[resolution.previewIndex][setIndex]
                if (workingEntries.any { it.id == id }) return@forEachIndexed
                val placeholderIndex = workingEntries.indexOfFirst {
                    it.date == preview.date &&
                        it.templateId == chosenSnapshot.id &&
                        it.actionId == actionId &&
                        it.isPlaceholder
                }
                val placeholder = workingEntries.getOrNull(placeholderIndex)
                val position = placeholder?.position ?: (
                    workingEntries
                        .filter { it.date == preview.date && it.actionId == actionId }
                        .maxOfOrNull { it.position }
                        ?.plus(1) ?: 0
                    )
                val now = System.currentTimeMillis()
                val entry = EntryEntity(
                    id = id,
                    date = preview.date,
                    templateId = chosenSnapshot.id,
                    actionId = actionId,
                    position = position,
                    type = set.type.name,
                    isPlaceholder = false,
                    createdAt = now,
                    updatedAt = now
                )
                if (placeholder != null) {
                    dao.deleteStagesForEntry(placeholder.id)
                    dao.deleteEntry(placeholder.id)
                    workingEntries.removeAt(placeholderIndex)
                }
                dao.putEntry(entry)
                dao.putStages(
                    set.stages.mapIndexed { stageIndex, stage ->
                        StageEntity(
                            id = stageId(id, stageIndex),
                            entryId = id,
                            position = stageIndex,
                            reps = stage.reps,
                            weightKg = stage.weightKg
                        )
                    }
                )
                workingEntries += entry
                insertedEntries++
            }
        }

        val storedDay = dao.days().firstOrNull { it.date == preview.date }
        if (storedDay == null) {
            dao.putDay(DayEntity(date = preview.date))
        } else if (storedDay.isRestDay) {
            dao.putDay(storedDay.copy(isRestDay = false, color = "", restReason = ""))
        }
        beforeCommit()
        TrainingTextImportResult.Imported(insertedEntries, createdActions, repeatedConfirmation = false)
    }

    private fun validatePreview(preview: TrainingTextPreview) {
        if (!Regex("""[0-9a-fA-F-]{8,80}""").matches(preview.token)) {
            throw TrainingTextValidationException("导入预览已失效，请重新解析")
        }
        if (runCatching { LocalDate.parse(preview.date) }.isFailure) {
            throw TrainingTextValidationException("训练日期无效")
        }
        if (!preview.canConfirm) {
            throw TrainingTextValidationException(
                preview.issues.firstOrNull()?.message ?: "没有可导入的动作和组"
            )
        }
    }

    private fun resolveActions(
        preview: TrainingTextPreview,
        request: TrainingTextImportRequest,
        allActions: List<ActionEntity>,
        activeById: Map<String, ActionEntity>,
        categories: Map<String, com.fitnote.app.data.CategoryEntity>,
        actionCategoryRelations: List<ActionCategoryEntity>
    ): List<ResolvedAction> = preview.actions.mapIndexed { index, action ->
        val decision = request.decisions[action.key]
            ?: action.recommendedActionId?.let(TrainingTextActionDecision::Existing)
            ?: throw TrainingTextValidationException(
                if (action.match == TrainingTextMatch.NEW) {
                    "新动作“${action.sourceName}”需要确认名称和分类"
                } else {
                    "动作“${action.sourceName}”有多个候选，请选择要导入的动作"
                }
            )
        val target = when (decision) {
            is TrainingTextActionDecision.Existing -> {
                if (decision.actionId !in activeById) {
                    throw TrainingTextValidationException("动作“${action.sourceName}”选择的现有动作已不可用")
                }
                ResolvedTarget.Existing(decision.actionId)
            }
            is TrainingTextActionDecision.Create -> {
                val name = decision.name.trim()
                if (name.isEmpty()) throw TrainingTextValidationException("新动作名称不能为空")
                if (name.length > 80) throw TrainingTextValidationException("新动作名称不能超过 80 个字符")
                val category = categories[decision.categoryId]
                    ?: throw TrainingTextValidationException("请为新动作“$name”选择有效分类")
                val sameName = allActions.filter { normalize(it.name) == normalize(name) }
                if (sameName.any { it.deletedAt != null || it.archived }) {
                    throw TrainingTextValidationException("动作“$name”已删除或归档，请更换名称")
                }
                if (sameName.isNotEmpty() && sameName.none { it.id in activeById }) {
                    throw TrainingTextValidationException("动作“$name”已不可用，请更换名称")
                }
                if (sameName.isNotEmpty() &&
                    sameName.none { categoryIds(it, actionCategoryRelations).contains(category.id) }
                ) {
                    throw TrainingTextValidationException("已有分类不同的同名动作“$name”，请选择现有动作或更换名称")
                }
                ResolvedTarget.Create(name, category.id)
            }
        }
        ResolvedAction(index, target)
    }

    private fun validateRepeatedPreview(
        preview: TrainingTextPreview,
        resolutions: List<ResolvedAction>,
        alreadyPresent: List<String>,
        allIds: List<String>,
        existingEntries: List<EntryEntity>,
        existingStages: List<StageEntity>
    ) {
        if (alreadyPresent.size != allIds.size) {
            throw TrainingTextValidationException("该预览已有部分记录，无法安全重复确认，请重新解析")
        }
        resolutions.forEach { resolution ->
            val action = preview.actions[resolution.previewIndex]
            val expectedActionId = when (val target = resolution.target) {
                is ResolvedTarget.Existing -> target.actionId
                is ResolvedTarget.Create -> null
            }
            action.sets.forEachIndexed { setIndex, set ->
                val id = entryId(preview.token, resolution.previewIndex, setIndex)
                val entry = existingEntries.single { it.id == id }
                if (expectedActionId != null && entry.actionId != expectedActionId) {
                    throw TrainingTextValidationException("该预览已导入，不能更换动作；如需更正请编辑当天记录")
                }
                if (entry.type != set.type.name || entry.date != preview.date || entry.isPlaceholder) {
                    throw TrainingTextValidationException("该预览已导入且内容不同，请重新解析后再导入")
                }
                val saved = existingStages.filter { it.entryId == id }.sortedBy { it.position }
                if (saved.size != set.stages.size || saved.zip(set.stages).any { (stored, expected) ->
                        stored.reps != expected.reps || stored.weightKg != expected.weightKg
                    }
                ) {
                    throw TrainingTextValidationException("该预览已导入且组内容不同，请重新解析后再导入")
                }
            }
        }
    }

    private data class ResolvedAction(val previewIndex: Int, val target: ResolvedTarget)

    private sealed interface ResolvedTarget {
        data class Existing(val actionId: String) : ResolvedTarget
        data class Create(val name: String, val categoryId: String) : ResolvedTarget
    }

    private class TrainingTextValidationException(message: String) : IllegalArgumentException(message)

    private fun rankActions(
        source: String,
        actions: List<ActionEntity>
    ): List<Pair<ActionEntity, Int>> {
        val cleanSource = normalize(source)
        return actions.mapNotNull { action ->
            score(cleanSource, normalize(action.name))?.let { action to it }
        }.sortedWith(compareByDescending<Pair<ActionEntity, Int>> { it.second }.thenBy { it.first.name })
    }

    private fun score(source: String, candidate: String): Int? {
        if (source.isEmpty() || candidate.isEmpty()) return null
        if (source == candidate) return 1000
        if (source.contains(candidate)) return 500 + candidate.length
        if (candidate.contains(source) && source.length >= 2) return 500 + source.length
        val sourceWords = keywords(source)
        val candidateWords = keywords(candidate)
        val shared = sourceWords.intersect(candidateWords.toSet())
        if (shared.isEmpty()) return null
        val sufficientlyRelated = shared.size >= 2 ||
            shared.size >= sourceWords.size * 0.5 ||
            shared.size >= candidateWords.size * 0.5
        return if (sufficientlyRelated) shared.size * 100 else null
    }

    private fun keywords(name: String): List<String> =
        ACTION_KEYWORDS.filter { name.contains(it) }

    private fun normalize(raw: String): String =
        raw.replace(Regex("""[\s：:、，,。.]"""), "").lowercase()

    private fun entryId(token: String, actionIndex: Int, setIndex: Int): String =
        "e:txt:$token:$actionIndex:$setIndex"

    private fun stageId(entryId: String, stageIndex: Int): String = "$entryId:g:$stageIndex"

    private fun snapshotId(preview: TrainingTextPreview): String =
        "s:txt:${preview.date}:${hash(preview.token).take(12)}"

    private fun newActionId(name: String, categoryId: String): String =
        "a:txt:${hash(normalize(name) + "|" + categoryId).take(20)}"

    private fun hash(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun categoryIds(
        action: ActionEntity,
        relations: List<ActionCategoryEntity>
    ): List<String> {
        val columns = action.categories.split('|').map { it.trim() }.filter { it.isNotBlank() }
        return columns.ifEmpty {
            relations.filter { it.actionId == action.id }.map { it.categoryId }
        }.distinct()
    }

    private companion object {
        val ACTION_KEYWORDS = listOf(
            "宽距", "窄距", "对握", "反手", "正手",
            "高位", "下拉", "划船", "卧推", "推举",
            "弯举", "臂屈伸", "飞鸟", "夹胸",
            "深蹲", "硬拉", "腿举", "腿屈伸",
            "上斜", "下斜", "平板", "坐姿", "站姿",
            "杠铃", "哑铃", "绳索", "器械", "悍马"
        )
    }
}
