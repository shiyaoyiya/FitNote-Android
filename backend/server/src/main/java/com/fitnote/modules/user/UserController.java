package com.fitnote.modules.user;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.modules.user.dto.UserQueryDTO;
import com.fitnote.modules.user.vo.ShareTemplateMiniVO;
import com.fitnote.modules.user.vo.TrainingCalendarVO;
import com.fitnote.modules.user.vo.TrainingYearCalendarVO;
import com.fitnote.modules.user.vo.UserActionInfoVO;
import com.fitnote.modules.user.vo.UserDetailVO;
import com.fitnote.modules.user.vo.UserTemplateInfoVO;
import com.fitnote.modules.user.vo.UserTrainingStatsVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping("/list")
    public Result<PageVO<UserDetailVO>> list(@ModelAttribute UserQueryDTO query) {
        return Result.ok(userService.page(query));
    }

    @GetMapping("/{id}")
    public Result<UserDetailVO> detail(@PathVariable Long id) {
        return Result.ok(userService.detail(id));
    }

    /** 用户画像页：训练统计图（近30天累计容量+部位分布+4大指标+备份数） */
    @GetMapping("/{id}/training-stats")
    public Result<UserTrainingStatsVO> trainingStats(@PathVariable Long id) {
        return Result.ok(userService.getUserTrainingStats(id));
    }

    /** 用户画像页：训练日历（按月，逐日训练/休息/容量 + 月度汇总） */
    @GetMapping("/{id}/training-calendar")
    public Result<TrainingCalendarVO> trainingCalendar(
            @PathVariable Long id,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        return Result.ok(userService.getUserTrainingCalendar(id, year, month));
    }

    /** 用户画像页：年度训练日历（点「累计训练天数」卡片弹出） */
    @GetMapping("/{id}/training-calendar/year")
    public Result<TrainingYearCalendarVO> trainingYearCalendar(
            @PathVariable Long id,
            @RequestParam(required = false) Integer year) {
        return Result.ok(userService.getUserTrainingYearCalendar(id, year));
    }

    /** 用户画像页：模板信息（点「模板总数」卡片弹出） */
    @GetMapping("/{id}/training-templates")
    public Result<List<UserTemplateInfoVO>> trainingTemplates(@PathVariable Long id) {
        return Result.ok(userService.getUserTrainingTemplates(id));
    }

    /** 用户画像页：动作信息（点「动作总数」卡片弹出） */
    @GetMapping("/{id}/training-actions")
    public Result<List<UserActionInfoVO>> trainingActions(@PathVariable Long id) {
        return Result.ok(userService.getUserTrainingActions(id));
    }

    /** 用户画像页：该用户分享的模板列表（分页） */
    @GetMapping("/{id}/share-templates")
    public Result<PageVO<ShareTemplateMiniVO>> shareTemplates(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "5") Integer size) {
        return Result.ok(userService.pageUserShareTemplates(id, page, size));
    }

    @PutMapping("/{id}/ban")
    @org.springframework.security.access.prepost.PreAuthorize("hasPermission('', 'user:status')")
    public Result<?> ban(@PathVariable Long id) {
        userService.ban(id);
        return Result.ok();
    }

    @PutMapping("/{id}/unban")
    @org.springframework.security.access.prepost.PreAuthorize("hasPermission('', 'user:status')")
    public Result<?> unban(@PathVariable Long id) {
        userService.unban(id);
        return Result.ok();
    }

    /**
     * 删除用户（逻辑删除，用于清理测试账号）。
     * 只允许超级管理员调用：删除是不可逆的运营动作，审核员不应具备。
     */
    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
    public Result<?> delete(@PathVariable Long id) {
        userService.deleteUser(id);
        return Result.ok();
    }

    @GetMapping("/today-new")
    public Result<Long> todayNew() {
        return Result.ok(userService.countTodayNew());
    }
}
