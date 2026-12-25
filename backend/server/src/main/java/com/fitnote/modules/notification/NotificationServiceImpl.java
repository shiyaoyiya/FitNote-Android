package com.fitnote.modules.notification;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitnote.common.PageVO;
import com.fitnote.entity.Notification;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.NotificationMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.notification.vo.NotificationVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 站内通知服务实现：通知落库，用户端通过 API 拉取自己的通知列表。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationMapper notificationMapper;
    private final SysUserMapper userMapper;

    @Override
    public void notifyTemplateRejected(Long userId, Long templateId, String templateName, String rejectReason) {
        createNotification(userId, 1, "模板审核未通过",
                "您的模板「" + (templateName == null ? "" : templateName) + "」未通过审核。原因：" + nvl(rejectReason),
                templateId, templateName);
    }

    @Override
    public void notifyTemplateOffline(Long userId, Long templateId, String templateName, String rejectReason) {
        createNotification(userId, 2, "模板已下架",
                "您的模板「" + (templateName == null ? "" : templateName) + "」已被管理员下架。原因：" + nvl(rejectReason),
                templateId, templateName);
    }

    @Override
    public void notifyPlanOffline(Long userId, Long planId, String planName, String rejectReason) {
        createNotification(userId, 6, "计划已下架",
                "您分享的计划「" + (planName == null ? "" : planName) + "」已被管理员下架。原因：" + nvl(rejectReason),
                planId, planName);
    }

    @Override
    public void notifyPlanRejected(Long userId, Long planId, String planName, String rejectReason) {
        createNotification(userId, 7, "计划审核未通过",
                "您分享的计划「" + (planName == null ? "" : planName) + "」未通过审核。原因：" + nvl(rejectReason),
                planId, planName);
    }

    @Override
    public void notifyShareReportedHidden(Long userId, Long targetId, String targetName, String targetType) {
        createNotification(userId, 8, "分享被举报，已暂停展示",
                "您分享的" + kindLabel(targetType) + "「" + (targetName == null ? "" : targetName)
                        + "」被多位用户举报，已暂停展示并进入复核。复核结果会通过通知告知你。",
                targetId, targetName);
    }

    @Override
    public void notifyShareRestored(Long userId, Long targetId, String targetName, String targetType) {
        createNotification(userId, 9, "复核完成，分享已恢复展示",
                "您分享的" + kindLabel(targetType) + "「" + (targetName == null ? "" : targetName)
                        + "」经复核未发现违规，已恢复展示。",
                targetId, targetName);
    }

    @Override
    public void notifyShareApproved(Long userId, Long targetId, String targetName, String targetType) {
        createNotification(userId, 10, "分享已通过审核",
                "您分享的" + kindLabel(targetType) + "「" + (targetName == null ? "" : targetName)
                        + "」已通过审核，现在可以在广场中被看到。",
                targetId, targetName);
    }

    private String kindLabel(String targetType) {
        return "plan".equals(targetType) ? "计划" : "模板";
    }

    @Override
    public void notifyAnnouncement(Long announcementId, String title, String content) {
        if (announcementId == null) return;
        String safeTitle = title == null ? "" : title.trim();
        // 列表卡片会直接展示正文，太长的公告截断，避免一条通知撑满整屏
        String safeContent = content == null ? "" : content.trim();
        if (safeContent.length() > 300) {
            safeContent = safeContent.substring(0, 300) + "…";
        }
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, 1)
                .select(SysUser::getId));
        for (SysUser u : users) {
            // 幂等：同一公告同一用户只保留一条通知
            Long exists = notificationMapper.selectCount(new LambdaQueryWrapper<Notification>()
                    .eq(Notification::getUserId, u.getId())
                    .eq(Notification::getType, 4)
                    .eq(Notification::getRelatedId, announcementId));
            if (exists != null && exists > 0) continue;
            createNotification(u.getId(), 4, "系统公告：" + safeTitle, safeContent,
                    announcementId, safeTitle);
        }
    }

    @Override
    public void notifyFeedbackHandled(
            Long userId,
            Long feedbackId,
            String feedbackTitle,
            int status,
            String reply
    ) {
        String safeTitle = feedbackTitle == null || feedbackTitle.trim().isEmpty()
                ? "反馈"
                : feedbackTitle.trim();
        String result = status == 2 ? "已解决" : status == 3 ? "已拒绝" : statusText(status);
        String safeReply = reply == null || reply.trim().isEmpty()
                ? "官方未填写补充说明。"
                : reply.trim();
        createNotification(
                userId,
                3,
                "反馈处理结果：" + safeTitle,
                "您的反馈「" + safeTitle + "」状态为" + result + "。官方回复：" + safeReply,
                feedbackId,
                safeTitle
        );
    }

    @Override
    public void notifyBackupDownloaded(Long userId, Long backupId, String fileName) {
        String safeName = fileName == null || fileName.trim().isEmpty()
                ? "云端备份"
                : fileName.trim();
        createNotification(
                userId,
                5,
                "云端备份已下载",
                "您的云端备份「" + safeName + "」已被下载。可前往云端备份查看当前记录。",
                backupId,
                safeName
        );
    }

    @Override
    public PageVO<NotificationVO> myNotifications(Long userId, Integer page, Integer size, Integer isRead) {
        return myNotifications(userId, page, size, isRead, false);
    }

    @Override
    public PageVO<NotificationVO> myNotifications(
            Long userId,
            Integer page,
            Integer size,
            Integer isRead,
            boolean includeAnnouncements
    ) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : size;
        LambdaQueryWrapper<Notification> w = new LambdaQueryWrapper<>();
        w.eq(Notification::getUserId, userId);
        // 系统公告（type=4）只在「系统公告」页展示，不进「我的通知」列表；
        // 旧客户端不传 includeAnnouncements，继续保留这一默认行为。
        if (!includeAnnouncements) {
            w.ne(Notification::getType, 4);
        }
        if (isRead != null) {
            w.eq(Notification::getIsRead, isRead);
        }
        w.orderByDesc(Notification::getCreateTime);
        Page<Notification> pr = notificationMapper.selectPage(new Page<>(p, s), w);
        List<Notification> records = pr.getRecords();
        if (records.isEmpty()) {
            return new PageVO<>(pr.getTotal(), Collections.emptyList());
        }
        List<NotificationVO> vos = records.stream().map(this::toVO).collect(Collectors.toList());
        return new PageVO<>(pr.getTotal(), vos);
    }

    @Override
    public void markRead(Long userId, Long id) {
        Notification n = notificationMapper.selectById(id);
        if (n == null || !userId.equals(n.getUserId())) return;
        if (n.getIsRead() != null && n.getIsRead() == 1) return;
        Notification up = new Notification();
        up.setId(id);
        up.setIsRead(1);
        notificationMapper.updateById(up);
    }

    @Override
    public void markAllRead(Long userId) {
        markAllRead(userId, false);
    }

    @Override
    public void markAllRead(Long userId, boolean includeAnnouncements) {
        Notification entity = new Notification();
        entity.setIsRead(1);
        // 旧客户端看不到公告，因此默认不清公告未读；Android 收件箱显式包含公告时，
        // 一次更新同时清除公告与非公告未读，避免出现“已全部已读”但仍残留红点。
        LambdaUpdateWrapper<Notification> update = new LambdaUpdateWrapper<Notification>()
                .eq(Notification::getUserId, userId)
                .eq(Notification::getIsRead, 0);
        if (!includeAnnouncements) {
            update.ne(Notification::getType, 4);
        }
        notificationMapper.update(entity, update);
    }

    @Override
    public void markReadByType(Long userId, Integer type) {
        if (type == null) return;
        Notification entity = new Notification();
        entity.setIsRead(1);
        notificationMapper.update(entity,
                new LambdaUpdateWrapper<Notification>()
                        .eq(Notification::getUserId, userId)
                        .eq(Notification::getType, type)
                        .eq(Notification::getIsRead, 0));
    }

    @Override
    public long unreadCount(Long userId) {
        LambdaQueryWrapper<Notification> w = new LambdaQueryWrapper<>();
        w.eq(Notification::getUserId, userId).eq(Notification::getIsRead, 0);
        return notificationMapper.selectCount(w);
    }

    @Override
    public long unreadCountByType(Long userId, Integer type) {
        if (type == null) return 0;
        LambdaQueryWrapper<Notification> w = new LambdaQueryWrapper<>();
        w.eq(Notification::getUserId, userId)
                .eq(Notification::getType, type)
                .eq(Notification::getIsRead, 0);
        return notificationMapper.selectCount(w);
    }

    /* ----------- 内部辅助 ----------- */

    private void createNotification(Long userId, int type, String title, String content,
                                    Long relatedId, String relatedLabel) {
        if (userId == null) return;
        try {
            Notification n = new Notification();
            n.setUserId(userId);
            n.setType(type);
            n.setTitle(title);
            n.setContent(content);
            n.setRelatedId(relatedId);
            n.setRelatedLabel(relatedLabel);
            n.setIsRead(0);
            notificationMapper.insert(n);
        } catch (Exception e) {
            // 通知落库失败不影响主流程（审核/下架）
            log.warn("createNotification failed userId={} type={} relatedId={}: {}",
                    userId, type, relatedId, e.getMessage());
        }
    }

    private NotificationVO toVO(Notification n) {
        NotificationVO vo = new NotificationVO();
        vo.setId(n.getId());
        vo.setType(n.getType());
        vo.setTypeText(typeText(n.getType()));
        vo.setTitle(n.getTitle());
        vo.setContent(n.getContent());
        vo.setRelatedId(n.getRelatedId());
        vo.setRelatedLabel(n.getRelatedLabel());
        vo.setIsRead(n.getIsRead());
        vo.setCreateTime(n.getCreateTime());
        return vo;
    }

    private String typeText(Integer t) {
        if (t == null) return "系统消息";
        switch (t) {
            case 1: return "模板审核驳回";
            case 2: return "模板强制下架";
            case 3: return "反馈处理结果";
            case 4: return "系统公告";
            case 5: return "云端备份下载";
            case 6: return "计划强制下架";
            case 7: return "计划审核驳回";
            case 8: return "分享被举报隐藏";
            case 9: return "分享复核恢复";
            case 10: return "分享已上架";
            default: return "系统消息";
        }
    }

    private String statusText(int status) {
        switch (status) {
            case 1: return "处理中";
            case 2: return "已解决";
            case 3: return "已拒绝";
            default: return "待处理";
        }
    }

    private String nvl(String s) {
        return s == null ? "" : s;
    }
}
