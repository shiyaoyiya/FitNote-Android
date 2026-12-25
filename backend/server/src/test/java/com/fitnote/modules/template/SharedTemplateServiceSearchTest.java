package com.fitnote.modules.template;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.UserTemplateCollectMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.template.dto.SquarePageQuery;
import com.fitnote.modules.template.service.SharedTemplateServiceImpl;
import com.fitnote.modules.template.service.TemplateCountService;
import com.fitnote.modules.template.service.TemplateLoadHelper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SharedTemplateServiceSearchTest {

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    void keywordSearchMatchesNameActionsAndTagsUsingOnlyReadQueries() {
        SharedTemplateMapper mapper = mock(SharedTemplateMapper.class);
        TemplateCountService counts = mock(TemplateCountService.class);
        SharedTemplateServiceImpl service = new SharedTemplateServiceImpl(
                mapper,
                mock(UserTemplateCollectMapper.class),
                mock(TemplateLoadHelper.class),
                counts,
                mock(NotificationService.class)
        );
        when(mapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(invocation -> {
            Page<SharedTemplate> result = invocation.getArgument(0);
            result.setRecords(List.of());
            result.setTotal(0);
            return result;
        });
        SquarePageQuery query = new SquarePageQuery();
        query.setKeyword("卧推");
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "search-test"),
                SharedTemplate.class
        );

        service.page(query);

        ArgumentCaptor<LambdaQueryWrapper<SharedTemplate>> captor =
                ArgumentCaptor.forClass((Class) LambdaQueryWrapper.class);
        verify(mapper).selectPage(any(Page.class), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertTrue(sql.contains("name LIKE"));
        assertTrue(sql.contains("JSON_SEARCH(template_data"));
        assertTrue(sql.contains("$.actions[*]"));
        assertTrue(sql.contains("template_tag_rel"));
        assertTrue(captor.getValue().getParamNameValuePairs().values().stream()
                .anyMatch(value -> "%卧推%".equals(value)));
        verify(counts, never()).incrView(any());
    }
}
