-- ============================================================
-- FitNote 后台性能优化 · 索引补充脚本（只增不改，可重复执行）
-- 目标：消除后台列表/统计的全表扫描与 filesort
--
-- 执行前建议先备份：mysqldump -uroot -p fitnote > fitnote_backup.sql
-- 执行方式：mysql -uroot -p fitnote < migration-perf-index.sql
--
-- 说明：MySQL 不支持 ADD INDEX IF NOT EXISTS，这里用存储过程判断后创建，
--       重复执行不会报错。
-- ============================================================

USE fitnote;

DROP PROCEDURE IF EXISTS fitnote_add_index;
DELIMITER $$
CREATE PROCEDURE fitnote_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_cols VARCHAR(255))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index
  ) THEN
    SET @sql = CONCAT('ALTER TABLE `', p_table, '` ADD INDEX `', p_index, '` (', p_cols, ')');
    PREPARE stmt FROM @sql;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
    SELECT CONCAT('created index ', p_index, ' on ', p_table) AS result;
  ELSE
    SELECT CONCAT('index ', p_index, ' already exists on ', p_table) AS result;
  END IF;
END$$
DELIMITER ;

-- sys_user：首页统计（今日新增/今日活跃/7日趋势）+ 用户列表分页排序
CALL fitnote_add_index('sys_user', 'idx_su_register_time', 'register_time');
CALL fitnote_add_index('sys_user', 'idx_su_last_active', 'last_active_time');
CALL fitnote_add_index('sys_user', 'idx_su_create_time', 'create_time');

-- backup_record：按用户查最新备份（画像页/统计重算）+ 列表分页排序
CALL fitnote_add_index('backup_record', 'idx_br_user_create', 'user_id, create_time');
CALL fitnote_add_index('backup_record', 'idx_br_create_time', 'create_time');

-- shared_template：审核列表 / 模板广场（状态 + 时间排序）
CALL fitnote_add_index('shared_template', 'idx_st_status_create', 'status, create_time');
CALL fitnote_add_index('shared_template', 'idx_st_user_create', 'user_id, create_time');
CALL fitnote_add_index('shared_template', 'idx_st_create_time', 'create_time');

-- feedback_issue：反馈列表（状态 + 时间排序）
CALL fitnote_add_index('feedback_issue', 'idx_fb_status_create', 'status, create_time');
CALL fitnote_add_index('feedback_issue', 'idx_fb_user_create', 'user_id, create_time');

-- announcement：公告列表分页排序
CALL fitnote_add_index('announcement', 'idx_an_create_time', 'create_time');
CALL fitnote_add_index('announcement', 'idx_an_status_create', 'status, create_time');

-- user_notification：用户站内信（未读数 + 列表）
CALL fitnote_add_index('user_notification', 'idx_un_user_create', 'user_id, create_time');

-- sys_admin：管理员列表分页排序
CALL fitnote_add_index('sys_admin', 'idx_sa_create_time', 'create_time');

DROP PROCEDURE IF EXISTS fitnote_add_index;
