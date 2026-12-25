package com.fitnote.modules.sharing.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReportSubmitDTO {
    /** template / plan，由具体入口路径决定，请求体可省略 */
    private String targetType;
    @NotNull(message = "被举报内容不能为空")
    private Long targetId;
    @NotNull(message = "举报理由必填")
    @Min(value = 1, message = "举报理由非法")
    @Max(value = 5, message = "举报理由非法")
    private Integer reason;
    @Size(max = 200, message = "补充说明不超过 200 字")
    private String detail;
}