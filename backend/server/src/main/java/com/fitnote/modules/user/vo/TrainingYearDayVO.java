package com.fitnote.modules.user.vo;

import lombok.Data;

/** 年度日历的单日格子：一年 365 个格子只需要"有没有训练"，不带明细 */
@Data
public class TrainingYearDayVO {
    /** yyyy-MM-dd */
    private String date;
    /** 是否有训练 */
    private boolean trained;
    /** 是否标记休息日 */
    private boolean restDay;
}
