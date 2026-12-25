-- ============================================================
-- 迁移：sys_user 增加绑定邮箱
-- 用途：个人资料绑定邮箱；忘记密码、修改用户名/密码的身份校验依据
-- 幂等：可重复执行（列/索引已存在时跳过）
-- ============================================================

SET @col_exists = (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'email'
);
SET @sql = IF(@col_exists = 0,
  'ALTER TABLE sys_user ADD COLUMN email VARCHAR(120) NULL COMMENT ''绑定邮箱'' AFTER phone',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @idx_exists = (
  SELECT COUNT(*) FROM information_schema.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND INDEX_NAME = 'uk_su_email'
);
SET @sql = IF(@idx_exists = 0,
  'ALTER TABLE sys_user ADD UNIQUE KEY uk_su_email(email)',
  'SELECT 1');
PREPARE stmt FROM @sql; EXECUTE stmt; DEALLOCATE PREPARE stmt;
