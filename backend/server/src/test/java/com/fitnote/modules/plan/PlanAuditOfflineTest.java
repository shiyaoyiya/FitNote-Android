package com.fitnote.modules.plan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.SharedPlan;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.plan.dto.PlanOfflineDTO;
import com.fitnote.modules.plan.service.PlanAuditServiceImpl;
import com.fitnote.modules.plan.service.PlanLoadHelper;
import com.fitnote.modules.plan.service.PlanSnapshotValidator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanAuditOfflineTest {

    private final SharedPlanMapper planMapper = mock(SharedPlanMapper.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final PlanAuditServiceImpl service = new PlanAuditServiceImpl(
            planMapper,
            mock(PlanLoadHelper.class),
            mock(PlanSnapshotValidator.class),
            new ObjectMapper(),
            notifications
    );

    private SharedPlan plan(long id, int status) {
        SharedPlan p = new SharedPlan();
        p.setId(id);
        p.setUserId(20L);
        p.setName("力量进阶计划");
        p.setStatus(status);
        return p;
    }

    private PlanOfflineDTO reason(String text) {
        PlanOfflineDTO dto = new PlanOfflineDTO();
        dto.setRejectReason(text);
        return dto;
    }

    @Test
    void offlineMovesApprovedPlanToOfflineAndNotifiesAuthor() {
        when(planMapper.selectById(7L)).thenReturn(plan(7L, 1));

        service.offline(7L, reason("  动作描述与计划不符  "), 99L);

        ArgumentCaptor<SharedPlan> captor = ArgumentCaptor.forClass(SharedPlan.class);
        verify(planMapper).updateById(captor.capture());
        SharedPlan updated = captor.getValue();
        assertEquals(7L, updated.getId());
        assertEquals(3, updated.getStatus());
        assertEquals("动作描述与计划不符", updated.getRejectReason());
        assertEquals("[]", updated.getRejectDaysJson());
        assertEquals(99L, updated.getAuditAdminId());
        verify(notifications).notifyPlanOffline(20L, 7L, "力量进阶计划", "动作描述与计划不符");
    }

    @Test
    void offlineOnlyAppliesToApprovedPlans() {
        when(planMapper.selectById(8L)).thenReturn(plan(8L, 0));
        when(planMapper.selectById(9L)).thenReturn(plan(9L, 3));

        assertThrows(BusinessException.class, () -> service.offline(8L, reason("违规"), 1L));
        assertThrows(BusinessException.class, () -> service.offline(9L, reason("违规"), 1L));

        verify(planMapper, never()).updateById(any(SharedPlan.class));
        verify(notifications, never()).notifyPlanOffline(any(), any(), any(), any());
    }

    @Test
    void offlineRequiresNonBlankReason() {
        when(planMapper.selectById(10L)).thenReturn(plan(10L, 1));

        assertThrows(BusinessException.class, () -> service.offline(10L, reason("   "), 1L));
        assertThrows(BusinessException.class, () -> service.offline(10L, null, 1L));

        verify(planMapper, never()).updateById(any(SharedPlan.class));
    }
}