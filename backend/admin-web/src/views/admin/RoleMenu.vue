<!--
 * ============================================================
 * 页面：账号菜单配置（角色权限分配）
 * 路由：/admin/role-menu（后端菜单表下发，侧边栏"账号管理 → 账号菜单配置"）
 * 职责：为指定"审核员(AUDITOR)"账号勾选可见菜单与按钮权限；
 *       超级管理员(ADMIN)默认拥有全部权限，不出现在下拉列表中。
 *       左侧选账号 → 右侧 el-tree 展示完整菜单树（目录/页面/按钮三级）→ 保存绑定关系。
 * 数据流：
 *   GET  /admin/list?roleCode=AUDITOR&status=1  加载可选审核员下拉
 *   GET  /admin/menu/tree                       加载完整菜单树（含按钮 type=3）
 *   GET  /admin/account/menu-ids?adminId=xx     加载该账号已勾选的菜单ID
 *   POST /admin/account/menu {adminId, menuIds} 保存勾选结果（含半选父节点）
 * 注意：保存后目标账号需重新登录，token 中的 menus/perms 才会刷新。
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：选择账号 + 角色标记 + 重新加载/保存（吸顶，不是卡片头） -->
    <div class="toolbar">
      <el-select
        v-model="adminId"
        class="admin-select"
        placeholder="选择审核员账号"
        @change="loadAdminMenuIds"
      >
        <el-option
          v-for="item in adminOptions"
          :key="item.id"
          :label="`${item.username}（${item.nickname}）`"
          :value="item.id"
        />
      </el-select>
      <span v-if="selectedAdmin" class="badge">{{ selectedAdmin.roleText }}</span>
      <span class="spacer"></span>
      <span class="count">已选 {{ checkedIds.length }} 项</span>
      <el-button :icon="Refresh" @click="reloadAll">重新加载</el-button>
      <el-button
        type="primary"
        v-hasPerm="'admin:rolemenu'"
        :loading="saving"
        :disabled="!adminId"
        @click="submitSave"
      >保存配置</el-button>
    </div>

    <!-- 提示：未选账号时引导先选；已选时提醒"目标账号需重新登录" -->
    <div class="hint">
      <template v-if="adminId">
        正在配置「{{ selectedAdmin?.username }}」的菜单权限，保存后该账号需重新登录才会刷新权限。
      </template>
      <template v-else>
        请先选择一个审核员账号；超级管理员默认拥有全部权限，不在列表中。
      </template>
    </div>

    <!-- 菜单权限树：show-checkbox 允许多选；default-expand-all 默认全展开；
         node-key 为菜单 id；props 把后端 title 映射成节点 label -->
    <el-card shadow="never" class="tree-card">
      <div class="tree-wrap">
        <el-tree
          ref="treeRef"
          :data="treeData"
          node-key="id"
          show-checkbox
          default-expand-all
          :props="{ label: 'title', children: 'children' }"
          :render-content="renderTreeNode"
        />
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted, computed, h, nextTick } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
// 权限分配相关接口：账号下拉 / 菜单树 / 已选ID / 保存绑定
import { getAdminList, getMenuTree, getAdminMenuIds, saveAdminMenu } from '@/api/admin'

const adminId = ref(null)           // 当前选中的审核员账号 id
const adminOptions = ref([])        // 可选审核员下拉数据
const treeRef = ref(null)           // el-tree 实例引用，用于读/写勾选状态
const treeData = ref([])            // 完整菜单树（含目录/页面/按钮三级）
const loadingIds = ref(false)
const saving = ref(false)

/** 当前选中的管理员对象（从 adminOptions 中按 id 查找） */
const selectedAdmin = computed(() => adminOptions.value.find(a => a.id === adminId.value))

/**
 * 实时统计已勾选的菜单 id：
 *   getCheckedNodes(false,false) = 完全勾选的节点；getHalfCheckedNodes() = 半选父节点
 * 保存时必须把"完全选 + 半选"都提交，否则后端无法还原整棵树的勾选状态。
 */
const checkedIds = computed(() => {
  const all = treeRef.value ? treeRef.value.getCheckedNodes(false, false).map(n => n.id) : []
  const half = treeRef.value ? treeRef.value.getHalfCheckedNodes().map(n => n.id) : []
  return [...all, ...half]
})

/**
 * 自定义树节点渲染：根据 type 打小字标签（1目录/2页面/3按钮），并追加图标与 perms 权限码。
 * 用 h() 渲染函数而不是 slot，是为了在每个节点上动态加标签。
 */
function renderTreeNode(h2, { node, data }) {
  const typeText = data.type === 1 ? '目录' : data.type === 2 ? '页面' : data.type === 3 ? '按钮' : ''
  const typeTag = typeText
    ? h('span', {
        class: 'node-type',
        style: data.type === 3 ? 'color:var(--accent);background:var(--accent-soft)' : ''
      }, () => typeText)
    : null
  // 按钮/页面节点带 perms 权限码（如 user:list），用等宽灰字展示
  const permTag = data.perms
    ? h('span', { class: 'node-perm' }, () => data.perms)
    : null
  const icon = data.icon
    ? h('el-icon', { style: 'margin-right:6px;color:var(--text-3)' }, () => h('component', { is: data.icon }))
    : null
  return h('span', { class: 'node-line' }, [
    icon,
    h('span', { class: 'node-label' }, node.label),
    typeTag,
    permTag
  ])
}

/** 加载可选账号下拉：只取启用中的审核员（超管不参与分配） */
async function loadAdminOptions() {
  const res = await getAdminList({ page: 1, size: 100, roleCode: 'AUDITOR', status: 1 })
  adminOptions.value = res.records || []
}

/** 加载完整菜单树：GET /admin/menu/tree，一次拿到三级（目录/页面/按钮） */
async function loadMenuTree() {
  treeData.value = await getMenuTree() || []
}

/**
 * 切换账号后回显已勾选菜单：
 *   1) GET /admin/account/menu-ids 拿该账号已绑定的 id 列表
 *   2) 等 nextTick 确保 el-tree 已渲染完成
 *   3) 先清空再逐个 setChecked（leafOnly=false 让父子联动由 el-tree 自动处理）
 */
async function loadAdminMenuIds() {
  if (!adminId.value) return
  loadingIds.value = true
  try {
    const ids = (await getAdminMenuIds(adminId.value)) || []
    await nextTick()
    if (treeRef.value) {
      treeRef.value.setCheckedKeys([])
      ids.map(Number).forEach(id => {
        treeRef.value.setChecked(id, true, false)
      })
    }
  } finally {
    loadingIds.value = false
  }
}

/** 重新加载：下拉 + 菜单树 + 当前账号已选 全部刷新 */
async function reloadAll() {
  await loadAdminOptions()
  await loadMenuTree()
  if (adminId.value) await loadAdminMenuIds()
}

/**
 * 保存权限：
 *   - 收集"完全勾选 + 半选父节点"的 id 数组
 *   - ElMessageBox 二次确认
 *   - POST /admin/account/menu，成功后重新拉一次该账号已选 id 保持前端一致
 */
async function submitSave() {
  const nodes = treeRef.value.getCheckedNodes(false, false)
  const half = treeRef.value.getHalfCheckedNodes()
  const menuIds = [...nodes, ...half].map(n => Number(n.id)).filter(Boolean)

  const admin = selectedAdmin.value
  const warn = `确认保存账号「${admin?.username}（${admin?.nickname}）」的菜单绑定（共 ${menuIds.length} 项）？`
  await ElMessageBox.confirm(warn, '提示', { type: 'warning' })
  saving.value = true
  try {
    await saveAdminMenu({ adminId: adminId.value, menuIds })
    ElMessage.success('已保存（目标账号需重新登录刷新权限）')
    await loadAdminMenuIds()
  } finally {
    saving.value = false
  }
}

// 页面首次进入：一次性加载下拉、菜单树
onMounted(reloadAll)
</script>

<style scoped>
/* ---------- 工具条 ---------- */
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  position: sticky;
  top: 0;
  z-index: 5;
  padding: 2px 0 12px;
}

.admin-select { width: 280px; }
.spacer { flex: 1; }

.badge {
  display: inline-block;
  height: 20px;
  padding: 0 7px;
  line-height: 20px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 4px;
  background: var(--accent-soft);
  color: var(--accent);
}

.count {
  font-size: 13px;
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
}

/* ---------- 提示行 ---------- */
.hint {
  font-size: 13px;
  color: var(--text-2);
  padding: 0 2px 12px;
}

/* ---------- 菜单树 ---------- */
.tree-card { overflow: hidden; }
.tree-card :deep(.el-card__body) { padding: 8px 12px; }

.tree-wrap {
  max-height: 62vh;
  overflow: auto;
}

.tree-wrap :deep(.el-tree-node__content) {
  height: 34px;
  border-radius: var(--radius-sm);
}

.tree-wrap :deep(.el-tree-node__content:hover) {
  background: var(--accent-soft);
}

/* 节点行：标题在前，类型标签与权限码在后（render-content 用 h() 创建，需 :deep 才能命中） */
:deep(.node-line) {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

:deep(.node-label) {
  font-size: 13.5px;
  color: var(--text);
}

:deep(.node-type) {
  height: 18px;
  padding: 0 6px;
  line-height: 18px;
  font-size: 11px;
  border-radius: 4px;
  color: var(--text-3);
  background: var(--surface-2);
}

:deep(.node-perm) {
  font-size: 12px;
  color: var(--text-3);
  font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
}
</style>
