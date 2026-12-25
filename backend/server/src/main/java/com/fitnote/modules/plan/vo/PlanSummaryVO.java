package com.fitnote.modules.plan.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class PlanSummaryVO {
    private Long id;
    private String name;
    private String description;
    private String coverColor;
    private String mode;
    private Integer length;
    private Integer trainingDayCount;
    private Integer templateCount;
    private Integer actionCount;
    private Integer totalSets;
    private List<DayStripVO> dayStrip;
    private Integer viewCount;
    private Integer collectCount;
    private Integer downloadCount;
    private LocalDateTime createTime;
    private String userName;
    private List<PlanTagVO> tags;
}
