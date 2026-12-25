package com.fitnote.modules.plan.vo;

import lombok.Data;

/** 广场卡片缩略条的一天：rest 日 templateName/color 为 null。 */
@Data
public class DayStripVO {
    private Integer day;
    private String kind;
    private String templateName;
    private String color;

    public DayStripVO() {
    }

    public DayStripVO(Integer day, String kind, String templateName, String color) {
        this.day = day;
        this.kind = kind;
        this.templateName = templateName;
        this.color = color;
    }
}
