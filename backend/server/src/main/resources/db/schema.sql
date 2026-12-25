-- ------- 1 sys_user -------
CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  nickname VARCHAR(50) COMMENT '历史昵称字段，已废弃（统一使用用户名展示）',
  avatar_url VARCHAR(255),
  phone VARCHAR(20) UNIQUE,
  email VARCHAR(120) COMMENT '绑定邮箱（忘记密码/修改用户名密码的身份校验）',
  gender TINYINT DEFAULT 0,
  birthday DATE,
  status TINYINT DEFAULT 1 COMMENT '1正常 0封禁',
  openid VARCHAR(64) COMMENT '微信openid',
  login_type TINYINT DEFAULT 1 COMMENT '1账号密码 2微信登录',
  total_train_days INT DEFAULT 0,
  total_volume_kg DECIMAL(12,2) DEFAULT 0,
  last_login_time DATETIME,
  last_active_time DATETIME,
  register_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_su_status(status),
  UNIQUE KEY uk_su_openid(openid),
  UNIQUE KEY uk_su_email(email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 2 sys_admin -------
CREATE TABLE IF NOT EXISTS sys_admin (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  password VARCHAR(255) NOT NULL,
  nickname VARCHAR(50),
  role_code VARCHAR(32) NOT NULL,
  status TINYINT DEFAULT 1,
  last_login_time DATETIME,
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 3 sys_menu -------
CREATE TABLE IF NOT EXISTS sys_menu (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  parent_id BIGINT NOT NULL DEFAULT 0,
  name VARCHAR(64) NOT NULL,
  path VARCHAR(128),
  component VARCHAR(255),
  title VARCHAR(64) NOT NULL,
  icon VARCHAR(64),
  sort_order INT DEFAULT 0,
  visible TINYINT(1) DEFAULT 1,
  perms VARCHAR(128),
  type TINYINT NOT NULL COMMENT '1目录 2菜单 3按钮',
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 4 sys_role_menu (已弃用，保留兼容) -------
CREATE TABLE IF NOT EXISTS sys_role_menu (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  role_code VARCHAR(32) NOT NULL,
  menu_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_rm (role_code, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 4.1 sys_admin_menu (按账号绑定菜单权限) -------
CREATE TABLE IF NOT EXISTS sys_admin_menu (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  admin_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_am (admin_id, menu_id),
  INDEX idx_am_admin(admin_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 5 backup_record (不限数量，无 max 限制逻辑) -------
CREATE TABLE IF NOT EXISTS backup_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_br_user(user_id),
  file_name VARCHAR(255) NOT NULL,
  file_path VARCHAR(512) NOT NULL,
  file_size BIGINT NOT NULL,
  backup_type TINYINT DEFAULT 1 COMMENT '1全量 2增量',
  version VARCHAR(16) DEFAULT '1.0',
  total_days INT DEFAULT 0,
  total_templates INT DEFAULT 0,
  total_actions INT DEFAULT 0,
  remark VARCHAR(255),
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 5.1 user_notification（用户站内通知，模板驳回/下架/反馈处理等系统消息） -------
CREATE TABLE IF NOT EXISTS user_notification (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_un_user(user_id),
  type TINYINT NOT NULL DEFAULT 4 COMMENT '1模板审核驳回 2模板强制下架 3反馈处理结果 4系统公告 5云端备份下载 6计划强制下架',
  title VARCHAR(100) NOT NULL,
  content TEXT,
  related_id BIGINT,
  related_label VARCHAR(100),
  is_read TINYINT(1) NOT NULL DEFAULT 0 COMMENT '0未读 1已读',
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_un_read(user_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 6 shared_template -------
CREATE TABLE IF NOT EXISTS shared_template (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_st_user(user_id),
  original_template_id BIGINT,
  name VARCHAR(100) NOT NULL,
  description TEXT,
  cover_color VARCHAR(16),
  action_count INT DEFAULT 0,
  total_sets INT DEFAULT 0,
  template_data JSON NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回 3下架 4被举报隐藏',
  visibility TINYINT NOT NULL DEFAULT 1 COMMENT '0仅链接可见 1广场可见',
  share_code VARCHAR(16),
  share_url VARCHAR(255),
  reject_reason VARCHAR(512),
  audit_admin_id BIGINT,
  audit_time DATETIME,
  is_official TINYINT(1) DEFAULT 0,
  sort_weight INT DEFAULT 0,
  view_count INT DEFAULT 0,
  collect_count INT DEFAULT 0,
  download_count INT DEFAULT 0,
  deleted TINYINT(1) NOT NULL DEFAULT 0, INDEX idx_st_status(status),
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_st_share_code(share_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 7 template_tag -------
CREATE TABLE IF NOT EXISTS template_tag (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(32) NOT NULL UNIQUE,
  color VARCHAR(16),
  sort_order INT DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 8 template_tag_rel -------
CREATE TABLE IF NOT EXISTS template_tag_rel (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL, INDEX idx_ttr_t(template_id),
  tag_id BIGINT NOT NULL, INDEX idx_ttr_tag(tag_id),
  UNIQUE KEY uk_ttr (template_id, tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 9 user_template_collect -------
CREATE TABLE IF NOT EXISTS user_template_collect (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_utc_u(user_id),
  template_id BIGINT NOT NULL, INDEX idx_utc_t(template_id),
  UNIQUE KEY uk_utc (user_id, template_id),
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 10 announcement -------
CREATE TABLE IF NOT EXISTS announcement (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  content TEXT NOT NULL,
  type TINYINT DEFAULT 1 COMMENT '1系统 2活动 3版本更新',
  priority TINYINT DEFAULT 0 COMMENT '1置顶 0普通',
  status TINYINT DEFAULT 0 COMMENT '0草稿 1发布 2撤回',
  publish_admin_id BIGINT,
  publish_time DATETIME,
  target_group TINYINT DEFAULT 0,
  view_count INT DEFAULT 0,
  deleted TINYINT(1) NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 11 feedback_issue -------
CREATE TABLE IF NOT EXISTS feedback_issue (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_fb_user(user_id),
  category TINYINT NOT NULL COMMENT '1建议 2Bug 3数据 4其他',
  title VARCHAR(200) NOT NULL,
  content TEXT NOT NULL,
  screenshot_urls TEXT,
  status TINYINT DEFAULT 0 COMMENT '0待处理 1处理中 2已解决 3已拒绝',
  handler_admin_id BIGINT,
  handle_reply TEXT,
  handle_time DATETIME,
  deleted TINYINT(1) NOT NULL DEFAULT 0, INDEX idx_fb_status(status),
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
-- ============================================================
-- 迁移：共享分化计划（计划广场）—— 新表 / 默认标签 / 审核菜单
-- 幂等：可重复执行，不损坏既有数据。对应后端模块 com.fitnote.modules.plan。
-- ============================================================

-- ------- 1. shared_plan 计划分享单 -------
CREATE TABLE IF NOT EXISTS shared_plan (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_sp_user(user_id),
  name VARCHAR(100) NOT NULL,
  description TEXT,
  cover_color VARCHAR(16),
  mode VARCHAR(16) NOT NULL,
  length INT NOT NULL,
  training_day_count INT DEFAULT 0,
  template_count INT DEFAULT 0,
  action_count INT DEFAULT 0,
  total_sets INT DEFAULT 0,
  day_strip_json JSON,
  plan_data JSON NOT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回 3下架 4被举报隐藏',
  visibility TINYINT NOT NULL DEFAULT 1 COMMENT '0仅链接可见 1广场可见',
  reject_reason VARCHAR(512),
  reject_days_json JSON,
  audit_admin_id BIGINT,
  audit_time DATETIME,
  view_count INT DEFAULT 0,
  collect_count INT DEFAULT 0,
  download_count INT DEFAULT 0,
  share_code VARCHAR(16) UNIQUE,
  share_url VARCHAR(255),
  deleted TINYINT(1) NOT NULL DEFAULT 0, INDEX idx_sp_status(status),
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 2. shared_plan_tag 计划独立标签词表 -------
CREATE TABLE IF NOT EXISTS shared_plan_tag (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(32) NOT NULL UNIQUE,
  color VARCHAR(16),
  sort_order INT DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 3. shared_plan_tag_rel 计划 ↔ 标签多对多 -------
CREATE TABLE IF NOT EXISTS shared_plan_tag_rel (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  plan_id BIGINT NOT NULL, INDEX idx_spr_p(plan_id),
  tag_id BIGINT NOT NULL, INDEX idx_spr_tag(tag_id),
  UNIQUE KEY uk_spr (plan_id, tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 4. shared_plan_collect 用户收藏 -------
CREATE TABLE IF NOT EXISTS shared_plan_collect (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL, INDEX idx_spc_u(user_id),
  plan_id BIGINT NOT NULL, INDEX idx_spc_p(plan_id),
  UNIQUE KEY uk_spc (user_id, plan_id),
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ------- 5. share_report 举报记录 -------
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

-- ------- 6. moderation_term 机审词表 -------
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

