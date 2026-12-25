package com.fitnote.modules.notification;

import com.fitnote.common.PageVO;
import com.fitnote.common.Result;
import com.fitnote.modules.notification.vo.NotificationVO;
import com.fitnote.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * 用户站内通知接口（路径：/api/notification）。
 * 权限：USER 类型 JWT；仅能查看 / 操作自己的通知。
 */
@RestController
@RequestMapping("/api/notification")
@RequiredArgsConstructor
public class UserNotificationController {

    private final NotificationService notificationService;

    /** 当前用户的通知列表（分页；isRead=0 未读 / 1 已读 / 不传或 null 全部） */
    @GetMapping("/list")
    public Result<PageVO<NotificationVO>> list(
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer size,
            @RequestParam(required = false) String isRead,
            @RequestParam(defaultValue = "false") boolean includeAnnouncements
    ) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        return Result.ok(notificationService.myNotifications(
                userId,
                page,
                size,
                parseIsRead(isRead),
                includeAnnouncements
        ));
    }

    /**
     * 兼容前端把 null 拼成字符串 "null"（uni.request 对 null 的序列化不统一），
     * 这类值一律当作"查全部"，不能让它抛 NumberFormatException。
     */
    private Integer parseIsRead(String raw) {
        if (raw == null) return null;
        String v = raw.trim();
        if (v.isEmpty() || "null".equalsIgnoreCase(v) || "undefined".equalsIgnoreCase(v)) return null;
        try {
            return Integer.valueOf(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 单条标记已读 */
    @PutMapping("/{id}/read")
    public Result<?> markRead(@PathVariable Long id) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        notificationService.markRead(userId, id);
        return Result.ok();
    }

    /** 全部标记已读 */
    @PutMapping("/read-all")
    public Result<?> markAllRead(
            @RequestParam(defaultValue = "false") boolean includeAnnouncements
    ) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        notificationService.markAllRead(userId, includeAnnouncements);
        return Result.ok();
    }

    /**
     * 按类型批量已读：type=4 用于用户打开「系统公告」页后清掉公告类未读，
     * 首页头像 / 我的通知红点随即消失。
     */
    @PutMapping("/read-type/{type}")
    public Result<?> markReadByType(@PathVariable Integer type) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        notificationService.markReadByType(userId, type);
        return Result.ok();
    }

    /**
     * 未读数量：
     * unread            全部未读（首页头像小红点）
     * announcementUnread 系统公告未读（「系统公告」入口红点）
     * notificationUnread 非公告未读（「我的通知」入口红点/未读条数，公告不进通知列表）
     */
    @GetMapping("/unread-count")
    public Result<Map<String, Long>> unreadCount() {
        Long userId = SecurityUtils.getUserIdOrThrow();
        long total = notificationService.unreadCount(userId);
        long announce = notificationService.unreadCountByType(userId, 4);
        Map<String, Long> m = new HashMap<>();
        m.put("unread", total);
        m.put("announcementUnread", announce);
        m.put("notificationUnread", Math.max(0, total - announce));
        return Result.ok(m);
    }
}
