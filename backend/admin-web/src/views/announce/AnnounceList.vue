<!--
 * ============================================================
 * 页面：公告列表（公告管理）
 * 路由：/announce/list（后端菜单表下发，侧边栏"公告管理 → 公告列表"）
 * 职责：分页查询站内公告；支持按标题关键词、状态(草稿/已发布/已撤回)、类型筛选；
 *       新增/编辑公告（抽屉表单），可"保存草稿"或"立即发布"；
 *       列表行内支持发布、撤回、删除操作。
 * 数据流：
 *   GET  /admin/announce/page                 分页查询（含 keyword/status/type）
 *   POST /admin/announce                      新增/编辑，body.action=1 立即发布 / =0 存草稿
 *   PUT  /admin/announce/{id}/publish         单独发布
 *   PUT  /admin/announce/{id}/withdraw        撤回（小程序端用户不再可见）
 *   DELETE /admin/announce/{id}               删除（不可恢复）
 *   按钮显隐受 v-hasPerm="'announce:publish'" 控制。
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：标题搜索 + 状态分段 + 类型下拉 + 重置 + 新增（吸顶，不是卡片） -->
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索公告标题"
        clearable
        class="search-input"
        :prefix-icon="Search"
        @input="debouncedSearch"
        @keyup.enter="handleSearch"
      />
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
      <el-select v-model="query.type" clearable placeholder="全部类型" class="type-select">
        <el-option label="系统公告" :value="1" />
        <el-option label="活动通知" :value="2" />
        <el-option label="版本更新" :value="3" />
      </el-select>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button type="primary" :icon="Plus" v-hasPerm="'announce:publish'" @click="openEdit()">新增公告</el-button>
    </div>

    <!-- 列表：9 列宽表改为两行式列表行，标题为主信息，置顶/状态用圆点与文字 -->
    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>公告</div>
        <div>类型</div>
        <div>状态</div>
        <div class="right">浏览量</div>
        <div>发布时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的公告</div>

        <div v-for="row in tableData" :key="row.id" class="row">
          <div class="who-text">
            <div class="t1">
              <span v-if="row.priority === 1" class="pin">置顶</span>{{ row.title }}
            </div>
            <div class="t2">#{{ row.id }} · 发布人 {{ row.publishAdminName || '—' }}</div>
          </div>

          <div class="meta">{{ row.typeText || '—' }}</div>

          <div>
            <span class="dot" :class="statusClass(row.status)">
              <i></i>{{ statusText(row.status) }}
            </span>
          </div>

          <div class="right num meta">{{ row.viewCount ?? 0 }}</div>
          <div class="meta num">{{ row.publishTime ? formatTime(row.publishTime) : '未发布' }}</div>

          <div class="right">
            <el-dropdown trigger="click" @command="cmd => handleCommand(cmd, row)">
              <button class="more" type="button">⋯</button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="edit">编辑</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status !== 1"
                    command="publish"
                    v-hasPerm="'announce:publish'"
                  >发布</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 1"
                    command="withdraw"
                    v-hasPerm="'announce:publish'"
                  >撤回</el-dropdown-item>
                  <el-dropdown-item command="delete" divided v-hasPerm="'announce:publish'">删除</el-dropdown-item>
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

    <!-- 新增/编辑抽屉：底部两个提交按钮，分别对应 action=0 存草稿 / action=1 立即发布 -->
    <el-drawer v-model="drawerVisible" :title="form.id ? '编辑公告' : '新增公告'" size="45%" class="glass-dialog">
      <el-form :model="form" :rules="rules" ref="formRef" label-width="90px" class="form-box">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="200" show-word-limit placeholder="公告标题" class="glass-input" />
        </el-form-item>
        <el-form-item label="类型" prop="type">
          <el-radio-group v-model="form.type">
            <el-radio :value="1">系统公告</el-radio>
            <el-radio :value="2">活动通知</el-radio>
            <el-radio :value="3">版本更新</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="是否置顶">
          <el-switch v-model="prioritySwitch" />
        </el-form-item>
        <el-form-item label="内容" prop="content">
          <el-input
            v-model="form.content"
            type="textarea"
            :rows="10"
            placeholder="公告内容（支持换行）"
            class="glass-input"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="drawerVisible = false" class="glass-btn">取消</el-button>
        <el-button type="info" v-hasPerm="'announce:publish'" class="glass-btn" @click="submitForm(0)">保存草稿</el-button>
        <el-button type="primary" v-hasPerm="'announce:publish'" class="glass-btn-primary" @click="submitForm(1)">立即发布</el-button>
      </template>
    </el-drawer>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted } from 'vue'
import { debounce } from '@/utils/debounce'
import { Search, Refresh, Plus } from '@element-plus/icons-vue'
// 公告 CRUD + 发布/撤回接口（@/api/announce.js）
import {
  getAnnouncePage, saveAnnounce, publishAnnounce, withdrawAnnounce, deleteAnnounce
} from '@/api/announce'

// 查询条件：keyword 标题模糊；status 0草稿/1已发布/2已撤回；type 1系统/2活动/3版本
const query = reactive({ page: 1, size: 10, keyword: '', status: null, type: null })
const loading = ref(false)
const total = ref(0)
const tableData = ref([])

// ---------- 新增/编辑抽屉表单 ----------
const drawerVisible = ref(false)
const formRef = ref(null)
// form.action 由抽屉底部两个按钮在提交时分别传入 0/1，不直接绑在表单上
const form = reactive({ id: null, title: '', content: '', type: 1, action: 0 })
// 置顶开关独立于 form，因为后端字段 priority=1 置顶，用 switch 切换更直观
const prioritySwitch = ref(false)
const rules = {
  title: [{ required: true, message: '请输入标题', trigger: 'blur' }],
  content: [{ required: true, message: '请输入内容', trigger: 'blur' }]
}

const formatTime = (t) => t ? new Date(t).toLocaleString('zh-CN', { hour12: false }) : ''

/** 拉取公告分页：GET /admin/announce/page */
async function fetchList() {
  loading.value = true
  try {
    const res = await getAnnouncePage(query)
    total.value = res.total || 0
    tableData.value = res.records || []
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

// 状态分段：'all' 是界面态，查询时换回 null
const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '草稿', value: '0' },
  { label: '已发布', value: '1' },
  { label: '已撤回', value: '2' }
]

function handleStatus(value) {
  query.status = value === 'all' ? null : Number(value)
  handleSearch()
}

// 状态机 0草稿/1已发布/2已撤回：文字 + 圆点，不再用彩色标签
function statusText(s) {
  if (s === 0) return '草稿'
  if (s === 1) return '已发布'
  return '已撤回'
}

function statusClass(s) {
  if (s === 1) return 'ok'
  if (s === 2) return 'no'
  return ''
}

/** 操作菜单分发：把「⋯」下拉里的命令映射到原来的处理函数 */
function handleCommand(cmd, row) {
  if (cmd === 'edit') openEdit(row)
  else if (cmd === 'publish') handlePublish(row.id)
  else if (cmd === 'withdraw') handleWithdraw(row.id)
  else if (cmd === 'delete') handleDelete(row.id)
}

/** 输入即搜：300ms 防抖，避免每敲一个字符就打一次接口 */
const debouncedSearch = debounce(handleSearch, 300)

function handleReset() {
  Object.assign(query, { page: 1, size: 10, keyword: '', status: null, type: null })
  fetchList()
}

/** 打开新增/编辑抽屉：有 row 回填并把 priority 转成 boolean 开关状态 */
function openEdit(row) {
  if (row) {
    form.id = row.id
    form.title = row.title
    form.content = row.content
    form.type = row.type || 1
    prioritySwitch.value = row.priority === 1
  } else {
    form.id = null
    form.title = ''
    form.content = ''
    form.type = 1
    prioritySwitch.value = false
  }
  drawerVisible.value = true
}

/**
 * 提交保存：POST /admin/announce
 * @param {number} action  0=存草稿，1=立即发布；与表单 id 配合决定后端走"新增草稿/发布/编辑草稿/编辑后发布"分支
 */
async function submitForm(action) {
  try {
    await formRef.value.validate()
  } catch {
    return
  }
  const payload = {
    id: form.id || undefined,
    title: form.title,
    content: form.content,
    type: form.type,
    priority: prioritySwitch.value ? 1 : 0,
    action
  }
  await saveAnnounce(payload)
  ElMessage.success(action === 1 ? '发布成功' : '已保存为草稿')
  drawerVisible.value = false
  fetchList()
}

/** 发布草稿：PUT /admin/announce/{id}/publish */
async function handlePublish(id) {
  await ElMessageBox.confirm('确认发布此公告？', '提示', { type: 'warning' })
  await publishAnnounce(id)
  ElMessage.success('发布成功')
  fetchList()
}

/** 撤回：PUT /admin/announce/{id}/withdraw，小程序端用户立即不可见 */
async function handleWithdraw(id) {
  await ElMessageBox.confirm('确认撤回此公告？小程序端用户将不再可见。', '提示', { type: 'warning' })
  await withdrawAnnounce(id)
  ElMessage.success('已撤回')
  fetchList()
}

/** 删除：DELETE /admin/announce/{id}，二次确认后重拉 */
async function handleDelete(id) {
  await ElMessageBox.confirm('确认删除此公告？（不可恢复）', '危险操作', { type: 'error' })
  await deleteAnnounce(id)
  ElMessage.success('已删除')
  fetchList()
}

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
.type-select { width: 140px; }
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
  grid-template-columns: minmax(240px, 2.4fr) 120px 110px 90px 180px 48px;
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

.who-text { min-width: 0; }
.t1, .t2 { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.t1 { font-weight: 600; color: var(--text); }
.t2 { font-size: 12.5px; color: var(--text-3); }

/* 置顶标记：标题前的小标签，只在置顶时出现 */
.pin {
  display: inline-block;
  margin-right: 8px;
  padding: 0 6px;
  height: 20px;
  line-height: 20px;
  font-size: 11px;
  font-weight: 600;
  border-radius: 4px;
  background: var(--accent-soft);
  color: var(--accent);
  vertical-align: 1px;
}

.meta {
  font-size: 13px;
  color: var(--text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.num { font-variant-numeric: tabular-nums; }
.right { text-align: right; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }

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

.form-box { padding: 8px; }

@media (max-width: 1100px) {
  .list-head, .row {
    grid-template-columns: minmax(200px, 2fr) 110px 160px 48px;
  }
  .list-head > :nth-child(2),
  .row > :nth-child(2),
  .list-head > :nth-child(4),
  .row > :nth-child(4) {
    display: none;
  }
}
</style>
