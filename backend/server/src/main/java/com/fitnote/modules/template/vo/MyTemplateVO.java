package com.fitnote.modules.template.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
public class MyTemplateVO extends SquareTemplateVO {
    private Integer status;
    /** 0 仅链接可见 / 1 广场可见 */
    private Integer visibility;
    private String shareCode;
    private String shareUrl;
    private String rejectReason;
    private LocalDateTime auditTime;
}
