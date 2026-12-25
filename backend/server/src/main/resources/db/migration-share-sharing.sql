-- ============================================================
-- 迁移：私密分享（私链）与广场审核降负
-- 规格：docs/specs/2026-12-26-share-private-link-and-moderation.md
-- 幂等：可重复执行，不损坏既有数据。
-- ============================================================

-- ------- 1. shared_template：可见性 / 分享码 / 分享链接 -------
SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shared_template' AND COLUMN_NAME = 'visibility');
SET @sql = IF(@c = 0,
  'ALTER TABLE shared_template ADD COLUMN visibility TINYINT NOT NULL DEFAULT 1 COMMENT ''0仅链接可见 1广场可见'' AFTER status',
  'SELECT 1'); PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shared_template' AND COLUMN_NAME = 'share_code');
SET @sql = IF(@c = 0,
  'ALTER TABLE shared_template ADD COLUMN share_code VARCHAR(16) NULL AFTER visibility',
  'SELECT 1'); PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shared_template' AND COLUMN_NAME = 'share_url');
SET @sql = IF(@c = 0,
  'ALTER TABLE shared_template ADD COLUMN share_url VARCHAR(255) NULL AFTER share_code',
  'SELECT 1'); PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

SET @c = (SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shared_template' AND INDEX_NAME = 'uk_st_share_code');
SET @sql = IF(@c = 0,
  'ALTER TABLE shared_template ADD UNIQUE KEY uk_st_share_code(share_code)',
  'SELECT 1'); PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- ------- 2. shared_plan：可见性（兼容旧库尚无该列的情况） -------
SET @c = (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'shared_plan' AND COLUMN_NAME = 'visibility');
SET @sql = IF(@c = 0,
  'ALTER TABLE shared_plan ADD COLUMN visibility TINYINT NOT NULL DEFAULT 1 COMMENT ''0仅链接可见 1广场可见'' AFTER status',
  'SELECT 1'); PREPARE s FROM @sql; EXECUTE s; DEALLOCATE PREPARE s;

-- ------- 3. share_report 举报记录 -------
CREATE TABLE IF NOT EXISTS share_report (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  target_type VARCHAR(16) NOT NULL COMMENT 'template / plan',
  target_id BIGINT NOT NULL,
  reporter_user_id BIGINT NOT NULL,
  reason TINYINT NOT NULL COMMENT '1广告引流 2垃圾信息 3不良信息 4侵权抄袭 5其他',
  detail VARCHAR(200),
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待处理 1确认违规 2不违规',
  handle_admin_id BIGINT,
  handle_time DATETIME,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sr_target_reporter (target_type, target_id, reporter_user_id),
  INDEX idx_sr_target (target_type, target_id, create_time),
  INDEX idx_sr_reporter (reporter_user_id, status),
  INDEX idx_sr_status (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 4. moderation_term 机审词表 -------
CREATE TABLE IF NOT EXISTS moderation_term (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  word VARCHAR(64) NOT NULL,
  level VARCHAR(16) NOT NULL COMMENT 'block 硬拦截 / warn 转人工',
  category VARCHAR(32) DEFAULT '通用',
  enabled TINYINT NOT NULL DEFAULT 1,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_mt_word_level (word, level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 5. 默认词表（INSERT IGNORE 保留后台已改内容） -------
INSERT IGNORE INTO moderation_term (word, level, category) VALUES
  ('加我', 'block', '引流'),
  ('私信', 'block', '引流'),
  ('私聊', 'block', '引流'),
  ('免费领', 'block', '引流'),
  ('代练', 'block', '引流'),
  ('出售', 'block', '引流'),
  ('低价课程', 'block', '引流'),
  ('公众号', 'block', '引流'),
  ('扫码加', 'block', '引流'),
  ('色情', 'block', '违禁'),
  ('赌博', 'block', '违禁'),
  ('博彩', 'block', '违禁'),
  ('毒品', 'block', '违禁'),
  ('私教', 'warn', '疑似营销'),
  ('课程', 'warn', '疑似营销'),
  ('定制', 'warn', '疑似营销'),
  ('付费', 'warn', '疑似营销'),
  ('低价', 'warn', '疑似营销'),
  ('优惠', 'warn', '疑似营销');

-- ------- 6. 审核后台菜单：举报管理 / 词表管理（挂在「模板广场」目录下） -------
INSERT IGNORE INTO sys_menu (id, parent_id, name, path, component, title, icon, sort_order, visible, perms, type) VALUES
  (44, 4, 'ShareReport', '/report', 'views/report/ReportList.vue', '举报管理', 'Warning', 4, 1, 'share:report', 2),
  (441, 44, 'ShareReportHandle', '', NULL, '处理举报', NULL, 1, 0, 'share:report', 3),
  (45, 4, 'ModerationTerm', '/moderation/terms', 'views/moderation/TermList.vue', '机审词表', 'Filter', 5, 1, 'share:term', 2),
  (451, 45, 'ModerationTermEdit', '', NULL, '维护词表', NULL, 1, 0, 'share:term', 3);