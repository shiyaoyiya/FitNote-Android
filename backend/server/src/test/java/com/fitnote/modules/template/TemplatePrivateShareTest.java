package com.fitnote.modules.template;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.entity.TemplateTagRel;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.mapper.TemplateTagRelMapper;
import com.fitnote.mapper.UserTemplateCollectMapper;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.service.ModerationService;
import com.fitnote.modules.template.dto.PrivateShareTemplateDTO;
import com.fitnote.modules.template.dto.UpdateShareTemplateDTO;
import com.fitnote.modules.template.service.TemplateCountService;
import com.fitnote.modules.template.service.TemplateLoadHelper;
import com.fitnote.modules.template.service.UserTemplateServiceImpl;
import com.fitnote.modules.template.vo.TemplateDetailVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TemplatePrivateShareTest {

    @BeforeAll
    static void init() {
        before(SharedTemplate.class, "private-share-template");
        before(TemplateTagRel.class, "private-share-tag-rel");
    }

    private static void before(Class<?> type, String namespace) {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), namespace), type);
    }

    private UserTemplateServiceImpl service(SharedTemplateMapper mapper, ModerationService moderation) {
        TemplateLoadHelper loadHelper = mock(TemplateLoadHelper.class);
        when(loadHelper.loadTags(any())).thenReturn(Map.of());
        when(loadHelper.resolveUserName(any())).thenReturn("alice");
        UserTemplateServiceImpl service = new UserTemplateServiceImpl(
                mapper, mock(TemplateTagRelMapper.class), mock(UserTemplateCollectMapper.class),
                loadHelper, mock(TemplateCountService.class),
                moderation, mock(SysUserMapper.class));
        ReflectionTestUtils.setField(service, "shareBaseUrl", "http://test");
        return service;
    }

    private PrivateShareTemplateDTO privateDto() {
        PrivateShareTemplateDTO dto = new PrivateShareTemplateDTO();
        dto.setName("推日");
        dto.setActionCount(4);
        dto.setTotalSets(14);
        dto.setTemplateData("{\"actions\":[{\"name\":\"杠铃卧推\"}]}");
        return dto;
    }

    private SharedTemplate existing(long id, int visibility, int status) {
        SharedTemplate t = new SharedTemplate();
        t.setId(id);
        t.setUserId(7L);
        t.setName("推日");
        t.setDescription("旧描述");
        t.setCoverColor("#378BFF");
        t.setStatus(status);
        t.setVisibility(visibility);
        t.setTemplateData("{\"actions\":[{\"name\":\"杠铃卧推\"}]}");
        return t;
    }

    @Test
    void privateShareCreatesPrivateRecordWithUsableCodeImmediately() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.pass());
        when(mapper.selectCount(any())).thenReturn(0L);
        when(mapper.insert(any(SharedTemplate.class))).thenAnswer(inv -> {
            SharedTemplate t = inv.getArgument(0);
            t.setId(88L);
            return 1;
        });

        Map<String, Object> result = service(mapper, moderation).sharePrivate(privateDto(), 7L);

        ArgumentCaptor<SharedTemplate> captor = ArgumentCaptor.forClass(SharedTemplate.class);
        verify(mapper).insert(captor.capture());
        SharedTemplate saved = captor.getValue();
        assertEquals(0, saved.getVisibility());
        assertEquals(0, saved.getStatus());
        assertNotNull(saved.getShareCode());
        assertTrue(saved.getShareUrl().startsWith("http://test/share/template/"));
        assertEquals(88L, result.get("id"));
        assertEquals(saved.getShareCode(), result.get("shareCode"));
    }

    @Test
    void privateShareBlockedByModerationIsRejectedBeforeInsert() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        ModerationService moderation = mock(ModerationService.class);
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.block("「描述」包含手机号"));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service(mapper, moderation).sharePrivate(privateDto(), 7L));
        assertTrue(e.getMessage().contains("手机号"));
        verify(mapper, never()).insert(any(SharedTemplate.class));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void publishPassingModerationGoesLiveImmediately() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        ModerationService moderation = mock(ModerationService.class);
        when(mapper.selectById(31L)).thenReturn(existing(31L, 0, 0));
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.pass());
        UpdateShareTemplateDTO dto = new UpdateShareTemplateDTO();
        dto.setName("推日");
        dto.setDescription("新手友好");
        dto.setCoverColor("#378BFF");

        Map<String, Object> result = service(mapper, moderation).publish(31L, dto, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getSqlSet().contains("visibility="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().containsAll(List.of(1, 1)));
        assertEquals(1, result.get("status"));
        assertEquals("PASS", result.get("moderation"));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void publishFlaggedByModerationStaysPendingButStillPubliclyRequested() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        ModerationService moderation = mock(ModerationService.class);
        when(mapper.selectById(32L)).thenReturn(existing(32L, 0, 0));
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.manual("包含疑似营销词"));
        UpdateShareTemplateDTO dto = new UpdateShareTemplateDTO();
        dto.setName("推日");
        dto.setDescription("私教推荐");
        dto.setCoverColor("#378BFF");

        Map<String, Object> result = service(mapper, moderation).publish(32L, dto, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().containsAll(List.of(1, 0)));
        assertEquals(0, result.get("status"));
        assertEquals("MANUAL", result.get("moderation"));
    }

    @Test
    void publishBlockedByModerationThrowsWithoutUpdate() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        ModerationService moderation = mock(ModerationService.class);
        when(mapper.selectById(33L)).thenReturn(existing(33L, 0, 0));
        when(moderation.evaluate(any())).thenReturn(ModerationDecision.block("「描述」包含外链"));
        UpdateShareTemplateDTO dto = new UpdateShareTemplateDTO();
        dto.setName("推日");
        dto.setDescription("https://spam.example");
        dto.setCoverColor("#378BFF");

        assertThrows(BusinessException.class, () -> service(mapper, moderation).publish(33L, dto, 7L));
        verify(mapper, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void revokeClearsShareCodeAndUrl() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        SharedTemplate t = existing(34L, 0, 0);
        t.setShareCode("ABCD2345");
        when(mapper.selectById(34L)).thenReturn(t);

        service(mapper, mock(ModerationService.class)).revoke(34L, 7L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(mapper).update(isNull(), wrapper.capture());
        String sql = wrapper.getValue().getSqlSet();
        assertTrue(sql.contains("share_code="));
        assertTrue(sql.contains("share_url="));
    }

    }