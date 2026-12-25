package com.fitnote.modules.plan.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class MyPlanVO extends PlanSummaryVO {
    private Integer status;
    /** 0 仅链接可见 / 1 广场可见 */
    private Integer visibility;
    private String rejectReason;
    private List<Integer> rejectDays;
    private LocalDateTime auditTime;
    private String shareCode;
    private String shareUrl;
}
