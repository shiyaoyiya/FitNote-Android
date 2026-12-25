package com.fitnote.modules.plan.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/** 管理端审核视图：MyPlanVO + 逐日展开 days + 原始 planData。 */
@Data
@EqualsAndHashCode(callSuper = true)
public class AuditPlanVO extends MyPlanVO {
    private List<PlanDayVO> days;
    private String planData;
}
