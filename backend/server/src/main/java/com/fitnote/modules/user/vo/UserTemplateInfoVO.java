package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 用户画像页 —— 模板信息（点「模板总数」卡片弹出） */
@Data
public class UserTemplateInfoVO {
    /** 模板 id（来自最新备份的 fitness_templates；历史已删模板可能为空） */
    private String id;
    /** 模板名 */
    private String name;
    /** 小程序里设置的模板颜色，前端用来画色点 */
    private String color;
    /** 模板内动作数 */
    private Integer actionCount;
    /** 模板计划总组数（模板动作清单的组数之和） */
    private Integer targetSets;
    /** 用这个模板训练过的天数 */
    private Integer trainedDays;
    /** 用这个模板练出来的累计容量 kg */
    private BigDecimal totalVolumeKg;
    /** 最近一次使用日期 yyyy-MM-dd；从未使用为空串 */
    private String lastTrainedDate;
    /** 模板里有哪些动作、什么顺序、每个动作几组（按小程序里的顺序返回） */
    private List<TemplateActionItemVO> actions;
}
