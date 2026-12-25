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
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0待审 1通过 2驳回 3下架',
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

-- ------- 5. 默认计划标签（UPSERT，不动 shared_plan_tag_rel） -------
INSERT INTO shared_plan_tag (id, name, color, sort_order) VALUES
  (1, '增肌', '#722ed1', 1),
  (2, '减脂', '#52c41a', 2),
  (3, '力量', '#fa8c16', 3),
  (4, '耐力', '#13c2c2', 4),
  (5, '新手', '#4DB6AC', 5),
  (6, '居家', '#8076a3', 6),
  (7, '器械', '#002fa7', 7),
  (8, '分化', '#d44848', 8)
ON DUPLICATE KEY UPDATE name = VALUES(name), color = VALUES(color), sort_order = VALUES(sort_order);

-- ------- 6. 审核菜单：计划审核（挂在「模板广场」目录下，权限点 plan:audit） -------
INSERT IGNORE INTO sys_menu (id, parent_id, name, path, component, title, icon, sort_order, visible, perms, type) VALUES
  (43, 4, 'PlanAudit', '/plan/audit', 'views/plan/PlanAudit.vue', '计划审核', 'CircleCheck', 3, 1, 'plan:audit', 2),
  (431, 43, 'PlanAuditDo', '', NULL, '审核操作', NULL, 1, 0, 'plan:audit', 3);

-- ------- 7. 菜单授权说明 -------
-- 超级管理员由代码层自动全量放行； AUDITOR 角色保持既有菜单节点不变，
-- 计划审核权限（plan:audit）与 template:audit 同角色集，在权限评估层做隐式放行，
-- 此处不再向 sys_admin_menu 复制绑定。
