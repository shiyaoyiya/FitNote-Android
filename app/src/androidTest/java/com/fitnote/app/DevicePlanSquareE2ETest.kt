package com.fitnote.app

import android.content.Context
import android.util.Log
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.account.AndroidAccountProfileCache
import com.fitnote.app.account.AndroidSecureSessionStore
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.planshare.AndroidPlanSquareCache
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.net.HttpURLConnection
import java.net.URL

/**
 * 计划广场端到端闭环（真实部署环境）：Android 客户端走默认配置的 814 后端，
 * 覆盖 提交 → 管理端审核上架 → 广场浏览/搜索/标签筛选 → 详情弹窗 → 导入确认 →
 * 落地断言 → 恢复导入前计划 → 重复导入提示 → 我的分享（改展示信息回待审核 / 下架 /
 * 重提 / 逐天驳回定位）完整闭环。
 *
 * 运行：adb shell am instrument -w -e class com.fitnote.app.DevicePlanSquareE2ETest \
 *        com.fitnote.app.debug.test/androidx.test.runner.AndroidJUnitRunner
 */
@RunWith(AndroidJUnit4::class)
class DevicePlanSquareE2ETest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val serverUrl = "http://47.106.64.79:814"
    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val stamp = System.currentTimeMillis() / 1000 % 1_000_000
    private val userName = "e2e$stamp"
    private val password = "e2ePass123"
    private val email = "e2e$stamp@example.com"
    private val planName = "E2E共享循环$stamp"
    private val planDesc = "模拟器端到端测试计划：推拉腿循环"
    private val planNameEdited = "E2E共享循环${stamp}改"
    private val planDescEdited = "模拟器端到端测试计划：推拉腿循环（已修改）"

    @Before
    fun seed() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        db = AppDatabase.get(context)
        runBlocking {
            db.withTransaction {
                dao.clearPlanSlots()
                dao.clearPlans()
                dao.clearPlanImportBackup()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearActions()
                dao.putActions(
                    listOf(
                        ActionEntity("a-bench", "杠铃卧推"),
                        ActionEntity("a-fly", "哑铃飞鸟"),
                        ActionEntity("a-pullup", "引体向上"),
                        ActionEntity("a-row", "坐姿划船"),
                        ActionEntity("a-squat", "杠铃深蹲")
                    )
                )
                dao.putTemplates(
                    listOf(
                        TemplateEntity("t-push", "推日A", "#112233", 0),
                        TemplateEntity("t-pull", "拉日A", "#223344", 1),
                        TemplateEntity("t-legs", "腿日A", "#334455", 2),
                        TemplateEntity("t-weekly", "周计划模板X", "#556677", 3)
                    )
                )
                dao.putTemplateActions(
                    listOf(
                        TemplateActionEntity("t-push", "a-bench", 0, 4),
                        TemplateActionEntity("t-push", "a-fly", 1, 3),
                        TemplateActionEntity("t-pull", "a-pullup", 0, 4),
                        TemplateActionEntity("t-pull", "a-row", 1, 3),
                        TemplateActionEntity("t-legs", "a-squat", 0, 5),
                        TemplateActionEntity("t-weekly", "a-bench", 0, 3)
                    )
                )
                dao.putPlan(
                    PlanEntity(
                        id = 1,
                        enabled = true,
                        mode = "cycle",
                        cycleLength = 5,
                        startOffset = 0,
                        lastActiveDate = "2026-12-24"
                    )
                )
                dao.putPlanSlots(
                    listOf(
                        PlanSlotEntity("cycle", 0, 0, true, "t-push", "推日A"),
                        PlanSlotEntity("cycle", 1, 1, false, null, ""),
                        PlanSlotEntity("cycle", 2, 2, true, "t-pull", "拉日A"),
                        PlanSlotEntity("cycle", 3, 3, false, null, ""),
                        PlanSlotEntity("cycle", 4, 4, true, "t-legs", "腿日A"),
                        PlanSlotEntity("weekly", 0, 0, true, "t-weekly", "周计划模板X"),
                        PlanSlotEntity("weekly", 1, 1, false, null, ""),
                        PlanSlotEntity("weekly", 2, 2, false, null, "")
                    )
                )
            }
        }
        AndroidSecureSessionStore(context).clear()
        AndroidAccountProfileCache(context).clear()
        context.getSharedPreferences(AndroidPlanSquareCache.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("fitnote_template_square_cache_v1", Context.MODE_PRIVATE).edit().clear().commit()
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    @Test
    fun fullClosedLoopAgainstDeployed814() {
        step("1. 注册并登录（UI，默认服务器 814）")
        registerAndLogin()
        val session = AndroidSecureSessionStore(context).read()
        assertNotNull("注册登录后应有会话", session)
        assertEquals("App 默认服务器应为 814", serverUrl, session!!.serverUrl)
        val userToken = session.accessToken
        val adminToken = adminLogin()

        step("2. 进入分化计划页（从「我的」面板）")
        openPlanEditor()

        step("2.1 缺模板校验：模板被删/归档时拦下并定位到第 1 天")
        runBlocking {
            dao.putPlanSlots(listOf(PlanSlotEntity("cycle", 0, 0, true, "ghost-tpl", "幽灵模板")))
        }
        Thread.sleep(300)
        scrollClick("plan-share-current")
        waitTag("plan-sharing-screen")
        waitText("操作失败")
        assertTrue("应提示第 1 天模板失效", textExists("第 1 天的模板「幽灵模板」已删除或归档", substring = true))
        clickTag("sharing-message-dismiss")
        waitTextGone("操作失败")
        pressBack()
        waitTag("plan-mode-cycle")
        runBlocking {
            dao.putPlanSlots(listOf(PlanSlotEntity("cycle", 0, 0, true, "t-push", "推日A")))
        }
        Thread.sleep(300)

        step("3. 提交分享（分化计划页「分享当前计划」）")
        scrollClick("plan-share-current")
        waitTag("plan-share-form")
        // 表单先于标签词表出现：等标签加载完再点选
        runCatching { compose.waitUntil(10_000) { tagExists("plan-share-tag-8") } }
        log("tag chips present: " + (1..8).filter { tagExists("plan-share-tag-$it") })
        assertTrue("表单应展示冻结快照摘要", textExists("循环计划 · 5 天 · 动作 5 · 组数 19", substring = true))
        assertTrue("冻结快照应含休息日", textExists("第 2 天：休息日"))
        compose.onNodeWithTag("plan-share-name").performTextReplacement(planName)
        compose.onNodeWithTag("plan-share-desc").performTextReplacement(planDesc)
        scrollClick("plan-share-color-#18B68C")
        scrollClick("plan-share-tag-1")
        log("after tag-1: form=" + tagExists("plan-share-form") + " chips=" + (1..8).filter { tagExists("plan-share-tag-$it") })
        scrollClick("plan-share-tag-3")
        scrollClick("plan-share-submit")
        waitText("已提交分享，等待审核")
        clickTag("sharing-message-dismiss")
        waitTextGone("已提交分享，等待审核")

        val shareId = findMyShareId(userToken, planName)
        assertTrue("新提交的分享应出现在我的分享列表", shareId > 0)
        waitTag("sharing-card-$shareId")
        waitText("待审核")
        val minePending = myRecord(userToken, shareId)
        assertEquals(0, minePending.getInt("status"))
        assertEquals(planName, minePending.getString("name"))
        assertEquals("cycle", minePending.getString("mode"))
        assertEquals(5, minePending.getInt("length"))
        assertEquals(3, minePending.getInt("trainingDayCount"))
        assertEquals(3, minePending.getInt("templateCount"))
        assertEquals(5, minePending.getInt("actionCount"))
        assertEquals(19, minePending.getInt("totalSets"))
        assertEquals("#18B68C", minePending.getString("coverColor"))
        assertTrue("标签应包含增肌/力量", tagIds(minePending.getJSONArray("tags")).containsAll(listOf(1L, 3L)))
        assertTrue("待审核不应出现在广场", squareIds(null, planName).isEmpty())

        step("4. 管理端审核通过（上架）")
        val auditPage = call("GET", "/api/admin/plan/audit/page?page=1&size=50&status=0", adminToken)
        assertEquals(200, auditPage.getInt("code"))
        assertTrue("待审核列表应包含新提交", auditIds(auditPage).contains(shareId))
        val auditDetail = call("GET", "/api/admin/plan/audit/$shareId", adminToken)
        assertEquals(200, auditDetail.getInt("code"))
        assertEquals(5, auditDetail.getJSONObject("data").getJSONArray("days").length())
        val approve = call("PUT", "/api/admin/plan/audit/$shareId", adminToken, """{"status":1}""")
        assertEquals(200, approve.getInt("code"))
        assertEquals(1, myRecord(userToken, shareId).getInt("status"))

        step("5. 计划广场：浏览 / 搜索 / 标签筛选")
        pressBack() // 从我的分享返回分化计划
        waitTag("plan-mode-cycle")
        pressBack() // 返回主界面
        waitForMain()
        clickBottomTab("模板")
        waitText("计划广场")
        compose.onNodeWithText("计划广场").performClick()
        waitTag("plan-square-screen")
        waitTag("plan-square-item-$shareId", 25_000)
        assertTrue("广场卡片应显示作者", textExists(userName))
        // 搜索命中
        compose.onNodeWithTag("plan-search-input").performTextReplacement("E2E共享循环$stamp")
        compose.onNodeWithTag("plan-search-input").performImeAction()
        waitTag("plan-square-item-$shareId")
        // 搜索不到
        compose.onNodeWithTag("plan-search-input").performTextReplacement("绝对不存在的计划zzz")
        compose.onNodeWithTag("plan-search-input").performImeAction()
        waitText("没有找到匹配的计划", 20_000)
        waitTagGone("plan-square-item-$shareId")
        // 清空搜索（清空按钮）
        clickTag("plan-search-clear")
        waitTag("plan-square-item-$shareId")
        // 标签筛选：命中（力量 tag=3）
        clickUntilAppears("plan-tag-dropdown", "plan-tag-menu")
        clickTag("plan-tag-3")
        waitTagGone("plan-tag-menu")
        waitTag("plan-square-item-$shareId")
        // 标签筛选：未命中（减脂 tag=2）
        clickUntilAppears("plan-tag-dropdown", "plan-tag-menu")
        clickTag("plan-tag-2")
        waitTagGone("plan-tag-menu")
        waitText("没有找到匹配的计划", 20_000)
        waitTagGone("plan-square-item-$shareId")
        // 回到全部
        clickUntilAppears("plan-tag-dropdown", "plan-tag-menu")
        clickTag("plan-tag-all")
        waitTagGone("plan-tag-menu")
        waitTag("plan-square-item-$shareId")

        step("6. 详情弹窗（逐天展开 + 浏览计数，无收藏入口）")
        val beforeDetail = squareDetail(shareId, null)
        assertEquals(200, beforeDetail.getInt("code"))
        val viewBefore = beforeDetail.getJSONObject("data").getInt("viewCount")
        // 顶部单行布局：标签下拉 | 搜索框 | 我的分享 都可见且可点
        assertTrue("顶栏应显示标签下拉", tagExists("plan-tag-dropdown"))
        assertTrue("顶栏应显示搜索框", tagExists("plan-search-input"))
        assertTrue("顶栏应显示我的分享", tagExists("plan-manage-sharing"))
        compose.onNodeWithTag("plan-square-item-$shareId").performClick()
        waitTag("plan-detail-dialog")
        // 详情加载完成（逐天内容出现）
        waitText("第 5 天", 20_000)
        waitText("杠铃卧推", 20_000)
        assertTrue("详情弹窗应展示第 1 天", textExists("第 1 天"))
        assertTrue("详情弹窗应展示模板名", textExists("推日A"))
        assertTrue("详情弹窗应展示动作组数", textExists("4 组"))
        assertTrue("详情弹窗应展示休息日", textExists("休息日"))
        assertTrue("详情应展示腿日", textExists("腿日A"))
        assertTrue("详情应展示深蹲", textExists("杠铃深蹲"))
        assertTrue("详情弹窗应展示描述", textExists(planDesc))
        assertTrue("详情弹窗应展示作者", textExists(userName))
        assertTrue("详情弹窗应保留「使用这份计划」入口", tagExists("plan-detail-import"))
        assertFalse("收藏已下线：不应出现收藏按钮", tagExists("plan-detail-collect"))
        assertFalse("收藏已下线：不应出现收藏数", textExists("收藏", substring = true))
        val detailAfterView = squareDetail(shareId, userToken)
        assertEquals(200, detailAfterView.getInt("code"))
        val dd = detailAfterView.getJSONObject("data")
        // beforeDetail 本身记一次浏览（返回 viewBefore），UI 打开详情再 +1，下面这次查询又 +1
        assertEquals(viewBefore + 2, dd.getInt("viewCount"))
        assertEquals(5, dd.getJSONArray("days").length())
        val day1 = dd.getJSONArray("days").getJSONObject(0)
        assertEquals("training", day1.getString("kind"))
        assertEquals("推日A", day1.getString("templateName"))
        assertEquals(2, day1.getJSONArray("actions").length())
        assertEquals("rest", dd.getJSONArray("days").getJSONObject(1).getString("kind"))

        step("7. 导入确认（首次）")
        clickTag("plan-detail-import")
        waitTag("plan-import-dialog", 20_000)
        assertTrue(
            "导入确认应说明替换范围",
            textExists("将替换你当前的 循环 计划（共 5 天）", substring = true)
        )
        assertFalse(
            "首次导入不应出现重复导入提示",
            textExists("这份计划之前导入过", substring = true)
        )
        assertTrue("导入确认应列出第 1 天", textExists("第 1 天：推日A（杠铃卧推×4、哑铃飞鸟×3）", substring = true))
        clickTag("plan-import-confirm")
        waitTag("plan-import-message", 20_000)
        compose.onNodeWithTag("plan-import-message").assertTextEquals("已导入 cycle 计划，生成 3 个模板副本")
        clickTag("plan-import-message-dismiss")
        waitTagGone("plan-import-message-dialog")

        step("8. 落地断言（模板副本 / 槽位替换 / 另一 mode 不动 / 自动启用 / 备份）")
        val afterImport = runBlocking {
            ImportSnapshot(
                templates = dao.templates(),
                templateActions = dao.templateActions(),
                actions = dao.actions(),
                plan = dao.plan()!!,
                slots = dao.planSlots(),
                backup = dao.planImportBackup(),
                imports = dao.planShareImports()
            )
        }
        assertEquals("原有 4 个 + 3 个副本 = 7 个模板", 7, afterImport.templates.size)
        val copyPush = afterImport.templates.single { it.name == "推日A（共享）" }
        val copyPull = afterImport.templates.single { it.name == "拉日A（共享）" }
        val copyLegs = afterImport.templates.single { it.name == "腿日A（共享）" }
        assertEquals("#112233", copyPush.color)
        assertEquals("#223344", copyPull.color)
        assertEquals("#334455", copyLegs.color)
        assertEquals(listOf(4, 5, 6), listOf(copyPush.position, copyPull.position, copyLegs.position))
        assertEquals("动作应复用本地同名唯一动作，不新建", 5, afterImport.actions.size)
        val actionsById = afterImport.actions.associateBy { it.id }
        val pushLinks = afterImport.templateActions.filter { it.templateId == copyPush.id }.sortedBy { it.position }
        assertEquals(
            listOf("a-bench" to 4, "a-fly" to 3),
            pushLinks.map { it.actionId to it.targetSets }
        )
        assertEquals(listOf("杠铃卧推", "哑铃飞鸟"), pushLinks.map { actionsById.getValue(it.actionId).name })
        val pullLinks = afterImport.templateActions.filter { it.templateId == copyPull.id }.sortedBy { it.position }
        assertEquals(listOf("a-pullup" to 4, "a-row" to 3), pullLinks.map { it.actionId to it.targetSets })
        val legsLinks = afterImport.templateActions.filter { it.templateId == copyLegs.id }.sortedBy { it.position }
        assertEquals(listOf("a-squat" to 5), legsLinks.map { it.actionId to it.targetSets })

        val cycleSlots = afterImport.slots.filter { it.mode == "cycle" }.sortedBy { it.dayIndex }
        assertEquals(5, cycleSlots.size)
        assertEquals(listOf(0, 1, 2, 3, 4), cycleSlots.map { it.dayIndex })
        assertEquals(listOf(true, false, true, false, true), cycleSlots.map { it.enabled })
        assertEquals(copyPush.id, cycleSlots[0].templateId)
        assertEquals(null, cycleSlots[1].templateId)
        assertEquals(copyPull.id, cycleSlots[2].templateId)
        assertEquals(null, cycleSlots[3].templateId)
        assertEquals(copyLegs.id, cycleSlots[4].templateId)
        // 另一 mode（weekly）原封不动
        val weeklySlots = afterImport.slots.filter { it.mode == "weekly" }.sortedBy { it.dayIndex }
        assertEquals(listOf(0, 1, 2), weeklySlots.map { it.dayIndex })
        assertEquals(listOf(true, false, false), weeklySlots.map { it.enabled })
        assertEquals(listOf("t-weekly", null, null), weeklySlots.map { it.templateId })

        assertEquals("导入后自动启用", true, afterImport.plan.enabled)
        assertEquals("cycle", afterImport.plan.mode)
        assertEquals(5, afterImport.plan.cycleLength)
        assertEquals(0, afterImport.plan.startOffset)
        assertEquals("", afterImport.plan.lastActiveDate)

        val backup = afterImport.backup
        assertNotNull("应保存导入前备份", backup)
        val gson = Gson()
        val backupPlan = gson.fromJson(backup!!.planJson, PlanEntity::class.java)
        assertEquals("2026-12-24", backupPlan.lastActiveDate)
        assertEquals("cycle", backupPlan.mode)
        assertEquals(5, backupPlan.cycleLength)
        val slotType = object : TypeToken<List<PlanSlotEntity>>() {}.type
        val backupSlots: List<PlanSlotEntity> = gson.fromJson(backup.slotsJson, slotType)
        assertEquals("备份应含两种 mode 共 8 条旧槽位", 8, backupSlots.size)
        assertTrue(
            afterImport.imports.any { it.serverUrl == serverUrl && it.remotePlanId == shareId }
        )
        val afterDownload = squareDetail(shareId, userToken).getJSONObject("data")
        assertEquals(1, afterDownload.getInt("downloadCount"))

        step("9. 返回分化计划页：UI 反映导入结果，并恢复导入前计划")
        clickTag("plan-detail-close")
        waitTagGone("plan-detail-dialog")
        openPlanEditorFromCurrentPage()
        waitText("模板：推日A（共享）", 15_000)
        scrollClick("plan-restore-import")
        waitUntil(20_000) {
            runBlocking {
                val p = dao.plan()
                val slots = dao.planSlots()
                p != null && p.lastActiveDate == "2026-12-24" &&
                    slots.any { it.mode == "cycle" && it.dayIndex == 0 && it.templateId == "t-push" } &&
                    slots.any { it.mode == "cycle" && it.dayIndex == 4 && it.templateId == "t-legs" }
            }
        }
        val restored = runBlocking {
            RestoredSnapshot(
                plan = dao.plan()!!,
                slots = dao.planSlots(),
                templates = dao.templates()
            )
        }
        val restoredCycle = restored.slots.filter { it.mode == "cycle" }.sortedBy { it.dayIndex }
        assertEquals(5, restoredCycle.size)
        assertEquals(
            listOf("t-push", null, "t-pull", null, "t-legs"),
            restoredCycle.map { it.templateId }
        )
        assertEquals(listOf(true, false, true, false, true), restoredCycle.map { it.enabled })
        val restoredWeekly = restored.slots.filter { it.mode == "weekly" }.sortedBy { it.dayIndex }
        assertEquals(listOf("t-weekly", null, null), restoredWeekly.map { it.templateId })
        assertEquals("2026-12-24", restored.plan.lastActiveDate)
        assertEquals("cycle", restored.plan.mode)
        assertEquals("恢复备份不删除导入生成的模板副本", 7, restored.templates.size)
        waitText("模板：推日A", 15_000)

        step("10. 重复导入提示（再次导入同一份分享）")
        pressBack()
        waitForMainOrSquare()
        log("STEP 10.0 back 后: square存在=${tagExists("plan-square-screen")} square可见=${runCatching { visibleNode("plan-square-screen").isDisplayed() }.getOrDefault(false)} detail=${tagExists("plan-detail-dialog")} 我的分享=${tagExists("plan-manage-sharing")} 数据备份=${textExists("数据备份")}")
        waitTag("plan-square-item-$shareId", 20_000)
        // 返回广场时列表有入场 stagger 动画，点击可能落空 → 反复点到详情弹窗真正出现为止
        clickUntilAppears("plan-square-item-$shareId", "plan-detail-dialog")
        waitText("使用这份计划", 20_000)
        log("STEP 10.1 详情已开: detail=${tagExists("plan-detail-dialog")} importBtn可见=${runCatching { visibleNode("plan-detail-import").isDisplayed() }.getOrDefault(false)}")
        clickTag("plan-detail-import")
        runCatching { compose.waitUntil(3_000) { tagExists("plan-import-dialog") } }
        log("STEP 10.2 点使用这份计划后: dialog=${tagExists("plan-import-dialog")} detail=${tagExists("plan-detail-dialog")} 使用这份计划=${textExists("使用这份计划")} 正在加载详情=${textExists("正在加载详情…")} 数据备份=${textExists("数据备份")}")
        waitTag("plan-import-dialog", 20_000)
        assertTrue(
            "重复导入应出现提示",
            textExists("这份计划之前导入过：将再生成一套新模板并替换当前计划。")
        )
        clickTag("plan-import-confirm")
        waitTag("plan-import-message", 20_000)
        compose.onNodeWithTag("plan-import-message").assertTextEquals("已导入 cycle 计划，生成 3 个模板副本")
        clickTag("plan-import-message-dismiss")
        waitTagGone("plan-import-message-dialog")
        val second = runBlocking {
            SecondImportSnapshot(
                templates = dao.templates(),
                slots = dao.planSlots(),
                plan = dao.plan()!!
            )
        }
        assertEquals("再次导入应再生成 3 个副本", 10, second.templates.size)
        val copyPush2 = second.templates.single { it.name == "推日A（共享 2）" }
        val copyPull2 = second.templates.single { it.name == "拉日A（共享 2）" }
        val copyLegs2 = second.templates.single { it.name == "腿日A（共享 2）" }
        val secondCycle = second.slots.filter { it.mode == "cycle" }.sortedBy { it.dayIndex }
        assertEquals(
            listOf(copyPush2.id, null, copyPull2.id, null, copyLegs2.id),
            secondCycle.map { it.templateId }
        )
        assertEquals("weekly", second.slots.first { it.mode == "weekly" && it.dayIndex == 0 }.let { "weekly" })
        assertEquals(
            listOf("t-weekly", null, null),
            second.slots.filter { it.mode == "weekly" }.sortedBy { it.dayIndex }.map { it.templateId }
        )
        assertEquals(2, squareDetail(shareId, userToken).getJSONObject("data").getInt("downloadCount"))
        clickTag("plan-detail-close")
        waitTagGone("plan-detail-dialog")

        step("11. 我的分享：改展示信息回待审核")
        clickTag("plan-manage-sharing")
        waitTag("plan-sharing-screen", 15_000)
        waitTag("sharing-card-$shareId", 25_000)
        waitText("已上架")
        assertFalse("收藏已下线：我的分享卡片不应出现收藏数", textExists("收藏", substring = true))
        // 已上架卡片主操作是「编辑」（链接渠道已下线，不再有复制链接）。
        scrollClick("sharing-edit-$shareId")
        waitTag("plan-share-form")
        assertTrue("编辑弹窗标题应为修改展示信息", textExists("修改展示信息"))
        compose.onNodeWithTag("plan-share-name").performTextReplacement(planNameEdited)
        compose.onNodeWithTag("plan-share-desc").performTextReplacement(planDescEdited)
        scrollClick("plan-share-tag-4") // 追加「耐力」标签
        scrollClick("plan-share-submit")
        waitText("修改已提交，等待重新审核", 20_000)
        clickTag("sharing-message-dismiss")
        waitTextGone("修改已提交，等待重新审核")
        waitText("待审核", 20_000)
        waitText(planNameEdited, 15_000)
        val afterEdit = myRecord(userToken, shareId)
        assertEquals("改展示信息后应回到待审核", 0, afterEdit.getInt("status"))
        assertEquals(planNameEdited, afterEdit.getString("name"))
        assertEquals(planDescEdited, afterEdit.getString("description"))
        assertTrue(tagIds(afterEdit.getJSONArray("tags")).containsAll(listOf(1L, 3L, 4L)))
        assertTrue("待审核期间广场不可见", squareIds(null, planNameEdited).isEmpty())

        step("12. 我的分享：下架")
        val planBeforeOffline = runBlocking { dao.plan()!! }
        val slotsBeforeOffline = runBlocking { dao.planSlots() }
        // 待审核非链接分享：主操作是「编辑」，下架收在 ⋯ 菜单里（待审核时叫「撤回分享」）。
        clickMoreItem(shareId, "撤回分享")
        waitText("下架这份计划？")
        clickTag("sharing-offline-confirm")
        waitText("分享已下架，本地原计划和训练记录未改变", 20_000)
        clickTag("sharing-message-dismiss")
        waitTextGone("分享已下架，本地原计划和训练记录未改变")
        waitText("已下架", 20_000)
        assertEquals(3, myRecord(userToken, shareId).getInt("status"))
        assertTrue(squareIds(null, planNameEdited).isEmpty())
        assertNotEquals(200, squareDetail(shareId, null).getInt("code"))
        assertEquals("下架不应改动本地计划", planBeforeOffline, runBlocking { dao.plan()!! })
        assertEquals("下架不应改动本地槽位", slotsBeforeOffline, runBlocking { dao.planSlots() })

        step("13. 我的分享：重提")
        scrollClick("sharing-resubmit-$shareId")
        waitText("已重新提交审核", 20_000)
        clickTag("sharing-message-dismiss")
        waitTextGone("已重新提交审核")
        waitText("待审核", 20_000)
        assertEquals(0, myRecord(userToken, shareId).getInt("status"))

        step("14. 管理端逐天驳回 → 我的分享定位到天")
        val reject = call(
            "PUT",
            "/api/admin/plan/audit/$shareId",
            adminToken,
            """{"status":2,"rejectReason":"第 2、4 天安排需要调整","rejectDays":[2,4]}"""
        )
        assertEquals(200, reject.getInt("code"))
        val rejected = myRecord(userToken, shareId)
        assertEquals(2, rejected.getInt("status"))
        assertEquals("第 2、4 天安排需要调整", rejected.getString("rejectReason"))
        assertEquals(listOf(2, 4), intList(rejected.getJSONArray("rejectDays")))
        // App 内搜索刷新我的分享列表
        compose.onNodeWithTag("sharing-search-input").performScrollTo().performTextReplacement(planNameEdited)
        scrollClick("sharing-search-submit")
        waitText("已驳回", 20_000)
        waitTag("sharing-reject-reason-$shareId", 15_000)
        compose.onNodeWithTag("sharing-reject-reason-$shareId")
            .performScrollTo()
            .assertTextEquals("驳回理由：第 2、4 天安排需要调整")
        compose.onNodeWithTag("sharing-reject-days-$shareId")
            .performScrollTo()
            .assertTextEquals("涉及天数：第 2、4 天")
        waitTag("sharing-resubmit-$shareId")
        assertFalse("已驳回状态不应再出现下架按钮", tagExists("sharing-offline-$shareId"))
        // 驳回后可再次重提，回到待审核并清空驳回信息
        scrollClick("sharing-resubmit-$shareId")
        waitText("已重新提交审核", 20_000)
        clickTag("sharing-message-dismiss")
        waitTextGone("已重新提交审核")
        waitText("待审核", 20_000)
        val resubmitted = myRecord(userToken, shareId)
        assertEquals(0, resubmitted.getInt("status"))
        assertTrue(resubmitted.isNull("rejectReason") || resubmitted.optString("rejectReason").isEmpty())
        assertEquals(emptyList<Int>(), intList(resubmitted.optJSONArray("rejectDays") ?: JSONArray()))

        log("ALL STEPS PASSED shareId=$shareId user=$userName")
    }

    // region UI 流程辅助

    private fun registerAndLogin() {
        waitTag("header-me", 20_000)
        // 首次启动会有「5 步开始第一次训练」引导弹层：先勾「不再提示」，再点右上角 × 关闭（关闭按钮已从底部「知道了」改为 ×）。
        if (textExists("不再提示")) {
            compose.onNodeWithText("不再提示").performClick()
            compose.waitForIdle()
        }
        if (tagExists("first-workout-guide-ok")) {
            clickTag("first-workout-guide-ok")
            compose.waitForIdle()
        }
        waitTagGone("first-workout-guide-ok", 5_000)
        Thread.sleep(600)
        compose.waitForIdle()
        openMePanel()
        clickTag("menu-account-card")
        waitTag("account-username", 15_000)
        compose.onNodeWithText("注册").performScrollTo().performClick()
        waitTag("account-confirm-password", 10_000)
        compose.onNodeWithTag("account-username").performScrollTo().performTextReplacement(userName)
        compose.onNodeWithTag("account-password").performScrollTo().performTextReplacement(password)
        compose.onNodeWithTag("account-confirm-password").performScrollTo().performTextReplacement(password)
        compose.onNodeWithTag("account-register-email").performScrollTo().performTextReplacement(email)
        compose.onNodeWithTag("account-submit").performScrollTo().performClick()
        waitTag("account-profile-panel", 30_000)
        pressBack()
        waitTag("header-me", 15_000)
    }

    /** 点顶栏「我的」按钮打开面板；偶发第一次点击落在正在退场的弹层遮罩上时重试一次。 */
    private fun openMePanel() {
        waitTag("header-me", 20_000)
        compose.waitForIdle()
        clickTag("header-me")
        val opened = runCatching { compose.waitUntil(4_000) { tagExists("menu-account-card") } }.isSuccess
        if (!opened) {
            compose.waitForIdle()
            clickTag("header-me")
            waitTag("menu-account-card", 12_000)
        }
    }

    /** 当前在主界面（有 header-me 顶栏按钮）：打开「我的」面板 → 分化计划。 */
    private fun openPlanEditor() {
        openMePanel()
        runCatching { compose.onNodeWithText("分化计划").performScrollTo() }
        compose.onNodeWithText("分化计划").performClick()
        waitTag("plan-mode-cycle", 20_000)
    }

    /** 从主界面底部标签进入计划广场（模板 tab → 计划广场分段）。 */
    private fun openPlanSquare() {
        clickBottomTab("模板")
        waitText("计划广场", 15_000)
        compose.onNodeWithText("计划广场").performClick()
        waitTag("plan-square-screen", 15_000)
    }

    private fun openPlanEditorFromCurrentPage() {
        openPlanEditor()
    }

    private fun clickBottomTab(label: String) {
        val node = compose.onAllNodesWithText(label).fetchSemanticsNodes()
        // 底栏标签是可点击节点（文本可能被合并到 clickable 父节点），直接按文本点第一个可点击的。
        val clickable = compose.onAllNodes(
            androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.hasClickAction()
        ).fetchSemanticsNodes()
        assertTrue("未找到可点击的底栏「$label」(textNodes=${node.size}, clickable=${clickable.size})", clickable.isNotEmpty())
        compose.onAllNodes(
            androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.hasClickAction()
        )[0].performClick()
        compose.waitForIdle()
    }

    private fun waitForMain() {
        waitTag("header-me", 20_000)
    }

    private fun waitForMainOrSquare() {
        waitTag("plan-square-screen", 20_000)
    }

    private fun pressBack() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    // endregion

    // region Compose 查询辅助

    private fun tagExists(tag: String) =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun textExists(text: String, substring: Boolean = false) =
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    private fun waitTag(tag: String, timeoutMs: Long = 20_000) {
        compose.waitUntil(timeoutMs) { tagExists(tag) }
    }

    private fun waitTagGone(tag: String, timeoutMs: Long = 20_000) {
        compose.waitUntil(timeoutMs) { !tagExists(tag) }
    }

    private fun waitText(text: String, timeoutMs: Long = 20_000, substring: Boolean = false) {
        compose.waitUntil(timeoutMs) { textExists(text, substring) }
    }

    private fun waitTextGone(text: String, timeoutMs: Long = 20_000, substring: Boolean = false) {
        compose.waitUntil(timeoutMs) { !textExists(text, substring) }
    }

    /** 取 tag 对应的"可见"节点：顶栏/分页容器会同时保留多页（同 tag 多节点），优先点当前可见的那个。 */
    private fun visibleNode(tag: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        val all = compose.onAllNodesWithTag(tag)
        val n = all.fetchSemanticsNodes().size
        for (i in 0 until n) {
            if (runCatching { all[i].isDisplayed() }.getOrDefault(false)) return all[i]
        }
        return all[0]
    }

    private fun clickTag(tag: String) {
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
            compose.waitUntil(5_000) { tagExists(tag) }
        }
        visibleNode(tag).performClick()
        compose.waitForIdle()
    }

    private fun scrollClick(tag: String) {
        val node = visibleNode(tag)
        runCatching { node.performScrollTo() }
        node.performClick()
    }

    /** 点卡片右下角的 ⋯ 更多菜单，再点菜单里的文字项（点完菜单自动收起）。 */
    private fun clickMoreItem(recordId: Long, label: String) {
        scrollClick("sharing-more-$recordId")
        compose.waitUntil(5_000) { textExists(label) }
        compose.onNodeWithText(label).performClick()
        compose.waitForIdle()
    }

    /** 反复点击 targetTag，直到 expectTag 出现（切页动画/入场 stagger 期间点击可能落空）。 */
    private fun clickUntilAppears(
        targetTag: String,
        expectTag: String,
        attempts: Int = 4,
        eachWaitMs: Long = 4_000
    ) {
        repeat(attempts) {
            compose.waitForIdle()
            runCatching { visibleNode(targetTag).performClick() }
            if (runCatching { compose.waitUntil(eachWaitMs) { tagExists(expectTag) } }.isSuccess) return
        }
        error("点击 $targetTag 后 $expectTag 仍未出现")
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待条件超时（${timeoutMs}ms）")
            Thread.sleep(120)
            compose.waitForIdle()
        }
    }

    private fun step(title: String) {
        log("STEP $title")
    }

    private fun log(message: String) {
        Log.i("PlanSquareE2E", message)
    }

    // endregion

    // region HTTP 与后端断言

    private fun call(method: String, path: String, token: String? = null, body: String? = null): JSONObject {
        val conn = URL(serverUrl + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("Accept", "application/json")
            if (!token.isNullOrBlank()) conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (!text.trimStart().startsWith("{")) {
                error("HTTP $status $method $path 非 JSON 响应：${text.take(200)}")
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun adminLogin(): String {
        val res = call(
            "POST",
            "/api/auth/admin/login",
            body = """{"username":"admin","password":"admin123"}"""
        )
        assertEquals("管理员登录失败：$res", 200, res.getInt("code"))
        return res.getJSONObject("data").getString("token")
    }

    private fun findMyShareId(token: String, name: String): Long {
        var found = -1L
        val deadline = System.currentTimeMillis() + 15_000
        while (found <= 0 && System.currentTimeMillis() < deadline) {
            val res = call("GET", "/api/plan/mine/page?page=1&size=50", token)
            if (res.getInt("code") == 200) {
                val records = res.getJSONObject("data").getJSONArray("records")
                for (i in 0 until records.length()) {
                    val r = records.getJSONObject(i)
                    if (r.getString("name") == name) found = r.getLong("id")
                }
            }
            if (found <= 0) Thread.sleep(200)
        }
        assertTrue("我的分享中未找到刚提交的计划 $name", found > 0)
        return found
    }

    private fun myRecord(token: String, id: Long): JSONObject {
        val res = call("GET", "/api/plan/mine/page?page=1&size=50", token)
        assertEquals(200, res.getInt("code"))
        val records = res.getJSONObject("data").getJSONArray("records")
        for (i in 0 until records.length()) {
            val r = records.getJSONObject(i)
            if (r.getLong("id") == id) return r
        }
        error("我的分享中未找到 id=$id")
    }

    private fun squareIds(token: String?, keyword: String): List<Long> {
        val encoded = java.net.URLEncoder.encode(keyword, "UTF-8")
        val res = call("GET", "/api/plan/square/page?page=1&size=50&keyword=$encoded", token)
        assertEquals(200, res.getInt("code"))
        val records = res.getJSONObject("data").getJSONArray("records")
        return (0 until records.length()).map { records.getJSONObject(it).getLong("id") }
    }

    private fun squareDetail(id: Long, token: String?): JSONObject =
        call("GET", "/api/plan/square/$id", token)

    private fun auditIds(res: JSONObject): List<Long> {
        assertEquals(200, res.getInt("code"))
        val records = res.getJSONObject("data").getJSONArray("records")
        return (0 until records.length()).map { records.getJSONObject(it).getLong("id") }
    }

    private fun tagIds(tags: JSONArray): List<Long> =
        (0 until tags.length()).map { tags.getJSONObject(it).getLong("id") }

    private fun intList(arr: JSONArray): List<Int> =
        (0 until arr.length()).map { arr.getInt(it) }

    // endregion

    private data class ImportSnapshot(
        val templates: List<TemplateEntity>,
        val templateActions: List<TemplateActionEntity>,
        val actions: List<ActionEntity>,
        val plan: PlanEntity,
        val slots: List<PlanSlotEntity>,
        val backup: com.fitnote.app.data.PlanImportBackupEntity?,
        val imports: List<com.fitnote.app.data.PlanShareImportEntity>
    )

    private data class RestoredSnapshot(
        val plan: PlanEntity,
        val slots: List<PlanSlotEntity>,
        val templates: List<TemplateEntity>
    )

    private data class SecondImportSnapshot(
        val templates: List<TemplateEntity>,
        val slots: List<PlanSlotEntity>,
        val plan: PlanEntity
    )
}