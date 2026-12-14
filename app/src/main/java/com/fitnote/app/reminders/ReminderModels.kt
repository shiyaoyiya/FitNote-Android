package com.fitnote.app.reminders

import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.PlanDayResolution
import com.fitnote.app.domain.TrainingPlanRules
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

data class ReminderSettings(
    val enabled: Boolean = false,
    val hour: Int = ReminderRules.DEFAULT_HOUR,
    val minute: Int = ReminderRules.DEFAULT_MINUTE
)

data class ReminderPlanSnapshot(
    val plan: PlanEntity?,
    val slots: List<PlanSlotEntity>,
    val templates: List<TemplateEntity>,
    val dayTemplates: List<DayTemplateEntity>,
    val days: List<DayEntity>
)

data class ReminderDecision(
    val date: String,
    val templateName: String
) {
    val title: String get() = "今日训练：$templateName"
    val body: String get() = "按当前分化计划，今天安排“$templateName”。点击进入今天的训练。"
}

sealed interface ReminderTriggerResult {
    data object Disabled : ReminderTriggerResult
    data object NotTrainingDay : ReminderTriggerResult
    data object PermissionDenied : ReminderTriggerResult
    data class Notified(val decision: ReminderDecision) : ReminderTriggerResult
    data class Failed(val message: String) : ReminderTriggerResult
}

object ReminderRules {
    const val DEFAULT_HOUR = 20
    const val DEFAULT_MINUTE = 0

    fun isValidTime(hour: Int, minute: Int): Boolean =
        hour in 0..23 && minute in 0..59

    fun normalized(settings: ReminderSettings): ReminderSettings =
        if (isValidTime(settings.hour, settings.minute)) settings
        else settings.copy(hour = DEFAULT_HOUR, minute = DEFAULT_MINUTE)

    fun formatTime(settings: ReminderSettings): String =
        String.format(Locale.US, "%02d:%02d", settings.hour, settings.minute)

    fun nextTriggerAt(
        now: ZonedDateTime,
        hour: Int,
        minute: Int,
        zone: ZoneId = now.zone
    ): ZonedDateTime {
        require(isValidTime(hour, minute)) { "提醒时间无效" }
        val localNow = now.withZoneSameInstant(zone)
        val today = localNow.toLocalDate().atTime(hour, minute).atZone(zone)
        return if (today.isAfter(localNow)) today else today.plusDays(1)
    }

    fun evaluate(snapshot: ReminderPlanSnapshot, date: LocalDate): ReminderDecision? {
        val resolution = TrainingPlanRules.resolveDay(
            plan = snapshot.plan,
            slots = snapshot.slots,
            templates = snapshot.templates,
            dayTemplates = snapshot.dayTemplates,
            days = snapshot.days,
            date = date
        )
        return (resolution as? PlanDayResolution.Training)?.let {
            ReminderDecision(date.toString(), it.templateName)
        }
    }

    fun todayStatus(snapshot: ReminderPlanSnapshot, date: LocalDate): String =
        when (val resolution = TrainingPlanRules.resolveDay(
            plan = snapshot.plan,
            slots = snapshot.slots,
            templates = snapshot.templates,
            dayTemplates = snapshot.dayTemplates,
            days = snapshot.days,
            date = date
        )) {
            is PlanDayResolution.Training -> "今日计划：${resolution.templateName}（会提醒）"
            is PlanDayResolution.Rest -> "今日计划：休息日（不会提醒）"
            is PlanDayResolution.Unavailable -> "今日计划不可用：${resolution.reason}（不会提醒）"
            PlanDayResolution.Disabled -> "未启用分化计划（不会提醒）"
        }
}
