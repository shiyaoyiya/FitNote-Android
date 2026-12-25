package com.fitnote.modules.plan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理员下架已上架计划（status 1 → 3）的请求体。
 * 下架原因必填，会写入 shared_plan.reject_reason 并推送给作者。
 */
@Data
public class PlanOfflineDTO {
    @NotBlank(message = "下架原因不能为空")
    @Size(max = 200, message = "下架原因不能超过 200 字")
    private String rejectReason;
}