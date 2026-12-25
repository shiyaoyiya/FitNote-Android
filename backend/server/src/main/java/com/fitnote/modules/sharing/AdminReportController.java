package com.fitnote.modules.sharing;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.modules.sharing.dto.ReportHandleDTO;
import com.fitnote.modules.sharing.service.ReportService;
import com.fitnote.modules.sharing.vo.ReportItemVO;
import com.fitnote.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/report")
@RequiredArgsConstructor
public class AdminReportController {

    private final ReportService reportService;

    @GetMapping("/page")
    public Result<PageVO<ReportItemVO>> page(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) String targetType) {
        return Result.ok(reportService.page(status, targetType,
                page == null ? 1 : page, size == null ? 10 : size));
    }

    @PutMapping("/handle")
    @PreAuthorize("hasPermission('', 'share:report')")
    public Result<?> handle(@Valid @RequestBody ReportHandleDTO dto) {
        reportService.handle(dto.getTargetType(), dto.getTargetId(), dto.getAction(),
                SecurityUtils.getAdminIdOrThrow());
        return Result.ok();
    }
}