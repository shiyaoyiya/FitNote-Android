package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanAuditDTO;
import com.fitnote.modules.plan.dto.PlanOfflineDTO;
import com.fitnote.modules.plan.vo.AuditPlanVO;

public interface PlanAuditService {
    PageVO<AuditPlanVO> auditPage(Integer page, Integer size, Integer status);

    AuditPlanVO auditDetail(Long id);

    void audit(Long id, PlanAuditDTO dto, Long adminId);

    /** 管理员下架已上架（status=1）的计划：置为已下架（status=3）并通知作者。 */
    void offline(Long id, PlanOfflineDTO dto, Long adminId);
}
