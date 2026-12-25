package com.fitnote.modules.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 私密分享（私链）：跳过广场表单，描述 / 封面色 / 标签均可空。 */
@Data
public class PrivateSharePlanDTO {
    @NotBlank(message = "名称必填")
    @Size(max = 50, message = "名称不超过50字")
    private String name;

    @Size(max = 2000, message = "描述不超过2000字")
    private String description;

    @Size(max = 32, message = "封面色格式无效")
    private String coverColor;

    @NotBlank(message = "计划快照数据必填")
    private String planData;

    private List<Long> tagIds;
}