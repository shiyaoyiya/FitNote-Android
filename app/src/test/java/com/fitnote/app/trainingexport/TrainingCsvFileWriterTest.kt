package com.fitnote.app.trainingexport

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingCsvFileWriterTest {
    @Test
    fun `writes the complete bom document and uses the original file name shape`() {
        val bytes = "日期,模板\n2026-12-15,胸日".toByteArray(Charsets.UTF_8)
        val output = ByteArrayOutputStream()

        val result = TrainingCsvFileWriter().write({ output }, bytes)

        assertTrue(result.isSuccess)
        assertArrayEquals(bytes, output.toByteArray())
        assertEquals(
            "FitNote训练记录-20261215-223045.csv",
            trainingCsvFileName(LocalDateTime.of(2026, 12, 15, 22, 30, 45))
        )
    }

    @Test
    fun `partial output failure removes the target and reports an unsuccessful export`() {
        var cleaned = false
        val output = object : OutputStream() {
            override fun write(oneByte: Int) {
                throw IOException("空间不足")
            }
        }

        val result = TrainingCsvFileWriter().write(
            openOutput = { output },
            bytes = "日期,模板".toByteArray(),
            cleanup = { cleaned = true }
        )

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("空间不足"))
        assertTrue(cleaned)
    }

    @Test
    fun `an unavailable target is reported without claiming a successful export`() {
        var cleaned = false

        val result = TrainingCsvFileWriter().write(
            openOutput = { null },
            bytes = "日期,模板".toByteArray(),
            cleanup = { cleaned = true }
        )

        assertTrue(result.isFailure)
        assertEquals("无法打开导出位置", result.exceptionOrNull()?.message)
        assertTrue(cleaned)
    }
}
