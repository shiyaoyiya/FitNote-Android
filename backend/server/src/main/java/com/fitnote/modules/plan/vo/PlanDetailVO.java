package com.fitnote.modules.plan.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class PlanDetailVO extends PlanSummaryVO {
    private Boolean collected;
    private List<PlanDayVO> days;
    /** 仅按分享码（私密链接）读取时返回完整快照，供链接导入使用。 */
    private String planData;
}
