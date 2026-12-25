package com.fitnote.modules.template.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 私密分享（私链）：跳过广场表单，描述 / 封面色 / 标签均可空。
 */
@Data
public class PrivateShareTemplateDTO {
    @NotBlank(message = "名称必填")
    @Size(max = 50, message = "名称不超过50字")
    private String name;
    @Size(max = 2000, message = "描述不超过2000字")
    private String description;
    @Size(max = 32, message = "封面色格式无效")
    private String coverColor;
    @NotNull(message = "动作数必填")
    @Min(value = 1, message = "动作数至少为1")
    private Integer actionCount;
    @NotNull(message = "总组数必填")
    @Min(value = 1, message = "总组数至少为1")
    private Integer totalSets;
    @NotBlank(message = "模板数据必填")
    private String templateData;
    private List<Long> tagIds;
}