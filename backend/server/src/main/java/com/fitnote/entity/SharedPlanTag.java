package com.fitnote.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 计划广场独立标签词表（与 template_tag 分开维护）。 */
@Data
@TableName("shared_plan_tag")
public class SharedPlanTag {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String color;
    private Integer sortOrder;
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
