package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.vo.PlanDetailVO;
import com.fitnote.modules.plan.vo.PlanDownloadVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;

import java.util.List;

public interface PlanSquareService {
    PageVO<PlanSummaryVO> page(PlanPageQuery query);

    PlanDetailVO detail(Long id, Long currentUserId, boolean isAdmin);

    /** 按分享码读取（私密链接或已上架公开链接均可用；失效 / 复核中返回明确错误）。 */
    PlanDetailVO detailByCode(String shareCode);

    PlanDownloadVO download(Long id, Long userId);

    /** 按分享码下载（登录后可用；私密链接待审核态或已上架态均可导入）。 */
    PlanDownloadVO downloadByCode(String shareCode, Long userId);

    List<PlanTagVO> tagList();
}
