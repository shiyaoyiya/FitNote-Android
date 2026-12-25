package com.fitnote.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("shared_plan_collect")
public class SharedPlanCollect {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long planId;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
