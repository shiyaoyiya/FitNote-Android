package com.fitnote.app

import android.app.Application
import android.net.Uri
import com.fitnote.app.backup.TemplateExchangeService
import com.fitnote.app.backup.TemplateImportPreview
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextImportResult
import com.fitnote.app.trainingtext.TrainingTextPreview
import com.fitnote.app.trainingtext.TrainingTextService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Owns portable template JSON and training-day text exchange only. */
internal class PortableExchangeCoordinator(
    private val app: Application,
    db: AppDatabase,
    private val scope: CoroutineScope,
    private val busy: MutableStateFlow<Boolean>,
    private val reconcileSessions: suspend () -> Unit,
    private val notify: (String) -> Unit
) {
    private val templates = TemplateExchangeService(db)
    private val trainingText = TrainingTextService(db)

    val pendingTemplateExchange = MutableStateFlow<TemplateImportPreview?>(null)
    val pendingTrainingText = MutableStateFlow<TrainingTextPreview?>(null)

    fun previewTemplateExchange(uri: Uri) = scope.launch(Dispatchers.IO) {
        busy.value = true
        try {
            pendingTemplateExchange.value = null
            val bytes = app.contentResolver.openInputStream(uri)?.use {
                it.readNBytes(2_000_001)
            } ?: error("无法读取所选文件")
            require(bytes.size <= 2_000_000) { "模板 JSON 超过 2 MB 限制" }
            pendingTemplateExchange.value = templates.preview(bytes.decodeToString())
        } catch (e: Exception) {
            notify("模板 JSON 无法预览：${e.message ?: "文件解析失败"}")
        } finally {
            busy.value = false
        }
    }

    fun previewTemplateExchangeText(text: String) = scope.launch(Dispatchers.IO) {
        busy.value = true
        try {
            pendingTemplateExchange.value = null
            val trimmed = text.trim()
            val preview = if (trimmed.startsWith("{")) templates.preview(trimmed) else templates.previewText(trimmed)
            pendingTemplateExchange.value = preview
        } catch (e: Exception) {
            notify("模板文本无法预览：${e.message ?: "格式解析失败"}")
        } finally {
            busy.value = false
        }
    }

    fun cancelTemplateExchange() {
        pendingTemplateExchange.value = null
    }

    fun previewTrainingText(date: String, text: String) = scope.launch(Dispatchers.IO) {
        if (busy.value) return@launch
        busy.value = true
        try {
            pendingTrainingText.value = trainingText.preview(date, text)
        } catch (e: Exception) {
            pendingTrainingText.value = null
            notify(e.message ?: "训练文本解析失败")
        } finally {
            busy.value = false
        }
    }

    fun cancelTrainingTextImport() {
        pendingTrainingText.value = null
    }

    fun confirmTrainingTextImport(request: TrainingTextImportRequest) =
        scope.launch(Dispatchers.IO) {
            val preview = pendingTrainingText.value ?: return@launch
            if (busy.value) return@launch
            busy.value = true
            try {
                when (val result = trainingText.confirm(preview, request)) {
                    is TrainingTextImportResult.Imported -> {
                        pendingTrainingText.value = null
                        notify(
                            if (result.repeatedConfirmation) "这份文本已经导入，没有重复添加"
                            else "已导入 ${result.entries} 组训练记录"
                        )
                        reconcileSessions()
                    }
                    is TrainingTextImportResult.Rejected -> notify(result.message)
                }
            } finally {
                busy.value = false
            }
        }

    fun copyTrainingText(date: String, onReady: (String?) -> Unit) = scope.launch {
        val text = withContext(Dispatchers.IO) {
            runCatching { trainingText.copyDay(date) }
                .onFailure { notify(it.message ?: "复制训练文本失败") }
                .getOrNull()
        }
        onReady(text)
        if (text != null) notify("当天有效训练已复制为文本") else notify("这一天没有可复制的有效训练")
    }

    fun confirmTemplateExchange(
        request: TemplateImportRequest,
        onDone: (Boolean) -> Unit = {}
    ) = scope.launch(Dispatchers.IO) {
        val preview = pendingTemplateExchange.value ?: return@launch
        busy.value = true
        var ok = false
        try {
            templates.import(preview.document, request)
            pendingTemplateExchange.value = null
            val skipped = preview.templates.count {
                it.existingTemplateId != null && it.sourceId !in request.overwriteTemplateIds
            }
            val imported = preview.templates.size - skipped
            notify("模板导入完成：处理 $imported 个，跳过 $skipped 个；训练历史未改变")
            ok = true
        } catch (e: Exception) {
            notify("模板导入失败，本地数据未改变：${e.message ?: "写入错误"}")
        } finally {
            busy.value = false
            onDone(ok)
        }
    }

    fun loadTemplateExportText(templateIds: Set<String>, onReady: (String?) -> Unit) = scope.launch {
        val text = withContext(Dispatchers.IO) {
            runCatching {
                require(templateIds.isNotEmpty()) { "请先选择要导出的模板" }
                templates.exportText(templateIds)
            }.onFailure {
                notify("模板导出失败：${it.message ?: "读取错误"}")
            }.getOrNull()
        }
        onReady(text)
    }

    fun exportTemplatesTo(uri: Uri, templateIds: Set<String>) =
        scope.launch(Dispatchers.IO) {
            busy.value = true
            try {
                require(templateIds.isNotEmpty()) { "请先选择要导出的模板" }
                val json = templates.export(templateIds)
                app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    ?: error("无法打开导出位置")
                notify("已导出 ${templateIds.size} 个模板；文件只包含模板和动作定义")
            } catch (e: Exception) {
                notify("模板导出失败：${e.message ?: "写入错误"}")
            } finally {
                busy.value = false
            }
        }
}
