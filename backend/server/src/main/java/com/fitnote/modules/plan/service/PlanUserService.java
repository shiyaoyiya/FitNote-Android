package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;

import java.util.Map;

public interface PlanUserService {
    /** 提交分享单，返回 {id, shareCode, shareUrl}，状态 PENDING。 */
    Map<String, Object> share(SharePlanDTO dto, Long userId);

    PageVO<MyPlanVO> mine(Long userId, PlanPageQuery query);

    void update(Long id, UpdateSharePlanDTO dto, Long userId);

    void takeOffline(Long id, Long userId);

    void resubmit(Long id, Long userId);

    void collect(Long id, Long userId);

    void uncollect(Long id, Long userId);

    PageVO<PlanSummaryVO> collections(Long userId, PlanPageQuery query);
}
