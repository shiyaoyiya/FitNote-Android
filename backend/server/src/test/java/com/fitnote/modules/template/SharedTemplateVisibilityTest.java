package com.fitnote.modules.template;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.entity.TemplateTagRel;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.TemplateTagRelMapper;
import com.fitnote.mapper.UserTemplateCollectMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.template.service.SharedTemplateServiceImpl;
import com.fitnote.modules.template.service.TemplateCountService;
import com.fitnote.modules.template.service.TemplateLoadHelper;
import com.fitnote.modules.template.vo.TemplateDetailVO;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SharedTemplateVisibilityTest {

    @BeforeAll
    static void init() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "vis-template"),
                SharedTemplate.class);
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "vis-tag-rel"),
                TemplateTagRel.class);
    }

    private SharedTemplateServiceImpl service(SharedTemplateMapper mapper) {
        TemplateLoadHelper loadHelper = mock(TemplateLoadHelper.class);
        when(loadHelper.loadTags(any())).thenReturn(Map.of());
        when(loadHelper.resolveUserName(any())).thenReturn("alice");
        return new SharedTemplateServiceImpl(mapper, mock(UserTemplateCollectMapper.class), loadHelper,
                mock(TemplateCountService.class), mock(NotificationService.class));
    }

    private SharedTemplate row(int visibility, int status) {
        SharedTemplate t = new SharedTemplate();
        t.setId(40L);
        t.setUserId(7L);
        t.setName("推日");
        t.setVisibility(visibility);
        t.setStatus(status);
        t.setShareCode("CODE2345");
        t.setTemplateData("{\"actions\":[]}");
        return t;
    }

    @Test
    void detailByCodeServesPrivateShare() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        when(mapper.selectOne(any())).thenReturn(row(0, 0));

        TemplateDetailVO vo = service(mapper).detailByCode("CODE2345");
        assertEquals("{\"actions\":[]}", vo.getTemplateData());
        assertNotNull(vo);
    }

    @Test
    void detailByCodeRejectsPendingPublicShare() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        when(mapper.selectOne(any())).thenReturn(row(1, 0));

        BusinessException e = assertThrows(BusinessException.class, () -> service(mapper).detailByCode("CODE2345"));
        assertTrue(e.getMessage().contains("已失效"));
    }

    @Test
    void detailByCodeReportsHiddenOnReview() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        when(mapper.selectOne(any())).thenReturn(row(1, 4));

        BusinessException e = assertThrows(BusinessException.class, () -> service(mapper).detailByCode("CODE2345"));
        assertTrue(e.getMessage().contains("复核"));
    }

    @Test
    void downloadRejectsPrivateShareEvenIfApprovedStatus() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        SharedTemplate t = row(0, 1);
        when(mapper.selectById(40L)).thenReturn(t);
        TemplateCountService count = mock(TemplateCountService.class);
        SharedTemplateServiceImpl service = new SharedTemplateServiceImpl(mapper,
                mock(UserTemplateCollectMapper.class), Mockito.mock(TemplateLoadHelper.class), count,
                mock(NotificationService.class));

        assertThrows(BusinessException.class, () -> service.download(40L));
        verify(count, never()).incrDownload(any());
    }
}