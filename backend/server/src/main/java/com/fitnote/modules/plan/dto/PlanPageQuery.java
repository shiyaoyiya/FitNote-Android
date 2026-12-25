package com.fitnote.modules.plan.dto;

import lombok.Data;

@Data
public class PlanPageQuery {
    private Integer page = 1;
    private Integer size = 10;
    private String keyword;
    private Long tagId;
    private String sort; // 当前固定 hot
}
