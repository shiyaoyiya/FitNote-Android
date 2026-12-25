<!--
 * ============================================================
 * 页面：模板审核管理（TemplateAudit）
 * 路由：/template/audit（侧边栏"模板广场"目录下的"审核管理"菜单，
 *       权限标识 template:audit）
 * 职责：审核 C 端用户分享上来的训练模板——
 *       顶部 Tab 按审核状态筛选（全部/待审核/已通过/已驳回）；
 *       列表里对待审核模板执行"通过"或"驳回"（驳回必填原因，不限字数）；
 *       "查看详情"弹窗完整预览模板封面、统计、标签、动作清单与原始 JSON 数据。
 * 审核状态机：0 待审核 --通过--> 1 已通过（进入广场对用户可见）
 *                       \--驳回--> 2 已驳回（带 rejectReason，用户可在 C 端看到原因）
 * 数据流：
 *   GET /admin/template/audit/page      审核分页列表（status 筛选：undefined=全部）
 *   GET /admin/template/audit/{id}      审核详情（含 templateData 原始数据）
 *   PUT /admin/template/audit/{id}      审核操作：{status:1} 通过 / {status:2, rejectReason} 驳回
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：状态分段（全部/待审核/已通过/已驳回），切换即按 status 重新拉列表 -->
    <div class="toolbar">
      <div class="seg">
        <button
          v-for="opt in statusOptions"
          :key="opt.value"
          type="button"
          class="seg-btn"
          :class="{ on: activeTab === opt.value }"
          @click="handleTabChange(opt.value)"
        >{{ opt.label }}</button>
      </div>
      <span class="spacer"></span>
      <span class="hint">待审核的模板可点右侧按钮直接通过或驳回</span>
    </div>

    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>模板</div>
        <div>状态</div>
        <div class="right">动作数</div>
        <div>提交时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的模板</div>

        <div
          v-for="row in tableData"
          :key="row.id"
          class="row clickable"
          @click="openDetail(row)"
        >
          <div class="who">
            <div class="cover" :style="{ background: row.coverColor || '#379bff' }"></div>
            <div class="who-text">
              <div class="t1">{{ row.name || '—' }}</div>
              <div class="t2">分享人 {{ row.userName || '—' }} · #{{ row.id }}</div>
            </div>
          </div>

          <div>
            <span class="dot" :class="statusClass(row.status)">
              <i></i>{{ statusText(row.status) }}
            </span>
          </div>

          <div class="right num meta">{{ row.actionCount ?? 0 }}</div>
          <div class="meta num">{{ formatTime(row.createTime) }}</div>

          <div class="right" @click.stop>
            <el-dropdown trigger="click" @command="cmd => handleCommand(cmd, row)">
              <button class="more" type="button">⋯</button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="detail">查看详情</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 0"
                    command="pass"
                    v-hasPerm="'template:audit'"
                  >通过</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 0"
                    command="reject"
                    divided
                    v-hasPerm="'template:audit'"
                  >驳回</el-dropdown-item>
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

    <!-- 详情弹窗 -->
    <el-dialog v-model="drawerVisible" title="" width="640px" class="detail-dialog glass-dialog" :show-close="false" align-center>
      <div v-loading="detailLoading" class="detail-content">
        <!-- 渐变封面区 -->
        <div class="detail-cover" :style="{ background: `linear-gradient(135deg, ${detail?.coverColor || '#379bff'}, ${detail?.coverColor || '#379bff'}dd)` }">
          <text class="detail-cover-icon">📋</text>
          <view class="detail-cover-info">
            <text class="detail-cover-name">{{ detail?.name }}</text>
            <text class="detail-cover-author">分享人：{{ detail?.userName || '-' }}</text>
          </view>
          <el-tag :type="statusTagType(detail?.status)" class="detail-status-tag">{{ statusText(detail?.status) }}</el-tag>
          <text class="detail-close-btn" @click="drawerVisible = false">×</text>
        </div>

        <div class="detail-body" v-if="detail">
          <!-- 统计卡片 -->
          <div class="detail-stats-row">
            <div class="detail-stat-card">
              <text class="detail-stat-num">{{ detail.actionCount ?? 0 }}</text>
              <text class="detail-stat-label">动作数</text>
            </div>
            <div class="detail-stat-card">
              <text class="detail-stat-num">{{ detail.totalSets ?? 0 }}</text>
              <text class="detail-stat-label">总组数</text>
            </div>
            <div class="detail-stat-card" v-if="detail.viewCount != null">
              <text class="detail-stat-num">{{ detail.viewCount }}</text>
              <text class="detail-stat-label">浏览数</text>
            </div>
            <div class="detail-stat-card" v-if="detail.collectCount != null">
              <text class="detail-stat-num">{{ detail.collectCount }}</text>
              <text class="detail-stat-label">收藏数</text>
            </div>
            <div class="detail-stat-card" v-if="detail.downloadCount != null">
              <text class="detail-stat-num">{{ detail.downloadCount }}</text>
              <text class="detail-stat-label">下载数</text>
            </div>
          </div>

          <!-- 封面色 + 标签 -->
          <div class="detail-row">
            <text class="detail-row-label">封面色</text>
            <div class="color-block" :style="{ background: detail.coverColor || '#ccc' }">{{ detail.coverColor || '-' }}</div>
          </div>
          <div class="detail-row" v-if="detail.tags?.length">
            <text class="detail-row-label">标签</text>
            <div class="detail-tags">
              <el-tag
                v-for="t in detail.tags"
                :key="t.id"
                :color="t.color"
                style="margin-right:6px;color:#fff;border:none;"
                size="small"
                class="glass-tag"
              >{{ t.name }}</el-tag>
            </div>
          </div>

          <!-- 描述 -->
          <div class="detail-row" v-if="detail.description">
            <text class="detail-row-label">描述</text>
            <text class="detail-desc-text">{{ detail.description }}</text>
          </div>

          <!-- 驳回原因 -->
          <div class="detail-row" v-if="detail.status === 2 && detail.rejectReason">
            <text class="detail-row-label" style="color:#f56c6c">驳回原因</text>
            <text class="detail-desc-text" style="color:#f56c6c">{{ detail.rejectReason }}</text>
          </div>

          <!-- 动作清单 -->
          <div class="detail-section-title">动作清单</div>
          <div class="detail-action-list">
            <div v-for="(a, i) in parsedActions" :key="i" class="detail-action-row">
              <text class="detail-action-index">{{ i + 1 }}</text>
              <text class="detail-action-name">{{ a.name }}</text>
              <text class="detail-action-sets">{{ a.sets }} 组</text>
            </div>
            <div v-if="!parsedActions.length" class="detail-empty-text">暂无动作数据</div>
          </div>

          <!-- 模板数据预览 -->
          <div class="detail-section-title">模板数据 (JSON)</div>
          <pre class="data-pre">{{ prettyData }}</pre>
        </div>
      </div>
    </el-dialog>

    <!-- 驳回弹窗 -->
    <el-dialog v-model="rejectVisible" title="驳回模板" width="500px" class="glass-dialog">
      <el-form ref="rejectFormRef" :model="rejectForm" :rules="rejectRules" label-position="top">
        <el-form-item label="驳回原因" prop="rejectReason">
          <el-input
            v-model="rejectForm.rejectReason"
            type="textarea"
            :rows="4"
            placeholder="请填写驳回原因（用户端会展示该原因）"
            class="glass-input"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false" class="glass-btn">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="confirmReject" class="glass-btn">确认驳回</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { getAuditList, getAuditDetail, auditTemplate } from '@/api/template'
// 接口汇总（api/template.js 封装）：
//   GET  /admin/template/audit/page   审核分页（status 筛选：undefined=全部,0待审,1通过,2驳回）
//   GET  /admin/template/audit/{id}   审核详情（含 templateData，供弹窗预览）
//   PUT  /admin/template/audit/{id}   审核操作：status=1 通过 / status=2 驳回（rejectReason 必填）

// ===== 列表状态 =====
const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const activeTab = ref('all')   // 当前选中的状态 Tab

// 查询参数：status 随 Tab 变化（all 时为 undefined=不传，后端返回全部）
const query = reactive({
  status: undefined,
  page: 1,
  size: 10
})

// ===== 模板详情弹窗 =====
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

/** templateData（JSON 字符串）美化缩进后在弹窗底部展示；解析失败原样回显 */
const prettyData = computed(() => {
  if (!detail.value?.templateData) return '-'
  try {
    return JSON.stringify(JSON.parse(detail.value.templateData), null, 2)
  } catch (e) {
    return detail.value.templateData
  }
})

/** 从 templateData 解析动作清单：兼容两种历史格式——
 *  ① actions 字符串数组 + actionSets 映射组数；② actions 对象数组 {name, sets} */
const parsedActions = computed(() => {
  if (!detail.value?.templateData) return []
  try {
    const data = typeof detail.value.templateData === 'string'
      ? JSON.parse(detail.value.templateData)
      : detail.value.templateData
    const acts = data?.actions || data?.actionList || []
    if (!Array.isArray(acts)) return []
    const setsMap = data?.actionSets || {}
    return acts.map((a, i) => {
      if (typeof a === 'string') {
        return { name: a || ('动作' + (i + 1)), sets: Number(setsMap[a]) || 0 }
      }
      if (a && typeof a === 'object') {
        return { name: a.name || a.actionName || ('动作' + (i + 1)), sets: Number(a.sets) || 0 }
      }
      return { name: '动作' + (i + 1), sets: 0 }
    })
  } catch (e) {
    return []
  }
})

// ===== 驳回弹窗 =====
const rejectVisible = ref(false)
const rejectFormRef = ref(null)
const submitting = ref(false)
const rejectForm = reactive({ id: null, rejectReason: '' })
// 驳回原因必填（与后端校验一致，用户端会展示该原因）；字数不设限制
const rejectRules = {
  rejectReason: [
    { required: true, whitespace: true, message: '驳回原因必填', trigger: 'blur' }
  ]
}

/** 审核状态文案：0待审核 1已通过 2已驳回 */
function statusText(s) {
  if (s === 0) return '待审核'
  if (s === 1) return '已通过'
  if (s === 2) return '已驳回'
  return '-'
}
/** 审核状态 -> el-tag 主题色 */
function statusTagType(s) {
  if (s === 0) return 'warning'
  if (s === 1) return 'success'
  if (s === 2) return 'danger'
  return 'info'
}

/** 状态分段选项：value 与 activeTab 一致（all 不传 status） */
const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '待审核', value: '0' },
  { label: '已通过', value: '1' },
  { label: '已驳回', value: '2' }
]

/** 列表行的状态圆点配色：待审核用强调色，通过绿，驳回红 */
function statusClass(s) {
  if (s === 0) return 'busy'
  if (s === 1) return 'ok'
  if (s === 2) return 'no'
  return ''
}

/** 操作菜单分发：把「⋯」下拉里的命令映射到原来的处理函数 */
function handleCommand(cmd, row) {
  if (cmd === 'detail') openDetail(row)
  else if (cmd === 'pass') handlePass(row)
  else if (cmd === 'reject') openReject(row)
}

/** 时间字符串截取到分钟 */
function formatTime(t) {
  return t?.replace('T', ' ').slice(0, 16) || '-'
}

/** 切换状态分段：all 不传 status，其余转成数字；回到第 1 页重新拉列表 */
function handleTabChange(name) {
  activeTab.value = name
  query.status = name === 'all' ? undefined : Number(name)
  query.page = 1
  fetchList()
}

/** 拉取审核分页列表：GET /admin/template/audit/page */
async function fetchList() {
  loading.value = true
  try {
    const res = await getAuditList({ ...query })
    tableData.value = res?.records || []
    total.value = res?.total || 0
  } catch (e) {
    // 错误已在 request 拦截器中提示
  } finally {
    loading.value = false
  }
}

/** 搜索/翻页容量变化：回到第 1 页 */
function handleSearch() {
  query.page = 1
  fetchList()
}

/** 打开详情弹窗：GET /admin/template/audit/{id} 拉完整模板数据 */
async function openDetail(row) {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getAuditDetail(row.id)
  } catch (e) {
    // ignore
  } finally {
    detailLoading.value = false
  }
}

/** 审核通过：确认后 PUT .../audit/{id} {status:1}，成功刷新列表（该模板随即进入广场） */
async function handlePass(row) {
  try {
    await ElMessageBox.confirm(`确定通过模板「${row.name || row.id}」的审核吗？`, '审核通过', { type: 'success' })
    await auditTemplate(row.id, { status: 1 })
    ElMessage.success('已通过')
    fetchList()
  } catch (e) {
    // 取消确认框静默返回
    if (e === 'cancel' || e?.toString?.().includes('cancel')) return
  }
}

/** 打开驳回弹窗，清空上次原因 */
function openReject(row) {
  rejectForm.id = row.id
  rejectForm.rejectReason = ''
  rejectVisible.value = true
}

/** 确认驳回：先过表单校验，再 PUT .../audit/{id} {status:2, rejectReason}，成功刷新列表 */
async function confirmReject() {
  await rejectFormRef.value.validate()
  submitting.value = true
  try {
    await auditTemplate(rejectForm.id, { status: 2, rejectReason: rejectForm.rejectReason.trim() })
    ElMessage.success('已驳回')
    rejectVisible.value = false
    fetchList()
  } catch (e) {
    // ignore（拦截器已提示）
  } finally {
    submitting.value = false
  }
}

// 页面挂载即加载第一页（默认"全部"状态）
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

.spacer { flex: 1; }
.hint { font-size: 12.5px; color: var(--text-3); }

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
  grid-template-columns: minmax(240px, 2.4fr) 120px 90px 170px 48px;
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

/* 模板封面色块：用模板自带 coverColor 做视觉锚点 */
.cover {
  width: 34px;
  height: 34px;
  flex: none;
  border-radius: 8px;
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
.right { text-align: right; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }
.dot.busy i { background: var(--accent); }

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

/* —— 详情弹窗 —— */
.detail-dialog :deep(.el-dialog__body) { padding: 0; overflow: hidden; }
.detail-dialog :deep(.el-dialog__header) { padding: 0; }
.detail-content { overflow: hidden; border-radius: 12px; }

.detail-cover {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px 24px;
  color: #fff;
  overflow: hidden;
}
.detail-cover-icon {
  font-size: 32px;
  flex-shrink: 0;
}
.detail-cover-info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1;
  min-width: 0;
}
.detail-cover-name {
  font-size: 20px;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.detail-cover-author {
  font-size: 13px;
  opacity: 0.85;
}
.detail-status-tag {
  flex-shrink: 0;
}
.detail-close-btn {
  position: absolute;
  top: 12px;
  right: 16px;
  font-size: 22px;
  color: rgba(255,255,255,0.8);
  cursor: pointer;
  z-index: 2;
  line-height: 1;
}
.detail-close-btn:hover { color: #fff; }

.detail-body {
  padding: 20px 24px;
  max-height: 60vh;
  overflow-y: auto;
}

.detail-stats-row {
  display: flex;
  gap: 10px;
  margin-bottom: 20px;
  flex-wrap: wrap;
}
.detail-stat-card {
  flex: 1;
  min-width: 72px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft, rgba(255,255,255,0.08));
  border-radius: 8px;
  padding: 10px 6px;
  text-align: center;
}
.detail-stat-num {
  display: block;
  font-size: 22px;
  font-weight: 700;
  color: var(--glass-text-primary, #e8edf5);
}
.detail-stat-label {
  display: block;
  font-size: 11px;
  color: var(--glass-text-muted, #6b7a94);
  margin-top: 2px;
}

.detail-row {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}
.detail-row-label {
  flex-shrink: 0;
  font-size: 13px;
  color: var(--glass-text-muted, #6b7a94);
  min-width: 50px;
  line-height: 24px;
}
.detail-desc-text {
  flex: 1;
  font-size: 13px;
  color: var(--glass-text-primary, #e8edf5);
  line-height: 1.6;
  word-break: break-all;
}
.color-block {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 4px;
  color: #fff;
  font-size: 12px;
}

.detail-section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--glass-text-primary, #e8edf5);
  margin: 16px 0 10px;
  padding-left: 8px;
  border-left: 3px solid var(--primary, #379bff);
}

.detail-action-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 16px;
}
.detail-action-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  background: rgba(255, 255, 255, 0.03);
  border-radius: 6px;
}
.detail-action-index {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: linear-gradient(135deg, var(--primary, #379bff), #6ab6ff);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.detail-action-name {
  flex: 1;
  font-size: 13px;
  color: var(--glass-text-primary, #e8edf5);
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.detail-action-sets {
  padding: 2px 8px;
  background: rgba(55, 155, 255, 0.12);
  color: var(--primary, #379bff);
  border-radius: 10px;
  font-size: 11px;
  font-weight: 600;
  flex-shrink: 0;
}
.detail-empty-text {
  font-size: 13px;
  color: var(--glass-text-muted, #6b7a94);
  text-align: center;
  padding: 16px 0;
}

.data-pre {
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft, rgba(255,255,255,0.08));
  color: var(--glass-text-secondary, #a8b5cc);
  border-radius: 6px;
  padding: 12px;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 12px;
  line-height: 1.5;
}
</style>
