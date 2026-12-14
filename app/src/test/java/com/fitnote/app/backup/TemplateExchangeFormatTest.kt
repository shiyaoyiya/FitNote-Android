package com.fitnote.app.backup

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateExchangeFormatTest {
    private val bench = ActionEntity(
        id = "a:bench",
        name = "卧推",
        categories = "chest",
        subcategories = "chest:upper",
        categoryName = "胸部",
        isUnilateral = false,
        bodyweightMode = "EXTERNAL"
    )
    private val pullUp = ActionEntity(
        id = "a:pull",
        name = "引体向上",
        categories = "back",
        categoryName = "背部",
        isUnilateral = true,
        bodyweightMode = "BODYWEIGHT"
    )
    private val squat = ActionEntity(
        id = "a:squat",
        name = "深蹲",
        categories = "legs",
        categoryName = "腿部",
        bodyweightMode = "WEIGHTED"
    )
    private val chest = TemplateEntity("t:chest", "胸日", "#378BFF", 0)
    private val back = TemplateEntity("t:back", "背日", "#18B68C", 1)

    @Test
    fun `export is versioned and deterministic regardless of database row order`() {
        val links = listOf(
            TemplateActionEntity("t:chest", "a:bench", 0, 3),
            TemplateActionEntity("t:chest", "a:pull", 1, 4),
            TemplateActionEntity("t:back", "a:pull", 0, 5)
        )
        val actionCategories = listOf(
            ActionCategoryEntity("a:bench", "chest"),
            ActionCategoryEntity("a:bench", "back")
        )
        val actionSubcategories = listOf(ActionSubcategoryEntity("a:bench", "chest", "upper"))

        val first = TemplateExchangeFormat.fromLocal(
            setOf("t:chest", "t:back"),
            listOf(back, chest),
            links,
            listOf(squat, pullUp, bench),
            actionCategories,
            actionSubcategories
        )
        val second = TemplateExchangeFormat.fromLocal(
            setOf("t:back", "t:chest"),
            listOf(chest, back),
            links.reversed(),
            listOf(bench, squat, pullUp),
            actionCategories.reversed(),
            actionSubcategories
        )

        val firstText = TemplateExchangeFormat.encode(first)
        val secondText = TemplateExchangeFormat.encode(second)
        assertEquals(firstText, secondText)
        assertFalse(firstText.contains("timestamp"))

        val parsed = TemplateExchangeFormat.parse(firstText)
        assertEquals("fitnote.templates", parsed.format)
        assertEquals(1, parsed.version)
        assertEquals(listOf("背日", "胸日"), parsed.templates.map { it.name })

        val exportedChest = parsed.templates.single { it.name == "胸日" }
        assertEquals("#378BFF", exportedChest.color)
        assertEquals(listOf("a:bench", "a:pull"), exportedChest.actions.map { it.actionId })
        assertEquals(listOf(3, 4), exportedChest.actions.map { it.targetSets })

        val exportedBench = parsed.actions.single { it.id == "a:bench" }
        assertEquals("卧推", exportedBench.name)
        assertEquals(listOf("back", "chest"), exportedBench.categories)
        assertEquals(mapOf("chest" to listOf("upper")), exportedBench.subcategories)
        assertEquals("胸部", exportedBench.categoryName)
        val exportedPullUp = parsed.actions.single { it.id == "a:pull" }
        assertEquals("BODYWEIGHT", exportedPullUp.bodyweightMode)
        assertTrue(exportedPullUp.isUnilateral)
        assertEquals(firstText, TemplateExchangeFormat.encode(parsed))
    }

    @Test
    fun `malformed unsupported and inconsistent template documents are rejected completely`() {
        val valid = TemplateExchangeFormat.encode(
            TemplateExchangeFormat.fromLocal(
                setOf("t:chest"),
                listOf(chest),
                listOf(TemplateActionEntity("t:chest", "a:bench", 0, 3)),
                listOf(bench)
            )
        )
        assertTrue(TemplateExchangeFormat.parse(valid).templates.isNotEmpty())

        val invalidDocuments = listOf(
            "not-json",
            """{"format":"fitnote.templates","version":2,"actions":[],"templates":[]}""",
            """{"format":"other","version":1,"actions":[],"templates":[]}""",
            """{"format":"fitnote.templates","version":1,"actions":[],"templates":{}}""",
            """{"format":"fitnote.templates","version":1,"actions":[],"templates":[{"id":"t","name":"胸日","color":"#378BFF","actions":[{"actionId":"missing","name":"卧推","targetSets":3}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推"}],"templates":[{"id":"t","name":"胸日","color":"red","actions":[{"actionId":"a","name":"卧推","targetSets":3}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推","bodyweightMode":"mystery"}],"templates":[{"id":"t","name":"胸日","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":3}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推"}],"templates":[{"id":"t","name":"胸日","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":0}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推"},{"id":"b","name":"划船"}],"templates":[{"id":"t","name":"胸日","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":3},{"actionId":"b","name":"划船","targetSets":3}]},{"id":"t","name":"重复标识","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":3}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推"}],"templates":[{"id":"t1","name":"同名","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":3}]},{"id":"t2","name":"同名","color":"#378BFF","actions":[{"actionId":"a","name":"卧推","targetSets":3}]}]}""",
            """{"format":"fitnote.templates","version":1,"actions":[{"id":"a","name":"卧推"},{"id":"a","name":"划船"}],"templates":[]}"""
        )
        invalidDocuments.forEach { text ->
            assertTrue("应拒绝损坏文档: $text", runCatching { TemplateExchangeFormat.parse(text) }.isFailure)
        }
    }

    @Test
    fun `preview exposes conflicts and unresolved actions and requires explicit decisions`() {
        val localActions = listOf(
            bench,
            ActionEntity("a:row1", "划船"),
            ActionEntity("a:row2", "划船")
        )
        val localTemplates = listOf(chest)
        val document = TemplateExchangeFormat.parse(
            """
            {"format":"fitnote.templates","version":1,"actions":[
              {"id":"a:bench","name":"卧推","bodyweightMode":"EXTERNAL"},
              {"id":"new:row","name":"划船","bodyweightMode":"EXTERNAL"},
              {"id":"new:press","name":"肩推","categories":["shoulders"],"isUnilateral":true,"bodyweightMode":"ASSISTED"}
            ],"templates":[
              {"id":"in:chest","name":"胸日","color":"#ABCDEF","actions":[
                {"actionId":"a:bench","name":"卧推","targetSets":4},
                {"actionId":"new:press","name":"肩推","targetSets":3}
              ]},
              {"id":"in:other","name":"新计划","color":"#E56388","actions":[
                {"actionId":"new:row","name":"划船","targetSets":5}
              ]}
            ]}
            """.trimIndent()
        )

        val preview = TemplateImportPlanner.preview(document, localActions, localTemplates)
        val conflicted = preview.templates.single { it.sourceId == "in:chest" }
        assertEquals("t:chest", conflicted.existingTemplateId)
        assertEquals("a:bench", conflicted.actions.first().matchedActionId)
        assertNull(conflicted.actions.last().matchedActionId)
        assertNull(preview.templates.single { it.sourceId == "in:other" }.existingTemplateId)
        assertEquals(setOf("new:row", "new:press"), preview.unknownActions.map { it.id }.toSet())
        assertEquals(setOf("new:row"), preview.requiredUnknownActionIds(emptySet()))
        assertEquals(setOf("new:row", "new:press"), preview.requiredUnknownActionIds(setOf("in:chest")))

        val unresolved = preview.requestErrors(
            TemplateImportRequest(overwriteTemplateIds = emptySet(), actionDecisions = emptyMap())
        )
        assertTrue(unresolved.any { it.contains("划船") })
        assertFalse(unresolved.any { it.contains("肩推") })

        val resolved = preview.requestErrors(
            TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest"),
                actionDecisions = mapOf(
                    "new:row" to TemplateActionDecision.Create,
                    "new:press" to TemplateActionDecision.MapTo("a:row1")
                )
            )
        )
        assertTrue(resolved.isEmpty())

        val badTarget = preview.requestErrors(
            TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest"),
                actionDecisions = mapOf(
                    "new:row" to TemplateActionDecision.Create,
                    "new:press" to TemplateActionDecision.MapTo("missing")
                )
            )
        )
        assertTrue(badTarget.any { it.contains("不存在") })
    }

    @Test
    fun `archived and soft deleted identities are not reusable active actions`() {
        val localActions = listOf(
            bench,
            ActionEntity(
                id = "old:archived",
                name = "肩推",
                archived = true
            ),
            ActionEntity(
                id = "old:deleted",
                name = "高位下拉",
                deletedAt = 123L
            )
        )
        val document = TemplateExchangeFormat.parse(
            """
            {"format":"fitnote.templates","version":1,"actions":[
              {"id":"old:archived","name":"肩推"},
              {"id":"old:deleted","name":"高位下拉"}
            ],"templates":[
              {"id":"in:t","name":"新计划","color":"#ABCDEF","actions":[
                {"actionId":"old:archived","name":"肩推","targetSets":3},
                {"actionId":"old:deleted","name":"高位下拉","targetSets":4}
              ]}
            ]}
            """.trimIndent()
        )

        val preview = TemplateImportPlanner.preview(document, localActions, emptyList())

        assertEquals(setOf("old:archived", "old:deleted"), preview.unknownActions.map { it.id }.toSet())
        assertTrue(preview.templates.single().actions.all { it.matchedActionId == null })
        assertTrue(
            preview.requestErrors(
                TemplateImportRequest(actionDecisions = mapOf(
                    "old:archived" to TemplateActionDecision.Create,
                    "old:deleted" to TemplateActionDecision.Create
                ))
            ).isEmpty()
        )
    }
}
