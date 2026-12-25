package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/** 用户画像页 —— 年度训练日历（点「累计训练天数」卡片弹出） */
@Data
public class TrainingYearCalendarVO {
    /** 年份 */
    private Integer year;
    /** 该年已过天数：历史年=全年天数，当前年=今天是第几天，未来年=0；出勤率的分母 */
    private Integer elapsedDays;
    /** 该年有训练的天数 */
    private Integer trainedDays;
    /** 该年标记休息日的天数 */
    private Integer restDays;
    /** 该年训练容量合计 kg */
    private BigDecimal totalVolumeKg;
    /** 该年最长连续训练天数 */
    private Integer longestStreak;
    /** 全年逐日（1/1 到 12/31，按日期升序） */
    private List<TrainingYearDayVO> days;
}
