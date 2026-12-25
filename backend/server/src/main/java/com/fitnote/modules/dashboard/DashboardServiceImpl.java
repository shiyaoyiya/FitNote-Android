package com.fitnote.modules.dashboard;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.dashboard.vo.DashboardStatsVO;
import com.fitnote.modules.dashboard.vo.TrendVO;
import com.fitnote.modules.user.UserService;
import com.fitnote.support.AsyncTaskSupport;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class DashboardServiceImpl implements DashboardService {

    private final SysUserMapper userMapper;
    private final UserService userService;
    private final AsyncTaskSupport asyncTaskSupport;

    /**
     * 是否在「进程内第一次访问 Dashboard」时自动触发全用户统计重算。
     * 默认关闭：该任务会遍历所有用户并逐个读取/解析备份 JSON 文件，IO 极重，
     * 触发期间会明显拖慢后台所有请求。需要时由管理端显式调用刷新接口。
     */
    @Value("${fitnote.stats.auto-refresh-on-first-dashboard:false}")
    private boolean autoRefreshOnFirstDashboard;

    /** 兜底刷新只触发一次（进程生命周期内） */
    private final AtomicBoolean fallbackTriggered = new AtomicBoolean(false);

    @Override
    public DashboardStatsVO stats() {
        Long totalUsers = userMapper.selectCount(null);

        LocalDateTime startOfToday = LocalDate.now().atStartOfDay();
        Long todayNew = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .ge(SysUser::getRegisterTime, startOfToday));
        Long todayActive = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .ge(SysUser::getLastActiveTime, startOfToday));

        // 累计容量：SQL SUM，不再把整张 sys_user 表读进 JVM
        BigDecimal totalVolume = userMapper.sumTotalVolumeKg();
        if (totalVolume == null) totalVolume = BigDecimal.ZERO;

        // 可选兜底：仅当显式开启时，才在首次访问时异步触发一次全用户权威重算
        if (autoRefreshOnFirstDashboard && fallbackTriggered.compareAndSet(false, true)) {
            log.info("Dashboard 1st-request fallback enabled: triggering async refreshAllTrainStatsFromLatestBackup");
            asyncTaskSupport.refreshAllTrainStatsFromLatestBackup();
        }

        return new DashboardStatsVO(
                totalUsers == null ? 0 : totalUsers,
                todayNew == null ? 0 : todayNew,
                todayActive == null ? 0 : todayActive,
                totalVolume
        );
    }

    @Override
    public List<TrendVO> newUsers7Days() {
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(6);
        return buildTrend(start, today, toDayCountMap(userMapper.countRegisterByDay(start.atStartOfDay())));
    }

    @Override
    public List<TrendVO> activeUsers7Days() {
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(6);
        return buildTrend(start, today, toDayCountMap(userMapper.countActiveByDay(start.atStartOfDay())));
    }

    /** 把 SQL GROUP BY 的结果行（d=日期, c=数量）转成 日期→数量 映射 */
    private Map<LocalDate, Long> toDayCountMap(List<Map<String, Object>> rows) {
        Map<LocalDate, Long> grouped = new HashMap<>();
        if (rows == null) return grouped;
        for (Map<String, Object> row : rows) {
            Object d = row.get("d");
            Object c = row.get("c");
            LocalDate day = null;
            if (d instanceof Date) {
                day = ((Date) d).toLocalDate();
            } else if (d instanceof LocalDate) {
                day = (LocalDate) d;
            } else if (d != null) {
                try {
                    day = LocalDate.parse(String.valueOf(d).trim().substring(0, 10));
                } catch (Exception ignore) {
                    continue;
                }
            }
            if (day == null) continue;
            long count = 0L;
            if (c instanceof Number) {
                count = ((Number) c).longValue();
            } else if (c != null) {
                try {
                    count = Long.parseLong(String.valueOf(c).trim());
                } catch (Exception ignore) {
                    // 保持 0
                }
            }
            grouped.put(day, count);
        }
        return grouped;
    }

    private List<TrendVO> buildTrend(LocalDate start, LocalDate end, Map<LocalDate, Long> grouped) {
        // TreeMap 保证按日期升序
        TreeMap<LocalDate, Long> filled = new TreeMap<>();
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            filled.put(d, grouped.getOrDefault(d, 0L));
        }
        List<TrendVO> result = new ArrayList<>(filled.size());
        filled.forEach((d, c) -> {
            String mm = String.format("%02d", d.getMonthValue());
            String dd = String.format("%02d", d.getDayOfMonth());
            result.add(new TrendVO(mm + "-" + dd, c));
        });
        return result;
    }
}
