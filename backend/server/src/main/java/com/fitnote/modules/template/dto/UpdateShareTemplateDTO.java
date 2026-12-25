package com.fitnote.modules.template.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * Owner-visible metadata for an existing share. Template facts are intentionally immutable
 * here; republishing different training content creates a new submission instead of silently
 * replacing an already reviewed template.
 */
@Data
public class UpdateShareTemplateDTO {
    @NotBlank(message = "名称必填")
    @Size(max = 50, message = "名称不超过50字")
    private String name;

    @NotBlank(message = "描述必填")
    @Size(max = 2000, message = "描述不超过2000字")
    private String description;

    @NotBlank(message = "封面色必填")
    @Size(max = 32, message = "封面色格式无效")
    private String coverColor;

    private List<Long> tagIds;
}
