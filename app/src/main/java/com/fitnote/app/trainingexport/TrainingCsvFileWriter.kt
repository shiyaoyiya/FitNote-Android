package com.fitnote.app.trainingexport

import java.io.OutputStream
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

fun trainingCsvFileName(now: LocalDateTime): String =
    "FitNote训练记录-${now.format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))}.csv"

/**
 * Completes the whole write before reporting success. A provider may expose a document before all
 * bytes arrive, so any open/write/flush/close failure asks the caller to remove that target.
 */
class TrainingCsvFileWriter {
    fun write(
        openOutput: () -> OutputStream?,
        bytes: ByteArray,
        cleanup: () -> Unit = {}
    ): Result<Unit> = try {
        val output = openOutput() ?: error("无法打开导出位置")
        output.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
        Result.success(Unit)
    } catch (error: Exception) {
        runCatching(cleanup)
        Result.failure(error)
    }
}
