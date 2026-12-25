package com.fitnote.modules.user.vo;

import lombok.Data;

/** 模板里的一个动作（模板信息弹窗里按顺序展示） */
@Data
public class TemplateActionItemVO {
    /** 在模板里的顺序，从 1 开始 */
    private Integer order;
    /** 动作名 */
    private String name;
    /** 模板给这个动作定的目标组数 */
    private Integer sets;
    /** 动作部位（胸部/背部/腿部/肩部/手臂/腹部），动作库没填时为空串 */
    private String categoryName;
}
