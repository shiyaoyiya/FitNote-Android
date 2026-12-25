package com.fitnote.modules.sharing;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fitnote.common.BusinessException;
import com.fitnote.entity.ShareReport;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.mapper.ShareReportMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.sharing.service.ReportServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportServiceTest {

    @BeforeAll
    static void init() {
        before(ShareReport.class, "report-test");
        before(SharedTemplate.class, "report-test-template");
        before(SharedPlan.class, "report-test-plan");
    }

    private static void before(Class<?> type, String namespace) {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), namespace), type);
    }

    private SharedTemplate publicTemplate(long id, long owner) {
        SharedTemplate t = new SharedTemplate();
        t.setId(id);
        t.setUserId(owner);
        t.setName("推日");
        t.setStatus(1);
        t.setVisibility(1);
        return t;
    }

    private ShareReport report(long reporter, LocalDateTime time) {
        ShareReport r = new ShareReport();
        r.setTargetType("template");
        r.setTargetId(10L);
        r.setReporterUserId(reporter);
        r.setReason(1);
        r.setStatus(0);
        r.setCreateTime(time);
        return r;
    }

    private ReportServiceImpl service(ShareReportMapper reportMapper, SharedTemplateMapper templateMapper,
                                      NotificationService notification) {
        return new ReportServiceImpl(reportMapper, templateMapper, mock(SharedPlanMapper.class),
                mock(SysUserMapper.class), notification);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void twoDistinctReportersWithin24hAutoHideApprovedContent() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        NotificationService notification = mock(NotificationService.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));
        when(reportMapper.selectCount(any())).thenReturn(0L);
        when(reportMapper.selectList(any())).thenReturn(List.of(
                report(100L, LocalDateTime.now().minusHours(2)),
                report(101L, LocalDateTime.now().minusHours(1))));

        service(reportMapper, templateMapper, notification).submit("template", 10L, 1, "广告", 200L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(templateMapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getSqlSet().contains("status="));
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(4));
        verify(notification).notifyShareReportedHidden(7L, 10L, "推日", "template");
    }

    @Test
    void singleReportDoesNotHide() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));
        when(reportMapper.selectCount(any())).thenReturn(0L);
        when(reportMapper.selectList(any())).thenReturn(List.of(report(100L, LocalDateTime.now().minusHours(1))));

        service(reportMapper, templateMapper, mock(NotificationService.class)).submit("template", 10L, 2, null, 200L);

        verify(templateMapper, never()).update(any(), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void reporterWithThreeUnfairReportsNoLongerTriggersAutoHide() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));
        when(reportMapper.selectCount(any())).thenAnswer(inv -> {
            Wrapper w = inv.getArgument(0);
            if (w instanceof LambdaQueryWrapper lw && lw.getSqlSegment().contains("status")) {
                return 3L;
            }
            return 0L;
        });
        when(reportMapper.selectList(any())).thenReturn(List.of(
                report(100L, LocalDateTime.now().minusHours(2)),
                report(101L, LocalDateTime.now().minusHours(1))));

        service(reportMapper, templateMapper, mock(NotificationService.class)).submit("template", 10L, 1, null, 200L);

        verify(templateMapper, never()).update(any(), any());
    }

    @Test
    void cannotReportOwnShare() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));

        BusinessException e = assertThrows(BusinessException.class,
                () -> service(reportMapper, templateMapper, mock(NotificationService.class))
                        .submit("template", 10L, 1, null, 7L));
        assertTrue(e.getMessage().contains("不能举报自己"));
        verify(reportMapper, never()).insert(any(ShareReport.class));
    }

    @Test
    void duplicateReportIsRejected() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));
        when(reportMapper.selectCount(any())).thenReturn(1L);

        BusinessException e = assertThrows(BusinessException.class,
                () -> service(reportMapper, templateMapper, mock(NotificationService.class))
                        .submit("template", 10L, 1, null, 200L));
        assertTrue(e.getMessage().contains("已举报过"));
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void confirmViolationOfflinesContentAndNotifiesAuthor() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        NotificationService notification = mock(NotificationService.class);
        when(templateMapper.selectById(10L)).thenReturn(publicTemplate(10L, 7L));

        service(reportMapper, templateMapper, notification).handle("template", 10L, 1, 99L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(templateMapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(3));
        verify(notification).notifyTemplateOffline(eq(7L), eq(10L), eq("推日"), any());
        verify(reportMapper).update(any(ShareReport.class), any());
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void notViolationRestoresHiddenPublicContentAndRecordsUnfairReports() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        NotificationService notification = mock(NotificationService.class);
        SharedTemplate hidden = publicTemplate(10L, 7L);
        hidden.setStatus(4);
        when(templateMapper.selectById(10L)).thenReturn(hidden);

        service(reportMapper, templateMapper, notification).handle("template", 10L, 2, 99L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(templateMapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(1));
        verify(notification).notifyShareRestored(7L, 10L, "推日", "template");
        ArgumentCaptor<ShareReport> update = ArgumentCaptor.forClass(ShareReport.class);
        verify(reportMapper).update(update.capture(), any());
        assertTrue(update.getValue().getStatus() == 2);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void notViolationRestoresHiddenPrivateShareBackToPrivatePending() {
        ShareReportMapper reportMapper = mock(ShareReportMapper.class);
        SharedTemplateMapper templateMapper = mock(SharedTemplateMapper.class);
        SharedTemplate hidden = publicTemplate(10L, 7L);
        hidden.setVisibility(0);
        hidden.setStatus(4);
        when(templateMapper.selectById(10L)).thenReturn(hidden);

        service(reportMapper, templateMapper, mock(NotificationService.class)).handle("template", 10L, 2, 99L);

        ArgumentCaptor<LambdaUpdateWrapper<SharedTemplate>> wrapper =
                ArgumentCaptor.forClass((Class) LambdaUpdateWrapper.class);
        verify(templateMapper).update(isNull(), wrapper.capture());
        assertTrue(wrapper.getValue().getParamNameValuePairs().values().contains(0));
    }
}