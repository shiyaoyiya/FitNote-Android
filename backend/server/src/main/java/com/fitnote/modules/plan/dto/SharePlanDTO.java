package com.fitnote.modules.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class SharePlanDTO {
    @NotBlank(message = "名称必填")
    @Size(max = 50, message = "名称不超过50字")
    private String name;

    @NotBlank(message = "描述必填")
    @Size(max = 2000, message = "描述不超过2000字")
    private String description;

    /** 可空：缺失按 #378BFF；非法 #RRGGBB 由服务端拦截 */
    @Size(max = 32, message = "封面色格式无效")
    private String coverColor;

    @NotBlank(message = "计划快照数据必填")
    private String planData;

    private List<Long> tagIds;
}
