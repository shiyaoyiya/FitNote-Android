package com.fitnote.app.ui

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

internal data class HelpGuideSection(
    val title: String,
    val paragraphs: List<String>,
)

internal val fitNoteHelpSections = listOf(
    HelpGuideSection(
        title = "有效组与容量",
        paragraphs = listOf(
            "只有实际保存的有效组才计入组数和容量。占位组用于表示尚未完成的目标，不计入有效组；递减、暂停或复合组中的多个阶段仍属于同一条组记录。",
            "容量由每组重量与次数的乘积汇总。单侧动作按两侧计算，辅助动作可产生负容量，自重动作按当前动作模式与实际录入事实计算。休息日和有氧记录属于日历事实，但不会混入力量容量或有效组。",
        ),
    ),
    HelpGuideSection(
        title = "训练状态",
        paragraphs = listOf(
            "只选模板还没有有效组时是“待训练”；第一条有效组保存后进入“训练中”。分化计划绑定的模板会直接出现在今日训练按钮上，长按按钮可进入分化计划编辑。",
            "“已完成”只在计划内每个动作都练满目标组数时自动出现，或由你手动结束训练；计划没练完时静默再久也保持“训练中”，后台组间休息计时期间同样不会自动完成。完成后继续补录、修改或删除有效组，会按新的事实回到“训练中”。补录历史日期不会制造进行中的训练。",
        ),
    ),
    HelpGuideSection(
        title = "统计怎么读",
        paragraphs = listOf(
            "统计从已保存的训练事实重新计算。期间汇总可按月或年查看训练天数、有效组与容量；期间变化比较相邻的上一个同类期间。上期为零时只显示实际差值，不编造百分比。",
            "细分部位趋势沿用自定义分类和原版细分部位，可切换近七、十四或三十天窗口。多分类动作按归属参与相应部位统计，平均每周由所选窗口折算。修改或删除组后，汇总、趋势和变化随事实更新。",
        ),
    ),
    HelpGuideSection(
        title = "备份与恢复",
        paragraphs = listOf(
            "训练与兼容资料保存在本机，离线也能查看和备份。完整备份是版本 1.0 明文 JSON，可能包含个人训练、身体资料和体重记录，请只保存到可信位置。",
            "导入会先校验和预览。覆盖会替换本机兼容资料，合并按日期处理并在同一天采用文件事实；确认后的写入在一个事务中完成，取消或失败不会留下半份恢复。每次训练完成后会自动保留最近七份本地恢复点。",
        ),
    ),
    HelpGuideSection(
        title = "账号与离线边界",
        paragraphs = listOf(
            "不使用账号也可以查看、录入、导入和备份全部本地训练数据。打开云端、社区或账号资料入口需要可用服务器并登录；离线时应把本机保存理解为本地成功，而不是云端已同步。",
            "登录本身不会自动上传或覆盖训练数据，云端上传与恢复需要你明确发起。退出或登录失效后，实时账号资料不再可用；本地训练事实不会因退出而删除。",
        ),
    ),
    HelpGuideSection(
        title = "估算边界",
        paragraphs = listOf(
            "基础代谢、每日消耗、训练建议和估算力量成绩都是由公式与当前记录得到的参考值。它们用于训练回顾和自我调整，不是医疗诊断、治疗建议或个体健康保证；身体不适时应咨询合格专业人员。",
        ),
    ),
)

@Composable
fun HelpGuideScreen(onBack: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onBack, modifier = Modifier.testTag("help-guide-back")) {
                Text("返回")
            }
            Text(
                "新手指引",
                modifier = Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            "这些说明随应用保存在本机，无需网络即可阅读。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        fitNoteHelpSections.forEach { section ->
            Panel(Modifier.fillMaxWidth()) {
                Text(
                    section.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                section.paragraphs.forEach { paragraph ->
                    Text(paragraph, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}
