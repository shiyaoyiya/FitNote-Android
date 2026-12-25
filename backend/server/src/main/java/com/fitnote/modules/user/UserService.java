package com.fitnote.modules.user;

import com.fitnote.common.PageVO;
import com.fitnote.modules.user.dto.UserQueryDTO;
import com.fitnote.modules.user.vo.ShareTemplateMiniVO;
import com.fitnote.modules.user.vo.TrainingCalendarVO;
import com.fitnote.modules.user.vo.TrainingYearCalendarVO;
import com.fitnote.modules.user.vo.UserActionInfoVO;
import com.fitnote.modules.user.vo.UserDetailVO;
import com.fitnote.modules.user.vo.UserTemplateInfoVO;
import com.fitnote.modules.user.vo.UserTrainingStatsVO;

import java.math.BigDecimal;
import java.util.List;

public interface UserService {
    PageVO<UserDetailVO> page(UserQueryDTO query);

    void ban(Long userId);

    void unban(Long userId);

    /**
     * 删除用户（逻辑删除：sys_user.deleted=1，列表与登录都不再可见，底层数据保留可恢复）。
     * 主要用于清理测试账号。
     */
    void deleteUser(Long userId);

    UserDetailVO detail(Long userId);

    long countTodayNew();

    /** 用户画像页 —— 训练统计图需要的所有数据（30天趋势+部位分布+4大核心指标+备份数） */
    UserTrainingStatsVO getUserTrainingStats(Long userId);

    /**
     * 用户画像页 —— 训练日历。
     * 取该用户最新一份可读备份，按自然月返回逐日的训练 / 休息 / 容量情况。
     *
     * @param year  年份；为空取当前年
     * @param month 月份 1-12；为空取当前月
     */
    TrainingCalendarVO getUserTrainingCalendar(Long userId, Integer year, Integer month);

    /** 用户画像页 —— 年度训练日历（点「累计训练天数」卡片弹出）；year 为空取当前年 */
    TrainingYearCalendarVO getUserTrainingYearCalendar(Long userId, Integer year);

    /** 用户画像页 —— 模板信息列表（点「模板总数」卡片弹出） */
    List<UserTemplateInfoVO> getUserTrainingTemplates(Long userId);

    /** 用户画像页 —— 动作信息列表（点「动作总数」卡片弹出） */
    List<UserActionInfoVO> getUserTrainingActions(Long userId);

    /** 用户画像页 —— 分页查询该用户的分享模板（不区分审核状态） */
    PageVO<ShareTemplateMiniVO> pageUserShareTemplates(Long userId, Integer page, Integer size);

    /**
     * 用 GREATEST 原子更新用户的累计训练天数 / 累计容量。
     * 保证并发安全，单调不降低。
     *
     * @return 受影响行数（用户不存在/无权限返回 0）
     */
    int updateStatsGreatest(Long userId, Integer days, BigDecimal volumeKg);

    /**
     * 读取该用户最新备份，回填 SysUser 的 totalTrainDays / totalVolumeKg。
     * 兼容老备份（没有 totalVolumeKg 列）：会从备份 JSON 文件重新解析补算。
     *
     * @return true 做了更新；false 没有备份或无需更新
     */
    boolean refreshTrainStatsFromLatestBackup(Long userId);

    /**
     * 对所有用户执行一次 refreshTrainStatsFromLatestBackup。
     * 一般用于启动兜底。
     */
    void refreshAllTrainStatsFromLatestBackup();
}
