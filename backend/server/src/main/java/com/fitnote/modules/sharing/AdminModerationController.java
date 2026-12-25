package com.fitnote.modules.sharing;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.entity.ModerationTerm;
import com.fitnote.modules.sharing.dto.ModerationTermDTO;
import com.fitnote.modules.sharing.service.ModerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/moderation/term")
@RequiredArgsConstructor
public class AdminModerationController {

    private final ModerationService moderationService;

    @GetMapping("/page")
    public Result<PageVO<ModerationTerm>> page(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level) {
        return Result.ok(moderationService.pageTerms(page == null ? 1 : page,
                size == null ? 10 : size, keyword, level));
    }

    @PostMapping("/save")
    @PreAuthorize("hasPermission('', 'share:term')")
    public Result<ModerationTerm> save(@Valid @RequestBody ModerationTermDTO dto) {
        return Result.ok(moderationService.saveTerm(dto.getId(), dto.getWord(), dto.getLevel(),
                dto.getCategory(), dto.getEnabled()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasPermission('', 'share:term')")
    public Result<?> delete(@PathVariable Long id) {
        moderationService.deleteTerm(id);
        return Result.ok();
    }
}