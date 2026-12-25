package com.fitnote.modules.plan;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedPlanCollect;
import com.fitnote.entity.SharedPlanTagRel;
import com.fitnote.mapper.SharedPlanCollectMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.mapper.SharedPlanTagRelMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.service.ModerationService;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.service.PlanCountService;
import com.fitnote.modules.plan.service.PlanLoadHelper;
import com.fitnote.modules.plan.service.PlanSnapshotValidator;
import com.fitnote.modules.plan.service.PlanUserServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanUserServiceManagementTest {

    @BeforeAll
    static void initializeTableMetadata() {
        before(SharedPlan.class, "plan-management-shared-plan");
        before(SharedPlanTagRel.class, "plan-management-tag-rel");
        before(SharedPlanCollect.class, "plan-management-collect");
    }

    private static void before(Class<?> type, String namespace) {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), namespace),
                type);
    }

    @Test
    void anotherAccountCannotEditOrTakeDownSomebodyElsesPlan() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        when(mapper.selectById(42L)).thenReturn(ownedPlan(42L, 7L, 1));
        PlanUserServiceImpl service = service(mapper, mock(SharedPlanTagRelMapper.class), mock(SharedPlanCollectMapper.class));

        UpdateSharePlanDTO update = new UpdateSharePlanDTO();
        update.setName("越权修改");
        update.setDescription("不应保存");
        update.setCoverColor("#112233");

        BusinessException edit = assertThrows(BusinessException.class,
                () -> service.update(42L, update, 99L));
        assertTrue(edit.getMessage().contains("无权"));
        BusinessException offline = assertThrows(BusinessException.class,
                () -> service.takeOffline(42L, 99L));
        assertTrue(offline.getMessage().contains("无权"));

        verify(mapper, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void ownerEditReturnsShareToPendingAndClearsRejectInfo() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        SharedPlanTagRelMapper tagMapper = mock(SharedPlanTagRelMapper.class);
        when(mapper.selectById(41L)).thenReturn(ownedPlan(41L, 7L, 2));
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.manual("转人工"));
        PlanUserServiceImpl service = service(mapper, tagMapper, moderation);

        UpdateSharePlanDTO update = new UpdateSharePlanDTO();
        update.setName("新版计划");
        update.setDescription("修正后的介绍");
        update.setCoverColor("#112233");
        update.setTagIds(List.of(2L, 3L, 2L));

        service.update(41L, update, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedPlan>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        String setSql = wrapper.getValue().getSqlSet();
        assertTrue(setSql.contains("status="));
        assertTrue(setSql.contains("reject_reason="));
        assertTrue(setSql.contains("reject_days_json="));
        assertTrue(setSql.contains("audit_time="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(0));
        verify(tagMapper).delete(any());
        ArgumentCaptor<SharedPlanTagRel> rels = ArgumentCaptor.forClass(SharedPlanTagRel.class);
        verify(tagMapper, times(2)).insert(rels.capture());
        assertEquals(List.of(2L, 3L), rels.getAllValues().stream().map(SharedPlanTagRel::getTagId).toList());
    }

    @Test
    void onlyPendingOrLivePlanCanBeTakenOffline() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        when(mapper.selectById(43L)).thenReturn(ownedPlan(43L, 7L, 2));
        PlanUserServiceImpl service = service(mapper, mock(SharedPlanTagRelMapper.class), mock(SharedPlanCollectMapper.class));
        BusinessException e = assertThrows(BusinessException.class, () -> service.takeOffline(43L, 7L));
        assertEquals(400, e.getCode().code);
        verify(mapper, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void offlinePlanCanBeResubmittedButLivePlanCannot() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        when(mapper.selectById(44L)).thenReturn(ownedPlan(44L, 7L, 3));
        PlanUserServiceImpl service = service(mapper, mock(SharedPlanTagRelMapper.class), mock(SharedPlanCollectMapper.class));

        service.resubmit(44L, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedPlan>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getSqlSet().contains("status="));
        assertTrue(wrapper.getValue().getSqlSet().contains("reject_reason="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(0));

        SharedPlanMapper liveMapper = mock(SharedPlanMapper.class);
        when(liveMapper.selectById(45L)).thenReturn(ownedPlan(45L, 7L, 1));
        PlanUserServiceImpl liveService = service(liveMapper, mock(SharedPlanTagRelMapper.class), mock(SharedPlanCollectMapper.class));
        assertThrows(BusinessException.class, () -> liveService.resubmit(45L, 7L));
    }

    @Test
    void repeatedCollectIsIdempotentAndDoesNotBumpCount() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        SharedPlanCollectMapper collectMapper = mock(SharedPlanCollectMapper.class);
        when(mapper.selectById(50L)).thenReturn(ownedPlan(50L, 7L, 1));
        when(collectMapper.selectCount(any())).thenReturn(1L);
        PlanCountService counts = mock(PlanCountService.class);
        PlanUserServiceImpl service = new PlanUserServiceImpl(
                mapper, mock(SharedPlanTagRelMapper.class), collectMapper,
                mock(PlanLoadHelper.class), counts,
                new PlanSnapshotValidator(new ObjectMapper()), new ObjectMapper(),
                passModeration(), mock(SysUserMapper.class));

        service.collect(50L, 7L);

        verify(collectMapper, never()).insert(any(SharedPlanCollect.class));
        verify(counts, never()).incrCollect(any());
    }

    @Test
    void uncollectDecrementsOnlyWhenRowRemoved() {
        SharedPlanCollectMapper collectMapper = mock(SharedPlanCollectMapper.class);
        when(collectMapper.delete(any())).thenReturn(1);
        PlanCountService counts = mock(PlanCountService.class);
        PlanUserServiceImpl service = new PlanUserServiceImpl(
                mock(SharedPlanMapper.class), mock(SharedPlanTagRelMapper.class), collectMapper,
                mock(PlanLoadHelper.class), counts,
                new PlanSnapshotValidator(new ObjectMapper()), new ObjectMapper(),
                passModeration(), mock(SysUserMapper.class));

        service.uncollect(51L, 7L);
        verify(counts).decrCollect(51L);

        when(collectMapper.delete(any())).thenReturn(0);
        service.uncollect(52L, 7L);
        verify(counts, never()).decrCollect(52L);
    }

    private PlanUserServiceImpl service(SharedPlanMapper mapper, SharedPlanTagRelMapper tagMapper, SharedPlanCollectMapper collectMapper) {
        return new PlanUserServiceImpl(
                mapper, tagMapper, collectMapper,
                mock(PlanLoadHelper.class), mock(PlanCountService.class),
                new PlanSnapshotValidator(new ObjectMapper()), new ObjectMapper(),
                passModeration(), mock(SysUserMapper.class));
    }

    private PlanUserServiceImpl service(SharedPlanMapper mapper, SharedPlanTagRelMapper tagMapper, ModerationService moderation) {
        return new PlanUserServiceImpl(
                mapper, tagMapper, mock(SharedPlanCollectMapper.class),
                mock(PlanLoadHelper.class), mock(PlanCountService.class),
                new PlanSnapshotValidator(new ObjectMapper()), new ObjectMapper(),
                moderation, mock(SysUserMapper.class));
    }

    private static ModerationService passModeration() {
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.pass());
        return moderation;
    }

    private SharedPlan ownedPlan(long id, long owner, int status) {
        SharedPlan plan = new SharedPlan();
        plan.setId(id);
        plan.setUserId(owner);
        plan.setName("原分享计划");
        plan.setStatus(status);
        return plan;
    }
}
