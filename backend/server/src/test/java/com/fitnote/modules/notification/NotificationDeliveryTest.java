package com.fitnote.modules.notification;

import com.fitnote.common.PageVO;
import com.fitnote.entity.FeedbackIssue;
import com.fitnote.mapper.FeedbackIssueMapper;
import com.fitnote.mapper.SysAdminMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.backup.BackupController;
import com.fitnote.modules.backup.BackupService;
import com.fitnote.modules.backup.vo.BackupListVO;
import com.fitnote.modules.feedback.FeedbackServiceImpl;
import com.fitnote.modules.feedback.dto.HandleFeedbackDTO;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationDeliveryTest {
    @Test
    void feedbackReplyNotifiesTheOwnerWithAStableFeedbackTarget() {
        FeedbackIssueMapper feedbackMapper = mock(FeedbackIssueMapper.class);
        NotificationService notifications = mock(NotificationService.class);
        FeedbackIssue issue = new FeedbackIssue();
        issue.setId(55L);
        issue.setUserId(7L);
        issue.setTitle("训练记录同步");
        issue.setStatus(0);
        when(feedbackMapper.selectById(55L)).thenReturn(issue);
        FeedbackServiceImpl service = new FeedbackServiceImpl(
                feedbackMapper,
                mock(SysUserMapper.class),
                mock(SysAdminMapper.class),
                notifications
        );
        HandleFeedbackDTO command = new HandleFeedbackDTO();
        command.setToStatus(2);
        command.setReply("已经修复，请更新后重试");

        service.handle(55L, command, 9L);

        verify(feedbackMapper).updateById(issue);
        verify(notifications).notifyFeedbackHandled(
                7L,
                55L,
                "训练记录同步",
                2,
                "已经修复，请更新后重试"
        );
    }

    @Test
    void administratorBackupDownloadNotifiesOnlyTheOwnerWithTheRecordIdentity() {
        BackupService backups = mock(BackupService.class);
        NotificationService notifications = mock(NotificationService.class);
        BackupListVO backup = new BackupListVO();
        backup.setId(91L);
        backup.setUserId(7L);
        backup.setFileName("fitnote_backup.json");
        when(backups.downloadBackupAsResponse(91L))
                .thenReturn(ResponseEntity.ok(new ByteArrayResource("{}".getBytes())));
        when(backups.detail(91L)).thenReturn(backup);
        BackupController controller = new BackupController(backups, notifications);

        ResponseEntity<?> response = controller.download(91L);

        assertTrue(response.getStatusCode().is2xxSuccessful());
        verify(notifications).notifyBackupDownloaded(7L, 91L, "fitnote_backup.json");
    }
}
