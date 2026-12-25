package com.fitnote.app.ui

import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.StatBaselineRepository
import com.fitnote.app.domain.StatTrainingStatus
import com.fitnote.app.domain.TrainingRecommendation
import com.fitnote.app.domain.TrainingRecommendationCalculator
import com.fitnote.app.domain.TrainingVolumeDirection
import java.time.LocalDate

@Composable
internal fun rememberTrainingRecommendation(
    vm: FitNoteViewModel,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    referenceDate: LocalDate = LocalDate.now()
): TrainingRecommendation {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    val savedConfig by vm.statConfig.collectAsStateWithLifecycle()
    val baselines by vm.statBaselines.collectAsStateWithLifecycle()
    val config = remember(savedConfig, baselines) {
        StatBaselineRepository.configFrom(savedConfig, baselines)
    }
    return remember(
        entries, stages, actions, templates, templateActions, days, dayTemplates,
        categories, subcategories, actionCategories, actionSubcategories, config, referenceDate
    ) {
        TrainingRecommendationCalculator.calculate(
            entries = entries,
            stages = stages,
            actions = actions,
            templates = templates,
            templateActions = templateActions,
            categories = categories,
            subcategories = subcategories,
            actionCategories = actionCategories,
            actionSubcategories = actionSubcategories,
            days = days,
            dayTemplates = dayTemplates,
            baselineConfig = config,
            referenceDate = referenceDate
        )
    }
}

@Composable
fun TrainingRecommendationPanel(
    vm: FitNoteViewModel,
    nav: NavController,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    referenceDate: LocalDate = LocalDate.now()
) {
    val recommendation = rememberTrainingRecommendation(
        vm = vm,
        entries = entries,
        stages = stages,
        actions = actions,
        referenceDate = referenceDate
    )

    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect).padding(16.dp).padding(bottom = LocalBottomContentInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Panel(Modifier.fillMaxWidth().testTag("training-recommendation-result")) {
            Text(
                "原版互补训练建议",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                recommendation.conclusion,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("training-recommendation-conclusion")
            )
            Text(
                recommendation.reason,
                modifier = Modifier.testTag("training-recommendation-reason")
            )
            recommendation.recommendedTemplateId?.let { templateId ->
                OutlinedButton(
                    onClick = { nav.navigate("template-preview/$templateId") },
                    modifier = Modifier.testTag("training-recommendation-open-template")
                ) { Text("查看推荐模板") }
            }
            Text(
                "建议只由设备上的已保存事实计算，不需要登录或网络，也不是医疗结论。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider()
        Panel(Modifier.fillMaxWidth()) {
            Text("训练量依据", fontWeight = FontWeight.SemiBold)
            Text(
                "近7天 ${formatNumber(recommendation.volume.currentSevenDaysKg)} kg",
                modifier = Modifier.testTag("training-recommendation-volume-current")
            )
            Text(
                "前7天 ${formatNumber(recommendation.volume.previousSevenDaysKg)} kg",
                modifier = Modifier.testTag("training-recommendation-volume-previous"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val summary = when (recommendation.volume.direction) {
                TrainingVolumeDirection.NO_DATA -> "最近两周没有有效力量容量"
                TrainingVolumeDirection.NEW -> "前7天没有有效力量容量，本周期已有训练记录"
                TrainingVolumeDirection.UNCHANGED -> "与前7天持平"
                TrainingVolumeDirection.INCREASED ->
                    "较前7天增加 ${formatNumber(recommendation.volume.changePercent ?: 0.0)}%"
                TrainingVolumeDirection.DECREASED ->
                    "较前7天减少 ${formatNumber(kotlin.math.abs(recommendation.volume.changePercent ?: 0.0))}%"
            }
            Text(summary, color = MaterialTheme.colorScheme.primary)
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("近28天动作容量平衡", fontWeight = FontWeight.SemiBold)
            if (recommendation.actionBalance.isEmpty()) {
                Text("还没有可比较的有效动作容量。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                recommendation.actionBalance.forEach { action ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(
                            "${action.actionName} · ${formatNumber(action.absoluteVolumeKg)} kg",
                            Modifier.weight(1f)
                        )
                        Text(
                            "${formatNumber(action.sharePercent)}%",
                            modifier = Modifier.testTag("training-recommendation-action-${action.actionId}")
                        )
                    }
                }
                Text(
                    "占比按动作容量的绝对值计算；只统计常规负重与负重自重的容量，自重和辅助动作不计入 kg 容量。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("部位状态依据", fontWeight = FontWeight.SemiBold)
            Text(
                "复用“部位状态”页的基线与统一事实口径。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            recommendation.partStatuses.forEach { assessment ->
                val color = when (assessment.status) {
                    StatTrainingStatus.HIGH -> MaterialTheme.colorScheme.error
                    StatTrainingStatus.NORMAL -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(assessment.partName, Modifier.weight(1f))
                    Text(
                        assessment.status.label,
                        color = color,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("training-recommendation-status-${assessment.partId}")
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
