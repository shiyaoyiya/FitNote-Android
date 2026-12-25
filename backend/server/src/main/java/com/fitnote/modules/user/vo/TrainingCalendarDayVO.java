package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 训练日历里的单日格子数据（只暴露日历需要的字段，不给前端塞整份 daydata） */
@Data
public class TrainingCalendarDayVO {
    /** 几号（1-31） */
    private Integer day;
    /** 完整日期 yyyy-MM-dd */
    private String date;
    /** 当天是否有训练（有容量 / 有氧分钟 / 心率记录，且不是休息日） */
    private boolean trained;
    /** 是否标记为休息日 */
    private boolean restDay;
    /** 休息日理由（写在小程序 daydata.templates 的第一个 key 上） */
    private String restReason;
    /** 当天容量 kg */
    private BigDecimal volumeKg;
    /** 有氧分钟数（模板 totalWeight 当分钟用；力量日固定 0） */
    private Integer minutes;
    /** 当天有容量的动作数 */
    private Integer actionCount;
    /** 当天有效组数（total > 0 的记录条数） */
    private Integer setCount;
    /** 当天训练过的模板名（休息日时是休息理由） */
    private List<String> templates;
}
