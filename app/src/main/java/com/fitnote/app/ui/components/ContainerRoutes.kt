package com.fitnote.app.ui.components

import android.net.Uri
import android.os.Bundle

/**
 * 走容器变换（Container Transform）的二级页路由表。
 *
 * 统一维护「目的路由 → 来源 key」的映射，根布局用它判断哪些路由属于容器子页、
 * 预测性返回时收回哪个来源、以及从来源页抓哪一帧冻结快照；
 * 页面侧只需要用 [ContainerTransformRoute] 包住内容即可，不再各自硬编码路由判断。
 */
object ContainerRoutes {
    const val TEMPLATE_PATTERN = "template/{id}"
    const val ACTION_HISTORY_PATTERN = "action-history/{actionId}"
    const val LAB_CONTAINER_PATTERN = "lab/container/{key}"
    const val YEAR_PATTERN = "year/{year}"
    const val WORKOUT_PATTERN = "workout/{date}"
    const val FEEDBACK_PATTERN = "feedback?focus={focus}"
    const val TEMPLATE_SHARING_PATTERN = "template-sharing?focus={focus}&label={label}"
    const val PLAN_SHARING_PATTERN = "plan-sharing?autoPublish={autoPublish}&focus={focus}&label={label}"

    private val staticRouteKeys = mapOf(
        "profile-body" to "profile-body",
        "profile-anniversaries" to "profile-anniversaries",
        "profile-plan" to "profile-plan",
        "profile-settings" to "profile-settings",
        "profile-rest-overlay" to "profile-rest-overlay",
        "account" to "account",
        "notifications" to "notifications",
        FEEDBACK_PATTERN to "feedback",
        "reminders" to "reminders",
        "guide" to "guide",
        "component-lab" to "component-lab",
        "ui-hierarchy-lab" to "ui-hierarchy-lab",
        "dark-readability-lab" to "dark-readability-lab",
        "light-highlight-lab" to "light-highlight-lab",
        TEMPLATE_SHARING_PATTERN to "template-sharing",
        PLAN_SHARING_PATTERN to "plan-sharing",
    )

    /** 目的路由是否走容器变换（与 FitNoteRoot 的 composable 注册一一对应）。 */
    fun isContainerRoute(route: String): Boolean =
        route in staticRouteKeys ||
            route == TEMPLATE_PATTERN ||
            route == ACTION_HISTORY_PATTERN ||
            route == LAB_CONTAINER_PATTERN ||
            route == YEAR_PATTERN ||
            route == WORKOUT_PATTERN

    /**
     * 目的路由对应的来源 key：页面 [ContainerTransformPage] 与根布局预测性返回共用同一个值。
     * 动态参数路由从 arguments 取参拼出唯一 key；没有来源时返回 null（页面会退回占位方块）。
     */
    fun sourceKey(route: String, arguments: Bundle? = null): String? = when (route) {
        TEMPLATE_PATTERN -> arguments?.getString("id")?.let { "template/${Uri.decode(it)}" }
        ACTION_HISTORY_PATTERN -> arguments?.getString("actionId")?.let { "action-history/$it" }
        LAB_CONTAINER_PATTERN -> arguments?.getString("key").orEmpty().takeIf { it.isNotEmpty() && it != "none" }
        YEAR_PATTERN -> arguments?.let { args ->
            if (args.containsKey("year")) args.getInt("year") else null
        }?.takeIf { it > 0 }?.let { "year/$it" }
        WORKOUT_PATTERN -> arguments?.getString("date")?.takeIf { it.isNotEmpty() }?.let { "workout/$it" }
        else -> staticRouteKeys[route]
    }
}