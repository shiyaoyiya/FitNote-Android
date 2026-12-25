package com.fitnote.modules.plan;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.modules.plan.dto.PlanAuditDTO;
import com.fitnote.modules.plan.dto.PlanOfflineDTO;
import com.fitnote.modules.plan.service.PlanAuditService;
import com.fitnote.modules.plan.vo.AuditPlanVO;
import com.fitnote.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/admin/plan")
@RequiredArgsConstructor
public class AdminPlanController {

    private final PlanAuditService planAuditService;

    @GetMapping("/audit/page")
    public Result<PageVO<AuditPlanVO>> auditPage(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Integer status) {
        return Result.ok(planAuditService.auditPage(page, size, status));
    }

    @GetMapping("/audit/{id}")
    public Result<AuditPlanVO> auditDetail(@PathVariable Long id) {
        return Result.ok(planAuditService.auditDetail(id));
    }

    @PutMapping("/audit/{id}")
    @PreAuthorize("hasPermission('', 'plan:audit')")
    public Result<?> audit(@PathVariable Long id, @Valid @RequestBody PlanAuditDTO dto) {
        planAuditService.audit(id, dto, SecurityUtils.getAdminIdOrThrow());
        return Result.ok();
    }

    /** 下架已通过的计划（status 1 → 3），下架原因必填并通知作者。 */
    @PutMapping("/audit/{id}/offline")
    @PreAuthorize("hasPermission('', 'plan:audit')")
    public Result<?> offline(@PathVariable Long id, @Valid @RequestBody PlanOfflineDTO dto) {
        planAuditService.offline(id, dto, SecurityUtils.getAdminIdOrThrow());
        return Result.ok();
    }
}
