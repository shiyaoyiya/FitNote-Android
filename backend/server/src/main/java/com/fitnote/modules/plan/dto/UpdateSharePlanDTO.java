package com.fitnote.modules.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 仅可修改展示字段；快照内容（planData）冻结，不接受更新。
 */
@Data
public class UpdateSharePlanDTO {
    @NotBlank(message = "名称必填")
    @Size(max = 50, message = "名称不超过50字")
    private String name;

    @NotBlank(message = "描述必填")
    @Size(max = 2000, message = "描述不超过2000字")
    private String description;

    @Size(max = 32, message = "封面色格式无效")
    private String coverColor;

    private List<Long> tagIds;
}
