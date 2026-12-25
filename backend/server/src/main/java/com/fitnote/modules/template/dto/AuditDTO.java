package com.fitnote.modules.template.dto;

import lombok.Data;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Data
public class AuditDTO {
    @NotNull(message = "审核状态必填")
    @Min(value = 1, message = "审核状态值非法")
    @Max(value = 2, message = "审核状态值非法")
    private Integer status;

    private String rejectReason;

    /** 驳回时必须填写原因，但不限制字数（2026-12-09 去掉「不少于 10 字」的限制） */
    @AssertTrue(message = "驳回原因必填")
    public boolean isRejectReasonValid() {
        if (status == null) return true; // 交给 @NotNull 处理
        if (status == 2) {
            return rejectReason != null && !rejectReason.trim().isEmpty();
        }
        return true;
    }
}
