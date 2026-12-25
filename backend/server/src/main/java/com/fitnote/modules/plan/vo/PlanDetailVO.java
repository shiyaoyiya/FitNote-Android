package com.fitnote.modules.plan.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class PlanDetailVO extends PlanSummaryVO {
    private Boolean collected;
    private List<PlanDayVO> days;
}
