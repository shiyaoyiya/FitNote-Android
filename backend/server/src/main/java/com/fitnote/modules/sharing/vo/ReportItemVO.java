package com.fitnote.modules.sharing.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ReportItemVO {
    private Long id;
    private String targetType;
    private Long targetId;
    private String targetName;
    private Integer targetStatus;
    private Integer targetVisibility;
    private Long authorId;
    private String authorName;
    private Long reporterId;
    private String reporterName;
    private long reporterUnfairCount;
    private Integer reason;
    private String reasonText;
    private String detail;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime handleTime;
}