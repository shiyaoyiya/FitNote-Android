package com.fitnote.modules.template;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.entity.TemplateTagRel;
import com.fitnote.entity.UserTemplateCollect;
import com.fitnote.common.PageVO;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.TemplateTagRelMapper;
import com.fitnote.mapper.UserTemplateCollectMapper;
import com.fitnote.modules.template.dto.UpdateShareTemplateDTO;
import com.fitnote.modules.template.dto.SquarePageQuery;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.service.ModerationService;
import com.fitnote.modules.template.service.TemplateCountService;
import com.fitnote.modules.template.service.TemplateLoadHelper;
import com.fitnote.modules.template.service.UserTemplateServiceImpl;
import com.fitnote.modules.template.vo.SquareTemplateVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserTemplateManagementTest {
    @BeforeAll
    static void initializeTableMetadata() {
        before(SharedTemplate.class, "management-shared-template");
        before(TemplateTagRel.class, "management-template-tag-rel");
        before(UserTemplateCollect.class, "management-user-template-collect");
    }

    private static void before(Class<?> type, String namespace) {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), namespace),
                type
        );
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void ownerEditReplacesTagsAndReturnsTheShareToPendingReview() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        TemplateTagRelMapper tagMapper = mock(TemplateTagRelMapper.class);
        SharedTemplate existing = ownedShare(41L, 7L, 1);
        when(mapper.selectById(41L)).thenReturn(existing);
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.manual("转人工"));
        UserTemplateServiceImpl service = service(mapper, tagMapper, moderation);
        UpdateShareTemplateDTO update = new UpdateShareTemplateDTO();
        update.setName("新版上肢推");
        update.setDescription("修正后的介绍");
        update.setCoverColor("#112233");
        update.setTagIds(List.of(2L, 3L, 2L));

        service.update(41L, update, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        String setSql = wrapper.getValue().getSqlSet();
        assertTrue(setSql.contains("name="));
        assertTrue(setSql.contains("description="));
        assertTrue(setSql.contains("cover_color="));
        assertTrue(setSql.contains("status="));
        assertTrue(setSql.contains("reject_reason="));
        assertTrue(setSql.contains("audit_admin_id="));
        assertTrue(setSql.contains("audit_time="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values()
                .containsAll(List.of("新版上肢推", "修正后的介绍", "#112233", 0)));
        verify(tagMapper).delete(any());
        ArgumentCaptor<TemplateTagRel> relations = ArgumentCaptor.forClass(TemplateTagRel.class);
        verify(tagMapper, times(2)).insert(relations.capture());
        assertEquals(List.of(2L, 3L), relations.getAllValues().stream()
                .map(TemplateTagRel::getTagId)
                .toList());
        assertTrue(relations.getAllValues().stream()
                .allMatch(relation -> Long.valueOf(41L).equals(relation.getTemplateId())));
    }

    @Test
    void anotherAccountCannotEditOrTakeDownSomebodyElsesShare() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        TemplateTagRelMapper tagMapper = mock(TemplateTagRelMapper.class);
        when(mapper.selectById(42L)).thenReturn(ownedShare(42L, 7L, 1));
        UserTemplateServiceImpl service = service(mapper, tagMapper);
        UpdateShareTemplateDTO update = new UpdateShareTemplateDTO();
        update.setName("越权修改");
        update.setDescription("不应保存");
        update.setCoverColor("#112233");

        BusinessException edit = assertThrows(
                BusinessException.class,
                () -> service.update(42L, update, 99L)
        );
        assertTrue(edit.getMessage().contains("无权"));
        BusinessException offline = assertThrows(
                BusinessException.class,
                () -> service.takeOffline(42L, 99L)
        );
        assertTrue(offline.getMessage().contains("无权"));

        verify(mapper, never()).update(any(), any());
        verify(tagMapper, never()).delete(any());
        verify(tagMapper, never()).insert(any(TemplateTagRel.class));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void ownerCanWithdrawAnActiveShareWithoutDeletingIt() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        when(mapper.selectById(43L)).thenReturn(ownedShare(43L, 7L, 1));
        UserTemplateServiceImpl service = service(mapper, mock(TemplateTagRelMapper.class));

        service.takeOffline(43L, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getSqlSet().contains("status="));
        assertTrue(wrapper.getValue().getSqlSet().contains("reject_reason="));
        assertTrue(wrapper.getValue().getSqlSet().contains("audit_time="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(3));
        verify(mapper, never()).deleteById(any(Long.class));
        verify(mapper, never()).delete(any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void voluntarilyOfflineShareCanBeResubmittedButLiveShareCannot() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        SharedTemplate offline = ownedShare(44L, 7L, 3);
        when(mapper.selectById(44L)).thenReturn(offline);
        UserTemplateServiceImpl service = service(mapper, mock(TemplateTagRelMapper.class));

        service.resubmit(44L, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        String sql = wrapper.getValue().getSqlSet();
        assertTrue(sql.contains("status="));
        assertTrue(sql.contains("audit_admin_id="));
        assertTrue(sql.contains("audit_time="));
        assertTrue(sql.contains("reject_reason="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(0));
        assertFalse(wrapper.getValue().getSqlSet().contains("WHERE"));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void collectionsAreAnAuthoritativePaginatedQueryForTheCurrentUser() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        UserTemplateCollectMapper collectMapper = mock(UserTemplateCollectMapper.class);
        TemplateLoadHelper loadHelper = mock(TemplateLoadHelper.class);
        SharedTemplate live = ownedShare(45L, 7L, 1);
        live.setName("收藏模板");
        UserTemplateCollect collect = new UserTemplateCollect();
        collect.setId(1L);
        collect.setUserId(7L);
        collect.setTemplateId(45L);
        when(collectMapper.selectPage(any(), any())).thenAnswer(invocation -> {
            var page = invocation.getArgument(0, com.baomidou.mybatisplus.extension.plugins.pagination.Page.class);
            page.setTotal(23);
            page.setRecords(List.of(collect));
            return page;
        });
        when(mapper.selectBatchIds(any())).thenReturn(List.of(live));
        when(loadHelper.loadTags(any())).thenReturn(Map.of());
        when(loadHelper.loadUserNames(any())).thenReturn(Map.of(7L, "alice"));
        UserTemplateServiceImpl service = new UserTemplateServiceImpl(
                mapper, mock(TemplateTagRelMapper.class), collectMapper, loadHelper,
                mock(TemplateCountService.class), mock(ModerationService.class), mock(SysUserMapper.class)
        );
        SquarePageQuery query = new SquarePageQuery();
        query.setPage(2);
        query.setSize(100);

        PageVO<SquareTemplateVO> result = service.collections(7L, query);

        assertEquals(23L, result.getTotal());
        assertEquals(1, result.getRecords().size());
        verify(collectMapper).selectPage(any(), any());
        verify(loadHelper).fillSquareBase(any(), org.mockito.ArgumentMatchers.eq(live), any(), org.mockito.ArgumentMatchers.eq("alice"));
    }

    private UserTemplateServiceImpl service(SharedTemplateMapper mapper, TemplateTagRelMapper tagMapper) {
        return service(mapper, tagMapper, defaultModeration());
    }

    private UserTemplateServiceImpl service(
            SharedTemplateMapper mapper,
            TemplateTagRelMapper tagMapper,
            ModerationService moderation
    ) {
        return new UserTemplateServiceImpl(
                mapper,
                tagMapper,
                mock(UserTemplateCollectMapper.class),
                mock(TemplateLoadHelper.class),
                mock(TemplateCountService.class),
                moderation,
                mock(SysUserMapper.class)
        );
    }

    private ModerationService defaultModeration() {
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.pass());
        return moderation;
    }

    private SharedTemplate ownedShare(long id, long owner, int status) {
        SharedTemplate template = new SharedTemplate();
        template.setId(id);
        template.setUserId(owner);
        template.setName("原分享");
        template.setStatus(status);
        return template;
    }
}
