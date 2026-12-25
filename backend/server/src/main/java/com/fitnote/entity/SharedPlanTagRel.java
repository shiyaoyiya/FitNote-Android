package com.fitnote.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("shared_plan_tag_rel")
public class SharedPlanTagRel {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long planId;
    private Long tagId;
}
