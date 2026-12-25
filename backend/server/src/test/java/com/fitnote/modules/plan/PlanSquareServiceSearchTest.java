package com.fitnote.modules.plan;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.entity.SharedPlan;
import com.fitnote.mapper.SharedPlanCollectMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.service.PlanCountService;
import com.fitnote.modules.plan.service.PlanLoadHelper;
import com.fitnote.modules.plan.service.PlanSnapshotValidator;
import com.fitnote.modules.plan.service.PlanSquareServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlanSquareServiceSearchTest {

    @BeforeAll
    static void init() {
        TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "plan-search-test"),
                SharedPlan.class);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void keywordMatchesNameDescriptionTemplateNameActionNameAndTag() {
        SharedPlanMapper mapper = mock(SharedPlanMapper.class);
        when(mapper.selectPage(any(Page.class), any(Wrapper.class))).thenAnswer(invocation -> {
            Page<SharedPlan> result = invocation.getArgument(0);
            result.setRecords(List.of());
            result.setTotal(0);
            return result;
        });

        PlanSquareServiceImpl service = new PlanSquareServiceImpl(
                mapper, mock(SharedPlanCollectMapper.class), mock(PlanLoadHelper.class),
                mock(PlanCountService.class), new PlanSnapshotValidator(new ObjectMapper()));

        PlanPageQuery query = new PlanPageQuery();
        query.setKeyword("卧推");
        service.page(query);

        ArgumentCaptor<LambdaQueryWrapper<SharedPlan>> captor =
                ArgumentCaptor.forClass((Class) LambdaQueryWrapper.class);
        verify(mapper).selectPage(any(Page.class), captor.capture());
        String sql = captor.getValue().getSqlSegment();
        assertTrue(sql.contains("status = "));
        assertTrue(captor.getValue().getParamNameValuePairs().values().stream().anyMatch(v -> Integer.valueOf(1).equals(v)));
        assertTrue(sql.contains("name LIKE"));
        assertTrue(sql.contains("description LIKE"));
        assertTrue(sql.contains("JSON_SEARCH(plan_data"));
        assertTrue(sql.contains("$.days[*].templateName"));
        assertTrue(sql.contains("$.days[*].actions[*].name"));
        assertTrue(sql.contains("shared_plan_tag_rel"));
        assertTrue(captor.getValue().getParamNameValuePairs().values().stream()
                .anyMatch(value -> "%卧推%".equals(value)));
    }
}
