package com.fitnote.modules.plan.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class PlanAuditDTO {
    @NotNull(message = "审核状态必填")
    @Min(value = 1, message = "审核状态值非法")
    @Max(value = 2, message = "审核状态值非法")
    private Integer status;

    private String rejectReason;

    /** 驳回时关联的第几天（1 起），可选多选；服务端校验落在 1..length */
    private List<Integer> rejectDays;

    @AssertTrue(message = "驳回原因必填")
    public boolean isRejectReasonValid() {
        if (status == null) return true;
        if (status == 2) {
            return rejectReason != null && !rejectReason.trim().isEmpty();
        }
        return true;
    }
}
