package com.fitnote.modules.template;

import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.common.ResultCode;
import com.fitnote.modules.sharing.dto.ReportSubmitDTO;
import com.fitnote.modules.sharing.service.ReportService;
import com.fitnote.modules.template.dto.PrivateShareTemplateDTO;
import com.fitnote.modules.template.dto.ShareTemplateDTO;
import com.fitnote.modules.template.dto.SquarePageQuery;
import com.fitnote.modules.template.dto.UpdateShareTemplateDTO;
import com.fitnote.modules.template.service.UserTemplateService;
import com.fitnote.modules.template.vo.MyTemplateVO;
import com.fitnote.modules.template.vo.SquareTemplateVO;
import com.fitnote.security.DualUserPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/api/template")
@RequiredArgsConstructor
public class UserTemplateController {

    private final UserTemplateService userTemplateService;
    private final ReportService reportService;

    @PostMapping("/share")
    public Result<Long> share(@Valid @RequestBody ShareTemplateDTO dto) {
        return Result.ok(userTemplateService.share(dto, currentUser().getId()));
    }

    @PostMapping("/share/private")
    public Result<Map<String, Object>> sharePrivate(@Valid @RequestBody PrivateShareTemplateDTO dto) {
        return Result.ok(userTemplateService.sharePrivate(dto, currentUser().getId()));
    }

    @PostMapping("/share/{id}/publish")
    public Result<Map<String, Object>> publish(@PathVariable Long id, @Valid @RequestBody UpdateShareTemplateDTO dto) {
        return Result.ok(userTemplateService.publish(id, dto, currentUser().getId()));
    }

    @PostMapping("/share/{id}/unpublish")
    public Result<?> unpublish(@PathVariable Long id) {
        userTemplateService.unpublish(id, currentUser().getId());
        return Result.ok();
    }

    @PostMapping("/share/{id}/revoke")
    public Result<?> revoke(@PathVariable Long id) {
        userTemplateService.revoke(id, currentUser().getId());
        return Result.ok();
    }

    @PostMapping("/share/{id}/regen-link")
    public Result<Map<String, Object>> regenerateLink(@PathVariable Long id) {
        return Result.ok(userTemplateService.regenerateLink(id, currentUser().getId()));
    }

    @PostMapping("/report")
    public Result<?> report(@Valid @RequestBody ReportSubmitDTO dto) {
        reportService.submit("template", dto.getTargetId(), dto.getReason(), dto.getDetail(), currentUser().getId());
        return Result.ok();
    }

    @PutMapping("/share/{id}")
    public Result<?> update(
            @PathVariable Long id,
            @Valid @RequestBody UpdateShareTemplateDTO dto
    ) {
        userTemplateService.update(id, dto, currentUser().getId());
        return Result.ok();
    }

    @PutMapping("/share/{id}/offline")
    public Result<?> takeOffline(@PathVariable Long id) {
        userTemplateService.takeOffline(id, currentUser().getId());
        return Result.ok();
    }

    @PutMapping("/share/{id}/resubmit")
    public Result<?> resubmit(@PathVariable Long id) {
        userTemplateService.resubmit(id, currentUser().getId());
        return Result.ok();
    }

    @PostMapping("/collect/{id}")
    public Result<?> collect(@PathVariable Long id) {
        userTemplateService.collect(id, currentUser().getId());
        return Result.ok();
    }

    @DeleteMapping("/collect/{id}")
    public Result<?> uncollect(@PathVariable Long id) {
        userTemplateService.uncollect(id, currentUser().getId());
        return Result.ok();
    }

    @GetMapping("/mine/page")
    public Result<PageVO<MyTemplateVO>> mine(@ModelAttribute SquarePageQuery query) {
        return Result.ok(userTemplateService.mine(currentUser().getId(), query));
    }

    /**
     * Authoritative, paginated favorites for the signed-in account. This additive endpoint
     * lets native clients restore favorites after a reinstall or on another device.
     */
    @GetMapping("/collect/page")
    public Result<PageVO<SquareTemplateVO>> collections(@ModelAttribute SquarePageQuery query) {
        return Result.ok(userTemplateService.collections(currentUser().getId(), query));
    }

    private DualUserPrincipal currentUser() {
        Object p = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        if (!(p instanceof DualUserPrincipal)) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return (DualUserPrincipal) p;
    }
}
