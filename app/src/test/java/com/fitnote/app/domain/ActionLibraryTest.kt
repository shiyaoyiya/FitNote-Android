package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.SubcategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionLibraryTest {
    private val categories = listOf(
        CategoryEntity("chest", "胸部", position = 0),
        CategoryEntity("custom", "康复", position = 1),
        CategoryEntity("arms", "手臂", position = 2)
    )
    private val subcategories = listOf(
        SubcategoryEntity("chest", "upper", "上胸", 0),
        SubcategoryEntity("chest", "lower", "中下胸", 1),
        SubcategoryEntity("arms", "biceps", "二头", 0)
    )
    private val actions = listOf(
        ActionEntity(
            "bench", "卧推", categories = "arms|chest",
            subcategories = "chest:upper|chest:lower"
        ),
        ActionEntity("fly", "胸肌飞鸟", categories = "chest", subcategories = "chest:lower"),
        ActionEntity("pushup", "俯卧撑", categories = "chest"),
        ActionEntity("curl", "弯举", categories = "arms", subcategories = "arms:biceps"),
        ActionEntity("stretch", "肩部拉伸", categories = "custom"),
        ActionEntity("deleted", "已删除卧推", categories = "chest", deletedAt = 1L),
        ActionEntity("archived", "归档卧推", categories = "chest", archived = true)
    )

    @Test
    fun `category tabs keep original order and count active actions once per category`() {
        val view = ActionLibrary.browse(actions, categories, subcategories, emptyList(), emptyList())

        assertEquals(listOf("all", "chest", "custom", "arms"), view.categories.map { it.id })
        assertEquals(listOf("全部", "胸部", "康复", "手臂"), view.categories.map { it.name })
        assertEquals(listOf(5, 3, 1, 2), view.categories.map { it.count })
    }

    @Test
    fun `browse groups by part then defined subcategory with general last`() {
        val view = ActionLibrary.browse(actions, categories, subcategories, emptyList(), emptyList())

        assertEquals(listOf("chest", "custom", "arms"), view.groups.map { it.categoryId })
        assertEquals(
            listOf("upper", "lower", ActionLibrary.GENERAL_SUBCATEGORY_ID),
            view.groups.first().subgroups.map { it.id }
        )
        assertEquals(listOf("上胸", "中下胸", "通用"), view.groups.first().subgroups.map { it.name })
        assertEquals(listOf("卧推"), view.groups.first().subgroups[0].actions.map { it.name })
        assertEquals(listOf("卧推", "胸肌飞鸟"), view.groups.first().subgroups[1].actions.map { it.name })
        assertEquals(listOf("俯卧撑"), view.groups.first().subgroups[2].actions.map { it.name })
        // 总数按动作去重：卧推同时属于上胸/中下胸，只计 1 个
        assertEquals(3, view.groups.first().totalCount)
    }

    @Test
    fun `selecting a part is a filter while search only matches action names`() {
        val chest = ActionLibrary.browse(
            actions, categories, subcategories, emptyList(), emptyList(), selectedCategoryId = "chest"
        )
        assertEquals(listOf("chest"), chest.groups.map { it.categoryId })
        assertTrue(chest.groups.single().subgroups.flatMap { it.actions }.all { "chest" in it.categories })

        val byName = ActionLibrary.browse(
            actions, categories, subcategories, emptyList(), emptyList(), query = " 卧推 "
        )
        assertEquals(
            listOf("卧推"),
            byName.groups.flatMap { it.subgroups }.flatMap { it.actions }.map { it.name }.distinct()
        )

        val byCategoryText = ActionLibrary.browse(
            actions, categories, subcategories, emptyList(), emptyList(), query = "胸部"
        )
        assertTrue(byCategoryText.groups.isEmpty())
    }

    @Test
    fun `legacy relation rows supply memberships when denormalized columns are blank`() {
        val legacy = listOf(ActionEntity("legacy", "旧动作"))
        val view = ActionLibrary.browse(
            legacy, categories, subcategories,
            listOf(ActionCategoryEntity("legacy", "custom")),
            listOf(ActionSubcategoryEntity("legacy", "custom", "unknown-sub"))
        )

        assertEquals(1, view.categories.single { it.id == "custom" }.count)
        val group = view.groups.single()
        assertEquals("custom", group.categoryId)
        assertEquals("unknown-sub", group.subgroups.single().id)
        assertEquals("unknown-sub", group.subgroups.single().name)
    }

    @Test
    fun `plain legacy subcategory names are mapped back to their category definition`() {
        val legacy = listOf(ActionEntity("legacy-name", "旧命名动作", categories = "chest", subcategories = "上胸"))
        val view = ActionLibrary.browse(legacy, categories, subcategories, emptyList(), emptyList())

        val chest = view.groups.first { it.categoryId == "chest" }
        assertEquals("upper", chest.subgroups.single().id)
        assertEquals("上胸", chest.subgroups.single().name)
    }

    @Test
    fun `an action with several subcategories appears in every matching group`() {
        val view = ActionLibrary.browse(
            actions, categories, subcategories, emptyList(), emptyList(), selectedCategoryId = "chest"
        )

        val chest = view.groups.single()
        assertEquals(1, chest.subgroups.first { it.id == "upper" }.actions.size)
        assertEquals(2, chest.subgroups.first { it.id == "lower" }.actions.size)
        assertEquals(3, chest.totalCount)
    }
}
