package com.fitnote.app.backup

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * The last snapshot that the user successfully exported or uploaded.
 *
 * A baseline is deliberately a complete version 1.0 document: it is not a
 * second source of training facts, only the private comparison point for the
 * next incremental export.
 */
interface BackupBaselineStore {
    fun readSnapshot(): String?
    fun writeSnapshot(snapshot: String)
}

class FileBackupBaselineStore(private val file: File) : BackupBaselineStore {
    override fun readSnapshot(): String? = file.takeIf { it.isFile }?.readText(Charsets.UTF_8)

    override fun writeSnapshot(snapshot: String) {
        val parent = file.parentFile
        check(parent == null || parent.isDirectory || parent.mkdirs()) { "无法创建备份基线目录" }
        val temporary = File(parent, file.name + ".tmp")
        try {
            temporary.writeText(snapshot, Charsets.UTF_8)
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }
}

data class PreparedBackup(
    val content: String,
    val snapshotToCommit: String,
    val incremental: Boolean
)

class BaselineBackupRequiredException :
    IllegalStateException("尚无成功备份基线，请先完成一次完整备份，再生成增量备份")

/**
 * Builds cross-device compatible incremental documents from the normal
 * version 1.0 exporter. It never reads Room directly and never mutates facts.
 */
class IncrementalBackupService(
    private val exportFull: suspend () -> String,
    private val baselineStore: BackupBaselineStore
) {
    suspend fun prepareFull(): PreparedBackup {
        val snapshot = exportFull()
        return PreparedBackup(snapshot, snapshot, incremental = false)
    }

    suspend fun prepareIncremental(): PreparedBackup {
        val current = exportFull()
        val baseline = baselineStore.readSnapshot() ?: throw BaselineBackupRequiredException()
        val currentRoot = parseRoot(current, "当前备份")
        val baselineRoot = parseRoot(baseline, "备份基线")
        val currentData = currentRoot.objectOrNull("data")
            ?: error("当前备份缺少 data")
        val currentDays = currentData.objectOrNull("fitness_daydata") ?: JsonObject()
        val baselineDays = baselineRoot.objectOrNull("data")
            ?.objectOrNull("fitness_daydata") ?: JsonObject()

        val changedDays = JsonObject()
        currentDays.entrySet().forEach { (date, day) ->
            if (baselineDays.get(date) != day) changedDays.add(date, day.deepCopy())
        }
        val incrementalData = JsonObject()
        currentData.entrySet().forEach { (name, value) ->
            if (name != "fitness_daydata") incrementalData.add(name, value.deepCopy())
        }
        incrementalData.add("fitness_daydata", changedDays)

        val incrementalRoot = JsonObject()
        currentRoot.entrySet().forEach { (name, value) ->
            if (name !in setOf("backupType", "baselineBackupTime", "baselineFingerprint", "data")) {
                incrementalRoot.add(name, value.deepCopy())
            }
        }
        incrementalRoot.addProperty("backupType", "incremental")
        incrementalRoot.addProperty(
            "baselineBackupTime",
            baselineRoot.get("backupTime")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        )
        incrementalRoot.addProperty("baselineFingerprint", sha256(baseline))
        incrementalRoot.add("data", incrementalData)
        return PreparedBackup(
            content = incrementalRoot.toString(),
            snapshotToCommit = current,
            incremental = true
        )
    }

    fun recordSuccessfulBackup(snapshot: String) {
        // 快照直接来自本项目导出器，无需再次整份解析 3~4 MB JSON；
        // 只做落盘写入，避免备份完成阶段出现“进度卡住”的停顿。
        baselineStore.writeSnapshot(snapshot)
    }

    private fun parseRoot(text: String, label: String): JsonObject =
        runCatching { JsonParser.parseString(text).asJsonObject }
            .getOrElse { error("${label}不是有效的 JSON") }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

private fun JsonObject.objectOrNull(name: String): JsonObject? =
    get(name)?.takeIf { it.isJsonObject }?.asJsonObject
