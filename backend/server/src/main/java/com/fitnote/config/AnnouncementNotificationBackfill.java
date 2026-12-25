package com.fitnote.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitnote.entity.Announcement;
import com.fitnote.mapper.AnnouncementMapper;
import com.fitnote.modules.notification.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 已发布公告的站内通知回填。
 *
 * <p>背景：公告通知是在「发布」动作里写入的，功能上线前已经发布的公告没有对应通知，
 * C 端未读数为 0，首页头像和「我的通知」也就不会亮红点。</p>
 *
 * <p>这里在应用启动时扫一遍已发布公告，缺通知的补一条（notifyAnnouncement 内部按
 * userId + type=4 + relatedId 幂等，不会重复插入）。之后新发布的公告仍由
 * AnnouncementServiceImpl 在发布时实时推送。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnnouncementNotificationBackfill implements ApplicationRunner {

    private final AnnouncementMapper announcementMapper;
    private final NotificationService notificationService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<Announcement> published = announcementMapper.selectList(
                    new LambdaQueryWrapper<Announcement>()
                            .eq(Announcement::getStatus, 1)
                            .orderByDesc(Announcement::getPublishTime));
            if (published.isEmpty()) {
                return;
            }
            for (Announcement a : published) {
                notificationService.notifyAnnouncement(a.getId(), a.getTitle(), a.getContent());
            }
            log.info("[AnnounceNotify] 已回填 {} 条已发布公告的站内通知", published.size());
        } catch (Exception e) {
            // 回填失败不能影响服务启动
            log.warn("[AnnounceNotify] 公告通知回填失败: {}", e.getMessage());
        }
    }
}
