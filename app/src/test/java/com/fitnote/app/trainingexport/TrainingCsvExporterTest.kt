package com.fitnote.app.trainingexport

import com.fitnote.app.domain.BodyweightMode
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class TrainingCsvExporterTest {
    @Test
    fun `original csv columns dates and spreadsheet escaping are preserved`() {
        val document = TrainingCsvExporter.export(
            listOf(
                TrainingCsvDay(
                    date = "2026-12-15",
                    templates = listOf(
                        TrainingCsvTemplate(
                            name = "胸,日",
                            actions = listOf(
                                TrainingCsvAction(
                                    name = "卧推 \"上斜\"",
                                    bodyweightMode = BodyweightMode.EXTERNAL,
                                    unilateral = false,
                                    sets = listOf(
                                        TrainingCsvSet(listOf(TrainingCsvStage(10, 50.0))),
                                        TrainingCsvSet(
                                            listOf(
                                                TrainingCsvStage(10, 50.0),
                                                TrainingCsvStage(8, 40.0)
                                            )
                                        )
                                    )
                                ),
                                TrainingCsvAction(
                                    name = "引体向上",
                                    bodyweightMode = BodyweightMode.BODYWEIGHT,
                                    unilateral = false,
                                    sets = listOf(TrainingCsvSet(listOf(TrainingCsvStage(8, 0.0))))
                                )
                            )
                        )
                    )
                ),
                TrainingCsvDay(
                    date = "2026-12-14",
                    templates = listOf(
                        TrainingCsvTemplate(
                            name = "慢跑",
                            aerobic = true
                        )
                    )
                )
            )
        )

        assertEquals(
            "日期,模板,动作,组数,总容量(kg),总次数,侧别,模式\n" +
                "2026-12-14,慢跑,（有氧）,-,0,-,-,-\n" +
                "2026-12-15,\"胸,日\",\"卧推 \"\"上斜\"\"\",2,1320,28,双侧,常规负重",
            document.text
        )
        assertEquals(2, document.dataRows)
        assertArrayEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
                document.text.toByteArray(Charsets.UTF_8),
            document.encodedBytes()
        )
        assertEquals('\uFEFF', document.encodedBytes().decodeToString().first())
    }
}
