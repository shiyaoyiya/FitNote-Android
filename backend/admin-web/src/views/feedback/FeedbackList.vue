<!--
 * ============================================================
 * 页面：反馈列表（用户反馈管理）
 * 路由：/feedback/list（后端菜单表下发，侧边栏"反馈管理 → 反馈列表"）
 * 职责：分页查看小程序端用户提交的反馈（产品建议/Bug/数据问题等）；
 *       按状态机（0待处理/1处理中/2已解决/3已拒绝）筛选；
 *       抽屉内查看反馈详情（含截图）并提交处理结果（处理状态 + 回复文案），
 *       回复文案用户在小程序端可见。
 * 数据流：
 *   GET /admin/feedback/page            分页查询（keyword/status/category）
 *   GET /admin/feedback/{id}            查看反馈详情（含 screenshotUrls 截图串）
 *   PUT /admin/feedback/{id}/handle    提交处理：{toStatus, reply}
 *   按钮显隐受 v-hasPerm="'feedback:handle'" 控制；已完结(2/3)反馈禁止再改。
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：标题搜索 + 状态分段 + 分类下拉 + 重置（吸顶，不是卡片） -->
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索反馈标题"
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
      <el-select v-model="query.category" clearable placeholder="全部分类" class="cat-select">
        <el-option label="产品建议" :value="1" />
        <el-option label="Bug 反馈" :value="2" />
        <el-option label="数据问题" :value="3" />
        <el-option label="其他" :value="4" />
      </el-select>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <!-- 列表：9 列宽表改为两行式列表行，点击整行打开处理抽屉 -->
    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>反馈</div>
        <div>分类</div>
        <div>状态</div>
        <div>处理人</div>
        <div>提交时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的反馈</div>

        <div
          v-for="row in tableData"
          :key="row.id"
          class="row clickable"
          @click="openDetail(row.id)"
        >
          <div class="who">
            <div class="avatar">
              <img v-if="row.userAvatar" :src="row.userAvatar" alt="" />
              <span v-else>{{ (row.userName || 'U').charAt(0) }}</span>
            </div>
            <div class="who-text">
              <div class="t1">{{ row.title }}</div>
              <div class="t2">{{ row.userName || '用户#' + row.userId }} · #{{ row.id }}</div>
            </div>
          </div>

          <div class="meta">{{ row.categoryText || '—' }}</div>

          <div>
            <span class="dot" :class="statusClass(row.status)">
              <i></i>{{ statusText(row.status) }}
            </span>
          </div>

          <div class="meta">{{ row.handlerAdminName || '—' }}</div>
          <div class="meta num">{{ formatTime(row.createTime) }}</div>

          <div class="right">
            <button class="more" type="button">处理</button>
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

    <!-- 详情抽屉：上半部分展示反馈原文+截图预览，下半部分是处理面板；
         canHandle 为 false 时（已解决/已拒绝）隐藏处理表单 -->
    <el-drawer v-model="drawerVisible" title="反馈详情" size="55%" class="glass-dialog">
      <div v-loading="detailLoading" class="detail-box">
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="反馈编号">#{{ detail.id }}</el-descriptions-item>
            <el-descriptions-item label="分类">{{ detail.categoryText }}</el-descriptions-item>
            <el-descriptions-item label="用户">
              <div style="display:flex;align-items:center;gap:6px">
                <el-avatar :size="24" :src="detail.userAvatar">{{ (detail.userName || 'U').charAt(0) }}</el-avatar>
                <span>{{ detail.userName || '用户#' + detail.userId }}</span>
              </div>
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag v-if="detail.status === 0" type="warning" class="glass-tag">待处理</el-tag>
              <el-tag v-else-if="detail.status === 1" type="primary" class="glass-tag">处理中</el-tag>
              <el-tag v-else-if="detail.status === 2" type="success" class="glass-tag">已解决</el-tag>
              <el-tag v-else type="danger" class="glass-tag">已拒绝</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间" :span="2">{{ formatTime(detail.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="标题" :span="2">{{ detail.title }}</el-descriptions-item>
            <el-descriptions-item label="内容" :span="2">
              <div class="content-box">{{ detail.content }}</div>
            </el-descriptions-item>
            <el-descriptions-item v-if="detail.screenshotUrls" label="截图" :span="2">
              <el-image
                v-for="(u, i) in splitUrls(detail.screenshotUrls)"
                :key="i"
                :src="u"
                :preview-src-list="splitUrls(detail.screenshotUrls)"
                :initial-index="i"
                fit="cover"
                style="width:80px;height:80px;margin-right:8px;border:1px solid #eee;border-radius:4px"
              />
            </el-descriptions-item>
          </el-descriptions>

          <el-divider content-position="left">处理信息</el-divider>

          <el-descriptions :column="2" border size="small" v-if="detail.status !== 0">
            <el-descriptions-item label="处理人">{{ detail.handlerAdminName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="处理时间">{{ formatTime(detail.handleTime) }}</el-descriptions-item>
            <el-descriptions-item label="处理回复" :span="2">
              <div class="content-box">{{ detail.handleReply }}</div>
            </el-descriptions-item>
          </el-descriptions>

          <!-- 处理面板 -->
          <div v-if="canHandle" class="handle-panel">
            <el-divider content-position="left">处理操作</el-divider>
            <el-form :model="handleForm" :rules="handleRules" ref="handleFormRef" label-width="90px">
              <el-form-item label="处理状态" prop="toStatus">
                <el-radio-group v-model="handleForm.toStatus">
                  <el-radio v-if="detail.status === 0" :value="1">标记为处理中</el-radio>
                  <el-radio :value="2">标记为已解决</el-radio>
                  <el-radio :value="3">标记为已拒绝</el-radio>
                </el-radio-group>
              </el-form-item>
              <el-form-item label="处理回复" prop="reply">
                <el-input
                  v-model="handleForm.reply"
                  type="textarea"
                  :rows="4"
                  placeholder="请输入回复（用户可在小程序端查看）"
                  class="glass-input"
                />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" v-hasPerm="'feedback:handle'" class="glass-btn-primary" @click="submitHandle">提交处理</el-button>
              </el-form-item>
            </el-form>
          </div>
          <el-alert v-else type="info" :closable="false" title="该反馈已完成处理，不可再变更。" />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { reactive, ref, computed, onMounted } from 'vue'
import { debounce } from '@/utils/debounce'
import { Search, Refresh } from '@element-plus/icons-vue'
// 反馈分页/详情/处理接口（@/api/feedback.js）
import { getFeedbackPage, getFeedbackDetail, handleFeedback } from '@/api/feedback'

// 查询条件：keyword 标题模糊；status 状态机；category 分类；userId 预留给用户画像页跳转带参
const query = reactive({ page: 1, size: 10, keyword: '', status: null, category: null, userId: null })
const loading = ref(false)
const total = ref(0)
const tableData = ref([])

// ---------- 详情抽屉 ----------
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)   // 当前打开的反馈详情对象

// ---------- 处理表单 ----------
const handleFormRef = ref(null)
// toStatus：1处理中/2已解决/3已拒绝；默认 2 已解决，回复需 >=5 字
const handleForm = reactive({ toStatus: 2, reply: '' })
const handleRules = {
  toStatus: [{ required: true, message: '请选择处理状态', trigger: 'change' }],
  reply: [{ required: true, min: 5, message: '回复不少于5字', trigger: 'blur' }]
}

/**
 * 是否允许处理：仅"待处理(0)"和"处理中(1)"的反馈可继续变更状态；
 * 已解决/已拒绝的反馈只读，防止运营反复修改处理结果。
 */
const canHandle = computed(() => {
  if (!detail.value) return false
  return detail.value.status === 0 || detail.value.status === 1
})

const formatTime = (t) => t ? new Date(t).toLocaleString('zh-CN', { hour12: false }) : ''
// screenshotUrls 后端用逗号/空格拼接的多图 URL，这里切开后逐张渲染 el-image 预览
const splitUrls = (s) => !s ? [] : s.split(/[,\s]+/).filter(x => x.length)

/** 拉取反馈分页：GET /admin/feedback/page */
async function fetchList() {
  loading.value = true
  try {
    const res = await getFeedbackPage(query)
    total.value = res.total || 0
    tableData.value = res.records || []
  } finally {
    loading.value = false
  }
}

function handleSearch() { query.page = 1; fetchList() }

// 状态分段：'all' 是界面态，查询时换回 null
const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '待处理', value: '0' },
  { label: '处理中', value: '1' },
  { label: '已解决', value: '2' },
  { label: '已拒绝', value: '3' }
]

function handleStatus(value) {
  query.status = value === 'all' ? null : Number(value)
  handleSearch()
}

// 状态机 0待处理/1处理中/2已解决/3已拒绝：文字 + 圆点，不再用彩色标签
function statusText(s) {
  if (s === 0) return '待处理'
  if (s === 1) return '处理中'
  if (s === 2) return '已解决'
  return '已拒绝'
}

function statusClass(s) {
  if (s === 2) return 'ok'
  if (s === 3) return 'no'
  if (s === 1) return 'busy'
  return ''
}
/** 输入即搜：300ms 防抖，避免每敲一个字符就打一次接口 */
const debouncedSearch = debounce(handleSearch, 300)
function handleReset() {
  Object.assign(query, { page: 1, size: 10, keyword: '', status: null, category: null, userId: null })
  fetchList()
}

/** 打开详情抽屉：先开抽屉 + loading，再拉详情；同时重置处理表单 */
async function openDetail(id) {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  handleForm.toStatus = 2
  handleForm.reply = ''
  try {
    detail.value = await getFeedbackDetail(id)
  } finally {
    detailLoading.value = false
  }
}

/** 提交处理：PUT /admin/feedback/{id}/handle，成功后关抽屉并重拉列表 */
async function submitHandle() {
  try {
    await handleFormRef.value.validate()
  } catch {
    return
  }
  await handleFeedback(detail.value.id, {
    toStatus: handleForm.toStatus,
    reply: handleForm.reply
  })
  ElMessage.success('处理成功')
  drawerVisible.value = false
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
.cat-select { width: 140px; }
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
  grid-template-columns: minmax(240px, 2.4fr) 120px 110px 130px 180px 64px;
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
.row.clickable { cursor: pointer; }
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
  overflow: hidden;
}

.avatar img { width: 100%; height: 100%; object-fit: cover; }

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
.right { text-align: right; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }
.dot.busy i { background: var(--accent); }

/* 行尾的「处理」动作按钮：轻描边，不抢主信息 */
.more {
  height: 28px;
  padding: 0 12px;
  border: 1px solid var(--line-solid);
  border-radius: var(--radius-sm);
  background: var(--surface-solid);
  color: var(--text-2);
  font-size: 12.5px;
  cursor: pointer;
}

.more:hover { border-color: var(--accent); color: var(--accent); }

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

.detail-box { padding: 4px; }
.content-box { white-space: pre-wrap; line-height: 1.6; max-height: 240px; overflow: auto; }
.handle-panel { margin-top: 8px; }

@media (max-width: 1100px) {
  .list-head, .row {
    grid-template-columns: minmax(200px, 2fr) 110px 160px 64px;
  }
  .list-head > :nth-child(2),
  .row > :nth-child(2),
  .list-head > :nth-child(4),
  .row > :nth-child(4) {
    display: none;
  }
}
</style>
