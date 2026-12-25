package com.fitnote.modules.dashboard;

import com.fitnote.common.Result;
import com.fitnote.modules.dashboard.vo.DashboardStatsVO;
import com.fitnote.modules.dashboard.vo.TrendVO;
import com.fitnote.support.AsyncTaskSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;
    private final AsyncTaskSupport asyncTaskSupport;

    @GetMapping("/stats")
    public Result<DashboardStatsVO> stats() {
        return Result.ok(dashboardService.stats());
    }

    @GetMapping("/trend/new-users")
    public Result<List<TrendVO>> newUsers() {
        return Result.ok(dashboardService.newUsers7Days());
    }

    @GetMapping("/trend/active-users")
    public Result<List<TrendVO>> activeUsers() {
        return Result.ok(dashboardService.activeUsers7Days());
    }

    /**
     * 手动触发「全用户训练统计权威重算」（异步执行，接口立即返回）。
     * 取代原先「首次打开首页就自动全量重算」的行为，避免拖慢后台。
     * 仅超级管理员可调用。
     */
    @PostMapping("/refresh-stats")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<String> refreshStats() {
        asyncTaskSupport.refreshAllTrainStatsFromLatestBackup();
        return Result.ok("已开始后台重算，请稍后刷新页面查看");
    }
}
