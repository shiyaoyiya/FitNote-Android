package com.fitnote.modules.plan.vo;

import lombok.Data;

import java.util.List;

/** 详情/审核展开的一天：rest 日 actions 为空列表。 */
@Data
public class PlanDayVO {
    private Integer day;
    private String kind;
    private String templateName;
    private String color;
    private List<PlanActionVO> actions;
}
