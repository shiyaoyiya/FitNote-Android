package com.fitnote.modules.plan.vo;

import lombok.Data;

@Data
public class PlanActionVO {
    private String name;
    private Integer targetSets;

    public PlanActionVO() {
    }

    public PlanActionVO(String name, Integer targetSets) {
        this.name = name;
        this.targetSets = targetSets;
    }
}
