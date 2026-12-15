package com.fitnote.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitnote.app.community.RoomTemplateShareSource
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTemplateShareSourceTest {
    private lateinit var db: AppDatabase

    @Before
    fun createDatabase() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        db.close()
    }

    @Test
    fun localRoomTemplateBecomesOriginalCommunityTemplateDataWithoutChangingIt() = runBlocking {
        val dao = db.dao()
        dao.putAction(ActionEntity("a1", "哑铃卧推"))
        dao.putAction(ActionEntity("a2", "哑铃飞鸟"))
        dao.putTemplate(TemplateEntity("t1", "上肢推", "#378bff", 1))
        dao.putTemplateAction(TemplateActionEntity("t1", "a2", 1, 3))
        dao.putTemplateAction(TemplateActionEntity("t1", "a1", 0, 4))
        dao.putTemplate(TemplateEntity("deleted", "已删除模板", "#000000", 2, deletedAt = 99))
        val beforeTemplates = dao.templates()
        val beforeLinks = dao.templateActions()

        val rows = RoomTemplateShareSource(db).list()

        assertEquals(listOf("上肢推"), rows.map { it.name })
        val shared = rows.single()
        assertEquals("#378BFF", shared.color)
        assertEquals(2, shared.actionCount)
        assertEquals(7, shared.totalSets)
        val json = JsonParser.parseString(shared.templateData).asJsonObject
        assertEquals("上肢推", json.get("name").asString)
        assertEquals("#378BFF", json.get("color").asString)
        assertEquals(
            listOf("哑铃卧推", "哑铃飞鸟"),
            json.getAsJsonArray("actions").map { it.asString }
        )
        assertEquals(4, json.getAsJsonObject("actionSets").get("哑铃卧推").asInt)
        assertEquals(3, json.getAsJsonObject("actionSets").get("哑铃飞鸟").asInt)
        assertEquals(beforeTemplates, dao.templates())
        assertEquals(beforeLinks, dao.templateActions())
    }
}
