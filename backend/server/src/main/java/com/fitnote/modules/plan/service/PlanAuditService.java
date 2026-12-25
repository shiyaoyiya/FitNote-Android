package com.fitnote.modules.plan.service;

import com.fitnote.common.PageVO;
import com.fitnote.modules.plan.dto.PlanAuditDTO;
import com.fitnote.modules.plan.vo.AuditPlanVO;

public interface PlanAuditService {
    PageVO<AuditPlanVO> auditPage(Integer page, Integer size, Integer status);

    AuditPlanVO auditDetail(Long id);

    void audit(Long id, PlanAuditDTO dto, Long adminId);
}
