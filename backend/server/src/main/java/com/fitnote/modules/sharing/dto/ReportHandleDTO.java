package com.fitnote.modules.sharing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReportHandleDTO {
    @NotBlank(message = "目标类型必填")
    private String targetType;
    @NotNull(message = "目标 ID 必填")
    private Long targetId;
    /** 1 确认违规下架 / 2 不违规恢复 */
    @NotNull(message = "处置动作必填")
    private Integer action;
}