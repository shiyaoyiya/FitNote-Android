package com.fitnote.modules.plan.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class PlanDownloadVO extends PlanSummaryVO {
    /** 完整快照 JSON 字符串（客户端再解析）。 */
    private String planData;
}
