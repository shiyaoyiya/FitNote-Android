package com.fitnote.modules.notification;

import com.fitnote.common.PageVO;
import com.fitnote.modules.notification.vo.NotificationVO;

/**
 * 用户站内通知服务：负责创建通知记录、查询当前用户的通知列表、标记已读。
 *
 * <p>当前实现仅落库（不发邮件），用户端可通过 GET /api/notification/list 拉取自己的通知。</p>
 */
public interface NotificationService {

    /**
     * 模板审核驳回时给分享人发送通知。
     *
     * @param userId       分享人（sys_user.id）；为空则跳过
     * @param templateId   shared_template.id
     * @param templateName 模板名（用于通知标题）
     * @param rejectReason 驳回原因（写入通知正文）
     */
    void notifyTemplateRejected(Long userId, Long templateId, String templateName, String rejectReason);

    /**
     * 模板强制下架时给分享人发送通知。
     *
     * @param userId       分享人（sys_user.id）；为空则跳过
     * @param templateId   shared_template.id
     * @param templateName 模板名（用于通知标题）
     * @param rejectReason 下架原因（写入通知正文）
     */
    void notifyTemplateOffline(Long userId, Long templateId, String templateName, String rejectReason);

    /**
     * 计划被管理员强制下架时给分享人发送通知（type=6）。
     *
     * @param userId       分享人（sys_user.id）；为空则跳过
     * @param planId       shared_plan.id
     * @param planName     计划名（用于通知标题）
     * @param rejectReason 下架原因（写入通知正文）
     */
    void notifyPlanOffline(Long userId, Long planId, String planName, String rejectReason);

    /** 计划审核驳回（type=7）。 */
    void notifyPlanRejected(Long userId, Long planId, String planName, String rejectReason);

    /** 分享被举报隐藏待复核（type=8）。targetType = template / plan。 */
    void notifyShareReportedHidden(Long userId, Long targetId, String targetName, String targetType);

    /** 举报复核无问题、恢复展示（type=9）。 */
    void notifyShareRestored(Long userId, Long targetId, String targetName, String targetType);

    /** 转人工审核通过、上架广场（type=10）。 */
    void notifyShareApproved(Long userId, Long targetId, String targetName, String targetType);

    /**
     * 后台发布系统公告后，给所有正常状态的用户发一条站内通知（type=4）。
     * 同一条公告对同一用户只发一次（撤回后重新发布也不会重复推送）。
     *
     * @param announcementId 公告 id
     * @param title          公告标题
     * @param content        公告正文（超长会截断）
     */
    void notifyAnnouncement(Long announcementId, String title, String content);

    /**
     * 反馈进入已解决或已拒绝并形成处理结果时，通知反馈提交人。
     * relatedId 始终是 feedback_issue.id，供客户端直接打开对应反馈。
     */
    void notifyFeedbackHandled(
            Long userId,
            Long feedbackId,
            String feedbackTitle,
            int status,
            String reply
    );

    /**
     * 管理端实际下载用户云端备份时，通知备份所有者。
     * relatedId 是 backup_record.id；记录随后被删除时由客户端安全降级到列表。
     */
    void notifyBackupDownloaded(Long userId, Long backupId, String fileName);

    /**
     * 查询当前登录用户的通知列表（按 createTime DESC）。
     */
    PageVO<NotificationVO> myNotifications(Long userId, Integer page, Integer size, Integer isRead);

    /**
     * 兼容新增：includeAnnouncements=true 时把系统公告也纳入收件箱分页。
     * 旧客户端不传该参数，继续只看到非公告通知。
     */
    PageVO<NotificationVO> myNotifications(
            Long userId,
            Integer page,
            Integer size,
            Integer isRead,
            boolean includeAnnouncements
    );

    /**
     * 标记单条通知为已读。
     */
    void markRead(Long userId, Long id);

    /**
     * 全部标记已读。
     */
    void markAllRead(Long userId);

    /**
     * 兼容新增：收件箱包含公告时，一次请求同时清除公告与非公告未读。
     */
    void markAllRead(Long userId, boolean includeAnnouncements);

    /**
     * 按通知类型批量标记已读（如用户打开「系统公告」页后把 type=4 的公告通知全部置为已读）。
     */
    void markReadByType(Long userId, Integer type);

    /**
     * 指定类型的未读数（type=4 即「系统公告」入口的小红点数字）。
     */
    long unreadCountByType(Long userId, Integer type);

    /**
     * 当前用户未读数量。
     */
    long unreadCount(Long userId);
}
