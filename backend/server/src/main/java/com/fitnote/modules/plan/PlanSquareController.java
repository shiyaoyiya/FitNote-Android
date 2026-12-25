package com.fitnote.modules.plan;

import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.common.ResultCode;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.service.PlanSquareService;
import com.fitnote.modules.plan.vo.PlanDetailVO;
import com.fitnote.modules.plan.vo.PlanDownloadVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import com.fitnote.security.DualUserPrincipal;
import com.fitnote.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/plan")
@RequiredArgsConstructor
public class PlanSquareController {

    private final PlanSquareService planSquareService;

    @GetMapping("/square/page")
    public Result<PageVO<PlanSummaryVO>> page(@ModelAttribute PlanPageQuery query) {
        return Result.ok(planSquareService.page(query));
    }

    @GetMapping("/tag/list")
    public Result<List<PlanTagVO>> tagList() {
        return Result.ok(planSquareService.tagList());
    }

    @GetMapping("/share/{shareCode}")
    public Result<PlanDetailVO> detailByCode(@PathVariable String shareCode) {
        return Result.ok(planSquareService.detailByCode(shareCode));
    }

    @GetMapping("/square/{id}")
    public Result<PlanDetailVO> detail(@PathVariable Long id) {
        DualUserPrincipal principal = SecurityUtils.getCurrentUserNullable();
        Long currentUserId = null;
        boolean isAdmin = false;
        if (principal != null) {
            currentUserId = principal.getId();
            isAdmin = "ADMIN".equals(principal.getType());
        }
        return Result.ok(planSquareService.detail(id, currentUserId, isAdmin));
    }

    @RequestMapping(value = "/share/{shareCode}/download", method = {RequestMethod.GET, RequestMethod.POST})
    public Result<PlanDownloadVO> downloadByCode(@PathVariable String shareCode) {
        DualUserPrincipal principal = SecurityUtils.getCurrentUserNullable();
        if (principal == null || !"USER".equals(principal.getType())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录后再使用这份计划");
        }
        return Result.ok(planSquareService.downloadByCode(shareCode, principal.getId()));
    }

    @GetMapping("/square/{id}/download")
    public Result<PlanDownloadVO> downloadGet(@PathVariable Long id) {
        return doDownload(id);
    }

    @PostMapping("/square/{id}/download")
    public Result<PlanDownloadVO> downloadPost(@PathVariable Long id) {
        return doDownload(id);
    }

    private Result<PlanDownloadVO> doDownload(Long id) {
        DualUserPrincipal principal = SecurityUtils.getCurrentUserNullable();
        if (principal == null || !"USER".equals(principal.getType())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录后再下载");
        }
        return Result.ok(planSquareService.download(id, principal.getId()));
    }
}
