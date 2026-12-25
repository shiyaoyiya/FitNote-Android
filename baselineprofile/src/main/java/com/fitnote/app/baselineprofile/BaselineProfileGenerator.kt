package com.fitnote.app.baselineprofile

import android.util.Log
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 生成 FitNote 正式包（perf 变体，独立包名 com.fitnote.app.perf）的 Baseline Profile / Startup Profile。
 * 覆盖：冷启动首屏（日历），以及日历、模板（含模板广场/计划广场）、动作、统计、备份五个主页面切换与列表滚动。
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val ui = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        rule.collect(packageName = "com.fitnote.app.perf", maxIterations = 1) {
            pressHome()
            startActivityAndWait()
            ui.waitForIdle()
            Thread.sleep(2500)

            // 首次安装会弹出「5 步开始第一次训练」提示，先关闭再逛页面。
            if (ui.hasObject(By.textContains("5 步开始第一次训练"))) {
                Log.i("BPGen", "onboarding visible, closing")
                ui.click(954, 786)
                Thread.sleep(1000)
                ui.waitForIdle()
            }

            // 五个主页面：日历（首屏）→ 模板 → 动作 → 统计 → 备份
            clickTab(ui, 130) // 日历
            scrollOnce(ui)
            clickTab(ui, 324) // 模板
            Log.i("BPGen", "after template click: 模板中心=" + ui.hasObject(By.text("模板中心")))
            clickTopTab(ui, 864) // 计划广场
            Log.i("BPGen", "after plan square click: planTab=" + ui.hasObject(By.text("计划广场")))
            scrollOnce(ui)
            clickTopTab(ui, 540) // 模板广场
            Log.i("BPGen", "after template square click: tplTab=" + ui.hasObject(By.text("模板广场")))
            scrollOnce(ui)
            clickTopTab(ui, 210) // 本地模板
            clickTab(ui, 540) // 动作
            Log.i("BPGen", "after actions click: 动作库=" + ui.hasObject(By.textContains("动作")))
            scrollOnce(ui)
            clickTab(ui, 756) // 统计
            Log.i("BPGen", "after stats click: 统计=" + ui.hasObject(By.textContains("统计")))
            scrollOnce(ui)
            clickTab(ui, 930) // 备份
            Log.i("BPGen", "after backup click: 备份=" + ui.hasObject(By.textContains("备份")))
            scrollOnce(ui)
            clickTab(ui, 130) // 回到日历
            ui.waitForIdle()
        }
    }

    private fun clickTab(ui: UiDevice, x: Int) {
        ui.click(x, 2220)
        Thread.sleep(1700)
        ui.waitForIdle()
    }

    private fun clickTopTab(ui: UiDevice, x: Int) {
        ui.click(x, 345)
        Thread.sleep(1500)
        ui.waitForIdle()
    }

    private fun scrollOnce(ui: UiDevice) {
        ui.swipe(540, 1700, 540, 700, 12)
        Thread.sleep(350)
        ui.swipe(540, 1500, 540, 1100, 12)
        Thread.sleep(500)
        ui.waitForIdle()
    }
}