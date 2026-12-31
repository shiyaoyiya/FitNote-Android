package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;

import java.util.Map;

public interface PlanUserService {
    /** 从本地计划发布到广场（新建记录并进入人工审核队列），返回 {id}。 */
    Map<String, Object> share(SharePlanDTO dto, Long userId);

    PageVO<MyPlanVO> mine(Long userId, PlanPageQuery query);

    void update(Long id, UpdateSharePlanDTO dto, Long userId);

    void takeOffline(Long id, Long userId);

    void resubmit(Long id, Long userId);

    void collect(Long id, Long userId);

    void uncollect(Long id, Long userId);

    PageVO<PlanSummaryVO> collections(Long userId, PlanPageQuery query);
}
