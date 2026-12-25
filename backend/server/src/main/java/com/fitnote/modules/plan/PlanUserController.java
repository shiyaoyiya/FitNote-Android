package com.fitnote.modules.plan;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.service.PlanUserService;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/plan")
@RequiredArgsConstructor
public class PlanUserController {

    private final PlanUserService planUserService;

    @PostMapping("/share")
    public Result<Map<String, Object>> share(@Valid @RequestBody SharePlanDTO dto) {
        return Result.ok(planUserService.share(dto, SecurityUtils.getUserIdOrThrow()));
    }

    @GetMapping("/mine/page")
    public Result<PageVO<MyPlanVO>> mine(@ModelAttribute PlanPageQuery query) {
        return Result.ok(planUserService.mine(SecurityUtils.getUserIdOrThrow(), query));
    }

    @PutMapping("/share/{id}")
    public Result<?> update(@PathVariable Long id, @Valid @RequestBody UpdateSharePlanDTO dto) {
        planUserService.update(id, dto, SecurityUtils.getUserIdOrThrow());
        return Result.ok();
    }

    @PostMapping("/share/{id}/offline")
    public Result<?> takeOffline(@PathVariable Long id) {
        planUserService.takeOffline(id, SecurityUtils.getUserIdOrThrow());
        return Result.ok();
    }

    @PostMapping("/share/{id}/resubmit")
    public Result<?> resubmit(@PathVariable Long id) {
        planUserService.resubmit(id, SecurityUtils.getUserIdOrThrow());
        return Result.ok();
    }

    @PostMapping("/collect/{id}")
    public Result<?> collect(@PathVariable Long id) {
        planUserService.collect(id, SecurityUtils.getUserIdOrThrow());
        return Result.ok();
    }

    @DeleteMapping("/collect/{id}")
    public Result<?> uncollect(@PathVariable Long id) {
        planUserService.uncollect(id, SecurityUtils.getUserIdOrThrow());
        return Result.ok();
    }

    @GetMapping("/collect/page")
    public Result<PageVO<PlanSummaryVO>> collections(@ModelAttribute PlanPageQuery query) {
        return Result.ok(planUserService.collections(SecurityUtils.getUserIdOrThrow(), query));
    }
}
