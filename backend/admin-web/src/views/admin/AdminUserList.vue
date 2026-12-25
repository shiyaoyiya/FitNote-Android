<!--
 * ============================================================
 * 页面：管理员列表（后台账号管理）
 * 路由：/admin/list（后端菜单表 sys_menu 下发，侧边栏"账号管理 → 管理员列表"）
 * 职责：分页查询后台管理员账号；支持按用户名/昵称、角色(ADMIN/AUDITOR)、状态筛选；
 *       提供新增/编辑管理员、重置密码、启停用、删除等操作。
 *       受 v-hasPerm="'admin:edit'" 指令控制按钮显隐；内置超管 admin 账号禁止停/删。
 * 数据流：GET  /admin/list?page&size&keyword&roleCode&status  拉取分页列表
 *       POST /admin/save            新增或编辑管理员（编辑时密码留空表示不修改）
 *       PUT  /admin/{id}/reset-pwd 重置密码（newPassword）
 *       PUT  /admin/{id}/status?status=0|1  启用/停用
 *       DELETE /admin/{id}         删除管理员
 *       接口路径来自 @/api/admin.js，baseURL 由 utils/request 拦截器统一拼接。
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：关键词 + 角色 + 状态分段 + 重置 + 新增（吸顶，不是卡片） -->
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索用户名 / 昵称"
        clearable
        class="search-input"
        :prefix-icon="Search"
        @input="debouncedSearch"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.roleCode" clearable placeholder="全部角色" class="role-select">
        <el-option label="超级管理员" value="ADMIN" />
        <el-option label="审核员" value="AUDITOR" />
      </el-select>
      <div class="seg">
        <button
          v-for="opt in statusOptions"
          :key="opt.value"
          type="button"
          class="seg-btn"
          :class="{ on: String(query.status ?? 'all') === opt.value }"
          @click="handleStatus(opt.value)"
        >{{ opt.label }}</button>
      </div>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button type="primary" :icon="Plus" v-hasPerm="'admin:edit'" @click="openSave()">新增管理员</el-button>
    </div>

    <!-- 列表：8 列宽表改为两行式列表行，角色/状态用文字 + 圆点，操作收进「⋯」菜单 -->
    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>账号</div>
        <div>角色</div>
        <div>状态</div>
        <div>最近登录</div>
        <div>创建时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的管理员</div>

        <div v-for="row in tableData" :key="row.id" class="row">
          <div class="who">
            <div class="avatar">{{ (row.username || 'A').charAt(0).toUpperCase() }}</div>
            <div class="who-text">
              <div class="t1">{{ row.username }}</div>
              <div class="t2">{{ row.nickname || '—' }} · ID {{ row.id }}</div>
            </div>
          </div>

          <div class="meta">
            <span class="role" :class="row.roleCode === 'ADMIN' ? 'admin' : ''">
              {{ row.roleText || (row.roleCode === 'ADMIN' ? '超级管理员' : '审核员') }}
            </span>
          </div>

          <div>
            <span class="dot" :class="row.status === 1 ? 'ok' : 'no'">
              <i></i>{{ row.status === 1 ? '启用' : '停用' }}
            </span>
          </div>

          <div class="meta num">{{ row.lastLoginTime ? formatTime(row.lastLoginTime) : '从未登录' }}</div>
          <div class="meta num">{{ formatTime(row.createTime) }}</div>

          <!-- 操作收进下拉菜单：编辑 / 重置密码 / 启停用 / 删除，内置 admin 账号隐藏停用与删除 -->
          <div class="right">
            <el-dropdown trigger="click" @command="cmd => handleCommand(cmd, row)">
              <button class="more" type="button">⋯</button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="edit" v-hasPerm="'admin:edit'">编辑</el-dropdown-item>
                  <el-dropdown-item command="pwd" v-hasPerm="'admin:edit'">重置密码</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.username !== 'admin'"
                    command="toggle"
                    v-hasPerm="'admin:edit'"
                  >{{ row.status === 1 ? '停用' : '启用' }}</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.username !== 'admin'"
                    command="delete"
                    divided
                    v-hasPerm="'admin:edit'"
                  >删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
      </div>

      <div class="pager">
        <el-pagination
          v-model:current-page="query.page"
          v-model:page-size="query.size"
          :total="total"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next, jumper"
          @size-change="handleSearch"
          @current-change="fetchList"
        />
      </div>
    </el-card>

    <!-- 新增/编辑 Dialog：编辑时用户名禁用；密码留空表示不修改；status 用独立 switch 控制 -->
    <el-dialog v-model="saveVisible" :title="saveForm.id ? '编辑管理员' : '新增管理员'" width="520px" @closed="handleSaveClosed" class="glass-dialog">
      <el-form :model="saveForm" :rules="saveRules" ref="saveFormRef" label-width="100px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="saveForm.username" :disabled="!!saveForm.id" placeholder="登录账号（新增时不可改）" class="glass-input" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="saveForm.password" show-password :placeholder="saveForm.id ? '留空表示不修改' : '6-32 位'" class="glass-input" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="saveForm.nickname" placeholder="显示名称" class="glass-input" />
        </el-form-item>
        <el-form-item label="角色" prop="roleCode">
          <el-select v-model="saveForm.roleCode" style="width:200px" class="glass-select">
            <el-option label="超级管理员（拥有全部权限，无需配置菜单）" value="ADMIN" />
            <el-option label="审核员（在账号菜单配置中单独分配权限）" value="AUDITOR" />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" v-if="saveForm.id && saveForm.username !== 'admin'">
          <el-switch v-model="statusSwitch" />
          <span style="margin-left:8px;color:var(--glass-text-muted)">{{ statusSwitch ? '启用' : '停用' }}</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="saveVisible = false" class="glass-btn">取消</el-button>
        <el-button type="primary" @click="submitSave" class="glass-btn-primary">确认保存</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 Dialog -->
    <el-dialog v-model="pwdVisible" title="重置密码" width="460px" class="glass-dialog">
      <el-form :model="pwdForm" :rules="pwdRules" ref="pwdFormRef" label-width="100px">
        <el-form-item label="用户">
          <el-tag class="glass-tag">{{ pwdRow?.username }} - {{ pwdRow?.nickname }}</el-tag>
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwdForm.newPassword" show-password maxlength="32" placeholder="6~32 位" class="glass-input" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPwd">
          <el-input v-model="pwdForm.confirmPwd" show-password maxlength="32" placeholder="请再次输入" class="glass-input" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdVisible = false" class="glass-btn">取消</el-button>
        <el-button type="primary" @click="submitResetPwd" class="glass-btn-primary">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { debounce } from '@/utils/debounce'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
// 管理员 CRUD 接口：列表/保存/重置密码/启停用/删除（@/api/admin.js）
import {
  getAdminList, saveAdmin, resetAdminPwd, setAdminStatus, deleteAdmin
} from '@/api/admin'

// 查询条件：page/size 为分页参数；keyword 模糊匹配用户名/昵称；roleCode 与 status 走下拉
const query = reactive({ page: 1, size: 10, keyword: '', roleCode: '', status: null })
const loading = ref(false)
const total = ref(0)
const tableData = ref([])

// ---------- 新增/编辑管理员弹窗状态 ----------
const saveVisible = ref(false)
const saveFormRef = ref(null)
const saveForm = reactive({ id: null, username: '', password: '', nickname: '', roleCode: 'AUDITOR' })
// statusSwitch 独立于 saveForm，是因为新增时默认启用、编辑时需要单独切换且不影响密码字段
const statusSwitch = ref(true)
const saveRules = {
  username: [{ required: true, message: '用户名必填', trigger: 'blur' }],
  nickname: [{ required: true, message: '昵称必填', trigger: 'blur' }],
  roleCode: [{ required: true, message: '请选择角色', trigger: 'change' }],
  // 密码校验：编辑时允许留空（表示不改密码），新增时最少 6 位
  password: [
    { validator: (r, v, cb) => {
      if (saveForm.id) cb()  // 编辑时可空
      else if (!v || v.length < 6) cb(new Error('新密码不少于6位'))
      else cb()
    }, trigger: 'blur' }
  ]
}

// ---------- 重置密码弹窗状态 ----------
const pwdVisible = ref(false)
const pwdRow = ref(null)
const pwdFormRef = ref(null)
const pwdForm = reactive({ newPassword: '', confirmPwd: '' })
// 两次密码一致性校验
const samePwd = (r, v, cb) => {
  if (v !== pwdForm.newPassword) cb(new Error('两次输入不一致'))
  else cb()
}
const pwdRules = {
  newPassword: [{ required: true, min: 6, max: 32, message: '6~32 位', trigger: 'blur' }],
  confirmPwd: [{ required: true, validator: samePwd, trigger: 'blur' }]
}

// 后端返回时间戳/ISO 串统一格式化为 'yyyy/M/d hh:mm:ss'
const formatTime = (t) => t ? new Date(t).toLocaleString('zh-CN', { hour12: false }) : ''

/** 拉取管理员分页列表：GET /admin/list，结果写入 tableData 与 total */
async function fetchList() {
  loading.value = true
  try {
    const res = await getAdminList(query)
    total.value = res.total || 0
    tableData.value = res.records || []
  } finally {
    loading.value = false
  }
}

/** 搜索：回到第 1 页再拉数据；size-change 触发时也是回到第 1 页 */
function handleSearch() { query.page = 1; fetchList() }

// 状态分段：'all' 是界面态，查询时换回 null
const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '启用', value: '1' },
  { label: '停用', value: '0' }
]

function handleStatus(value) {
  query.status = value === 'all' ? null : Number(value)
  handleSearch()
}

/** 操作菜单分发：把「⋯」下拉里的命令映射到原来的四个处理函数 */
function handleCommand(cmd, row) {
  if (cmd === 'edit') openSave(row)
  else if (cmd === 'pwd') openResetPwd(row)
  else if (cmd === 'toggle') handleToggleStatus(row)
  else if (cmd === 'delete') handleDelete(row)
}
/** 输入即搜：300ms 防抖，避免每敲一个字符就打一次接口 */
const debouncedSearch = debounce(handleSearch, 300)
/** 重置：清空筛选条件后重新拉取 */
function handleReset() {
  Object.assign(query, { page: 1, size: 10, keyword: '', roleCode: '', status: null })
  fetchList()
}

/** 打开新增/编辑弹窗：有 row 则回填，无 row 则按新增初始化（默认角色 AUDITOR、状态启用） */
function openSave(row) {
  if (row) {
    saveForm.id = row.id
    saveForm.username = row.username
    saveForm.password = ''
    saveForm.nickname = row.nickname
    saveForm.roleCode = row.roleCode
    statusSwitch.value = row.status === 1
  } else {
    saveForm.id = null
    saveForm.username = ''
    saveForm.password = ''
    saveForm.nickname = ''
    saveForm.roleCode = 'AUDITOR'
    statusSwitch.value = true
  }
  saveVisible.value = true
}

/** 弹窗关闭动画结束后清空表单，避免下次打开残留上次的 id/password */
function handleSaveClosed() {
  saveForm.id = null
  saveForm.username = ''
  saveForm.password = ''
}

/** 提交新增/编辑：POST /admin/save；编辑时密码为空则不传，由后端保留原密码 */
async function submitSave() {
  try {
    await saveFormRef.value.validate()
  } catch {
    return
  }
  const payload = {
    id: saveForm.id || undefined,
    username: saveForm.username,
    password: saveForm.id ? (saveForm.password || undefined) : saveForm.password,
    nickname: saveForm.nickname,
    roleCode: saveForm.roleCode,
    status: saveForm.id ? (statusSwitch.value ? 1 : 0) : 1  // 新增默认启用
  }
  await saveAdmin(payload)
  ElMessage.success(saveForm.id ? '已更新' : '新增成功')
  saveVisible.value = false
  fetchList()
}

/** 打开重置密码弹窗：记录当前行 row，清空两次密码输入 */
function openResetPwd(row) {
  pwdRow.value = row
  pwdForm.newPassword = ''
  pwdForm.confirmPwd = ''
  pwdVisible.value = true
}

/** 提交重置密码：PUT /admin/{id}/reset-pwd，仅传 newPassword */
async function submitResetPwd() {
  try {
    await pwdFormRef.value.validate()
  } catch {
    return
  }
  await resetAdminPwd(pwdRow.value.id, pwdForm.newPassword)
  ElMessage.success('密码重置成功')
  pwdVisible.value = false
}

/** 启/停用切换：PUT /admin/{id}/status，成功后直接在前端改 row.status 避免重拉整表 */
async function handleToggleStatus(row) {
  const target = row.status === 1 ? 0 : 1
  await setAdminStatus(row.id, target)
  row.status = target
  ElMessage.success(target === 1 ? '已启用' : '已停用')
}

/** 删除：DELETE /admin/{id}，二次确认后重拉列表 */
async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除管理员「${row.username}」？不可恢复。`, '危险操作', { type: 'error' })
  await deleteAdmin(row.id)
  ElMessage.success('已删除')
  fetchList()
}

// 页面首次进入即拉取第一页数据
onMounted(fetchList)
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

.search-input { flex: 1; max-width: 360px; }
.role-select { width: 150px; }
.spacer { flex: 1; }

.seg {
  display: inline-flex;
  padding: 2px;
  background: rgba(16, 24, 40, .05);
  border-radius: var(--radius-sm);
}

.seg-btn {
  height: 30px;
  padding: 0 12px;
  border: none;
  background: transparent;
  border-radius: 4px;
  color: var(--text-2);
  font-size: 13px;
  cursor: pointer;
  transition: background .15s, color .15s;
}

.seg-btn:hover { color: var(--text); }

.seg-btn.on {
  background: var(--surface-solid);
  color: var(--text);
  font-weight: 600;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .08);
}

/* ---------- 列表 ---------- */
.list-card { overflow: hidden; }
.list-card :deep(.el-card__body) { padding: 0; }

.list-head,
.row {
  display: grid;
  grid-template-columns: minmax(200px, 2fr) 140px 100px 180px 180px 48px;
  align-items: center;
  gap: 16px;
  padding: 0 18px;
}

.list-head {
  height: 38px;
  font-size: 12px;
  font-weight: 600;
  letter-spacing: .3px;
  color: var(--text-3);
  border-bottom: 1px solid var(--line-solid);
}

.row {
  min-height: 62px;
  padding-top: 10px;
  padding-bottom: 10px;
  border-bottom: 1px solid rgba(16, 24, 40, .05);
}

.row:last-child { border-bottom: none; }
.row:hover { background: var(--accent-soft); }

.who { display: flex; align-items: center; gap: 12px; min-width: 0; }

.avatar {
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 8px;
  background: var(--accent-soft);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-weight: 650;
  font-size: 13px;
}

.who-text { min-width: 0; }
.t1, .t2 { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.t1 { font-weight: 600; color: var(--text); }
.t2 { font-size: 12.5px; color: var(--text-3); }

.meta {
  font-size: 13px;
  color: var(--text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.num { font-variant-numeric: tabular-nums; }

/* 角色：超管用强调色，审核员用常规灰，不再用彩色标签 */
.role { color: var(--text-2); font-size: 13px; }
.role.admin { color: var(--accent); font-weight: 600; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }

.right { text-align: right; }

.more {
  width: 28px;
  height: 28px;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-3);
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
}

.more:hover { background: var(--surface-2); color: var(--text); }

.empty {
  padding: 48px 0;
  text-align: center;
  color: var(--text-3);
  font-size: 13px;
}

.pager {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  padding: 12px 18px;
  border-top: 1px solid var(--line-solid);
}

@media (max-width: 1100px) {
  .list-head, .row {
    grid-template-columns: minmax(180px, 2fr) 100px 160px 48px;
  }
  .list-head > :nth-child(2),
  .row > :nth-child(2),
  .list-head > :nth-child(5),
  .row > :nth-child(5) {
    display: none;
  }
}
</style>
