package com.fitnote.modules.sharing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ModerationTermDTO {
    private Long id;
    @NotBlank(message = "词条不能为空")
    @Size(max = 64, message = "词条不超过 64 字")
    private String word;
    /** block 硬拦截 / warn 转人工 */
    @NotBlank(message = "级别必填")
    private String level;
    @Size(max = 32, message = "分类不超过 32 字")
    private String category;
    private Integer enabled;
}