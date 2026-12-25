package com.fitnote.support;

import com.fitnote.modules.backup.BackupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 备份文件体检定时任务。
 *
 * <p>原本「文件是否存在」的检查放在列表分页查询里（每条记录一次磁盘 stat，
 * 发现缺失还会二次重查并顺手逻辑删除），既拖慢列表又让查询带副作用。
 * 现在改为低频定时批量体检：每批 500 条，间隔 30 分钟，IO 开销可忽略。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BackupMaintenanceScheduler {

    private final BackupService backupService;

    @Value("${fitnote.backup.auto-scan:true}")
    private boolean autoScan;

    @Value("${fitnote.backup.scan-batch-size:500}")
    private int batchSize;

    /** 启动 2 分钟后首次执行，之后每 30 分钟一次（固定延迟，上一次跑完再计时） */
    @Scheduled(initialDelayString = "${fitnote.backup.scan-initial-delay-ms:120000}",
            fixedDelayString = "${fitnote.backup.scan-interval-ms:1800000}")
    public void scanMissingBackupFiles() {
        if (!autoScan) return;
        try {
            int removed = backupService.scanMissingFiles(batchSize);
            if (removed > 0) {
                log.info("[BackupMaintenance] 本次体检清理 {} 条悬空备份记录", removed);
            }
        } catch (Exception e) {
            log.warn("[BackupMaintenance] 体检任务异常: {}", e.getMessage());
        }
    }
}
