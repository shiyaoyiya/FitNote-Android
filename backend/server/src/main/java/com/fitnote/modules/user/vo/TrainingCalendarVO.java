package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 用户画像页 —— 训练日历（按月）。
 *
 * <p>替代原先「近 30 天累计容量趋势」折线图：容量只会单调上涨，曲线没有信息量；
 * 日历能直接看出训练频率（哪天练了、哪天休息、连续练了几天）。</p>
 *
 * <p>数据来源：该用户最新一份可读备份里的 {@code fitness_daydata}，
 * 按自然月切片返回。</p>
 */
@Data
public class TrainingCalendarVO {
    /** 日历所属年份 */
    private Integer year;
    /** 日历所属月份（1-12） */
    private Integer month;
    /** 当月已过天数：历史月=整月天数，当前月=今天，未来月=0；用于算出勤率 */
    private Integer elapsedDays;
    /** 当月有训练的天数（休息日不算训练） */
    private Integer trainedDays;
    /** 当月标记为休息日的天数 */
    private Integer restDays;
    /** 当月训练容量合计 kg */
    private BigDecimal monthVolumeKg;
    /** 当月单日最高容量 kg（用于看强度峰值） */
    private BigDecimal bestDayVolumeKg;
    /** 当月最长连续训练天数（休息日/空白日会打断连续） */
    private Integer longestStreak;
    /** 当月逐日数据（1 号到月末，按日期升序） */
    private List<TrainingCalendarDayVO> days;
}
