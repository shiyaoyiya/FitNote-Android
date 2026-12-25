package com.fitnote.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 计划广场分享单（与 shared_template 平铺独立，不复用其表与接口）。
 * status: 0 待审核 / 1 已上架 / 2 已驳回 / 3 已下架。
 */
@Data
@TableName("shared_plan")
public class SharedPlan {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String name;
    private String description;
    private String coverColor;
    private String mode;
    private Integer length;
    private Integer trainingDayCount;
    private Integer templateCount;
    private Integer actionCount;
    private Integer totalSets;
    private String dayStripJson;
    private String planData;
    private Integer status;
    /** 0 仅凭链接查看 / 1 广场可见 */
    private Integer visibility;
    private String rejectReason;
    private String rejectDaysJson;
    private Long auditAdminId;
    private LocalDateTime auditTime;
    private Integer viewCount;
    private Integer collectCount;
    private Integer downloadCount;
    private String shareCode;
    private String shareUrl;
    @TableLogic
    private Integer deleted;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
