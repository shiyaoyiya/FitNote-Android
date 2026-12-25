package com.fitnote.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享内容（模板 / 计划）的举报记录。
 * status: 0 待处理 / 1 确认违规 / 2 不违规（该举报人的不实举报次数按此统计）。
 */
@Data
@TableName("share_report")
public class ShareReport {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** template / plan */
    private String targetType;
    private Long targetId;
    private Long reporterUserId;
    /** 1 广告引流 2 垃圾信息 3 不良信息 4 侵权抄袭 5 其他 */
    private Integer reason;
    private String detail;
    private Integer status;
    private Long handleAdminId;
    private LocalDateTime handleTime;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}