<!--
 * ============================================================
 * 页面：计划审核管理（PlanAudit）
 * 路由：/plan/audit（侧边栏目录下的「计划审核」菜单，权限标识 plan:audit）
 * 职责：审核 C 端用户分享上来的分化计划——
 *       顶部 Tab 按状态筛选；列表对待审核计划执行「通过」或「驳回」，
 *       对已通过计划执行「下架」（原因必填，作者端可见并收到站内通知）；
 *       详情弹窗完整预览封面、统计、标签、描述、逐日安排与原始快照 JSON。
 * 审核状态机：0 待审核 --通过--> 1 已通过（进入计划广场）
 *                       \--驳回--> 2 已驳回（带 rejectReason + rejectDays，作者端可见）
 *            1 已通过 --管理员下架--> 3 已下架（带 rejectReason；作者可重提回 0 待审核）
 * 数据流：
 *   GET /admin/plan/audit/page      审核分页列表（status 筛选：undefined=全部）
 *   GET /admin/plan/audit/{id}        审核详情（含 days 与 planData）
 *   PUT /admin/plan/audit/{id}       审核操作：{status:1} 通过 / {status:2, rejectReason, rejectDays} 驳回
 *   PUT /admin/plan/audit/{id}/offline  下架已通过计划：{rejectReason} 必填
 * ============================================================
 -->
<template>
  <div class="page-wrap">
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
      <span class="hint">待审核的计划可点右侧按钮通过或驳回；已通过的计划可下架</span>
    </div>

    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>计划</div>
        <div>状态</div>
        <div class="right">模式/天数</div>
        <div class="right">动作/组数</div>
        <div>提交时间</div>
        <div></div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的计划</div>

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

          <div class="right meta">{{ modeText(row) }}</div>
          <div class="right meta num">{{ row.actionCount ?? 0 }} / {{ row.totalSets ?? 0 }}</div>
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
                    v-hasPerm="'plan:audit'"
                  >通过</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 0"
                    command="reject"
                    divided
                    v-hasPerm="'plan:audit'"
                  >驳回</el-dropdown-item>
                  <el-dropdown-item
                    v-if="row.status === 1"
                    command="offline"
                    divided
                    v-hasPerm="'plan:audit'"
                  >下架</el-dropdown-item>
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
    <el-dialog v-model="drawerVisible" title="" width="680px" class="detail-dialog glass-dialog" :show-close="false" align-center>
      <div v-loading="detailLoading" class="detail-content">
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
          <div class="detail-stats-row">
            <div class="detail-stat-card">
              <text class="detail-stat-num">{{ detail.trainingDayCount ?? 0 }}</text>
              <text class="detail-stat-label">训练日</text>
            </div>
            <div class="detail-stat-card">
              <text class="detail-stat-num">{{ detail.templateCount ?? 0 }}</text>
              <text class="detail-stat-label">套模板</text>
            </div>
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

          <div class="detail-row">
            <text class="detail-row-label">计划类型</text>
            <text class="detail-desc-text">{{ modeText(detail) }}</text>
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
          <div class="detail-row" v-if="detail.description">
            <text class="detail-row-label">描述</text>
            <text class="detail-desc-text">{{ detail.description }}</text>
          </div>

          <div class="detail-row" v-if="(detail.status === 2 || detail.status === 3) && detail.rejectReason">
            <text class="detail-row-label" style="color:#f56c6c">{{ detail.status === 3 ? '下架原因' : '驳回原因' }}</text>
            <div class="detail-desc-text" style="color:#f56c6c">
              <span>{{ detail.rejectReason }}</span>
              <el-tag
                v-for="d in (detail.status === 2 ? detail.rejectDays || [] : [])"
                :key="d"
                size="small"
                type="danger"
                style="margin-left:6px"
              >第 {{ d }} 天</el-tag>
            </div>
          </div>

          <!-- 逐日安排 -->
          <div class="detail-section-title">逐日安排</div>
          <div class="day-list">
            <div v-for="day in detail.days || []" :key="day.day" class="day-card">
              <div class="day-head">
                <span class="day-badge">第 {{ day.day }} 天</span>
                <el-tag v-if="day.kind === 'rest'" size="small" type="info">休息日</el-tag>
                <template v-else>
                  <span class="day-template" :style="{ color: day.color || '#379bff' }">
                    <i class="day-color" :style="{ background: day.color || '#379bff' }"></i>
                    {{ day.templateName }}
                  </span>
                </template>
              </div>
              <div v-if="day.kind === 'training'" class="day-actions">
                <div v-for="(a, i) in day.actions || []" :key="i" class="day-action-row">
                  <text class="day-action-name">{{ a.name }}</text>
                  <text class="day-action-sets">{{ a.targetSets }} 组</text>
                </div>
              </div>
            </div>
            <div v-if="!(detail.days || []).length" class="detail-empty-text">暂无逐日数据</div>
          </div>

          <!-- 快照原始数据 -->
          <div class="detail-section-title">计划快照 (JSON)</div>
          <pre class="data-pre">{{ prettyData }}</pre>
        </div>
      </div>
    </el-dialog>

    <!-- 驳回弹窗 -->
    <el-dialog v-model="rejectVisible" title="驳回计划" width="520px" class="glass-dialog">
      <el-form ref="rejectFormRef" :model="rejectForm" :rules="rejectRules" label-position="top">
        <el-form-item label="驳回原因" prop="rejectReason">
          <el-input
            v-model="rejectForm.rejectReason"
            type="textarea"
            :rows="4"
            placeholder="请填写驳回原因（作者端会展示该原因）"
            class="glass-input"
          />
        </el-form-item>
        <el-form-item label="关联第几天（可多选，可选）">
          <el-checkbox-group v-model="rejectForm.rejectDays">
            <el-checkbox
              v-for="d in rejectDayOptions"
              :key="d"
              :value="d"
              style="margin-right:12px"
            >第 {{ d }} 天</el-checkbox>
          </el-checkbox-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="rejectVisible = false" class="glass-btn">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="confirmReject" class="glass-btn">确认驳回</el-button>
      </template>
    </el-dialog>

    <!-- 下架弹窗 -->
    <el-dialog v-model="offlineVisible" title="下架计划" width="500px" class="glass-dialog">
      <el-form ref="offlineFormRef" :model="offlineForm" :rules="offlineRules" label-position="top">
        <el-form-item label="下架原因" prop="rejectReason">
          <el-input
            v-model="offlineForm.rejectReason"
            type="textarea"
            :rows="4"
            maxlength="200"
            show-word-limit
            placeholder="请填写下架原因（作者端会展示该原因并收到站内通知）"
            class="glass-input"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="offlineVisible = false" class="glass-btn">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="confirmOffline" class="glass-btn">确认下架</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { getAuditPlanList, getAuditPlanDetail, auditPlan, offlinePlan } from '@/api/plan'

// ===== 列表状态 =====
const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const activeTab = ref('all')

const query = reactive({
  status: undefined,
  page: 1,
  size: 10
})

// ===== 详情弹窗 =====
const drawerVisible = ref(false)
const detailLoading = ref(false)
const detail = ref(null)

const prettyData = computed(() => {
  if (!detail.value?.planData) return '-'
  try {
    return JSON.stringify(JSON.parse(detail.value.planData), null, 2)
  } catch (e) {
    return detail.value.planData
  }
})

// ===== 驳回弹窗 =====
const rejectVisible = ref(false)
const rejectFormRef = ref(null)
const submitting = ref(false)
const rejectForm = reactive({ id: null, rejectReason: '', rejectDays: [] })
const rejectRules = {
  rejectReason: [
    { required: true, whitespace: true, message: '驳回原因必填', trigger: 'blur' }
  ]
}

/** 可勾选的驳回日号：1..当前计划长度 */
const rejectDayOptions = computed(() => {
  const len = detail.value?.length || 0
  return Array.from({ length: len }, (_, i) => i + 1)
})

function statusText(s) {
  if (s === 0) return '待审核'
  if (s === 1) return '已通过'
  if (s === 2) return '已驳回'
  if (s === 3) return '已下架'
  return '-'
}
function statusTagType(s) {
  if (s === 0) return 'warning'
  if (s === 1) return 'success'
  if (s === 2) return 'danger'
  return 'info'
}
function statusClass(s) {
  if (s === 0) return 'busy'
  if (s === 1) return 'ok'
  if (s === 2) return 'no'
  return ''
}

function modeText(row) {
  if (!row) return '-'
  if (row.mode === 'weekly') return `周计划（${row.length} 天）`
  if (row.mode === 'cycle') return `循环 ${row.length} 天`
  return row.mode || '-'
}

const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '待审核', value: '0' },
  { label: '已通过', value: '1' },
  { label: '已驳回', value: '2' },
  { label: '已下架', value: '3' }
]

function handleCommand(cmd, row) {
  if (cmd === 'detail') openDetail(row)
  else if (cmd === 'pass') handlePass(row)
  else if (cmd === 'reject') openReject(row)
  else if (cmd === 'offline') openOffline(row)
}

function formatTime(t) {
  return t?.replace('T', ' ').slice(0, 16) || '-'
}

function handleTabChange(name) {
  activeTab.value = name
  query.status = name === 'all' ? undefined : Number(name)
  query.page = 1
  fetchList()
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getAuditPlanList({ ...query })
    tableData.value = res?.records || []
    total.value = res?.total || 0
  } catch (e) {
    // 错误已在 request 拦截器中提示
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.page = 1
  fetchList()
}

async function openDetail(row) {
  drawerVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getAuditPlanDetail(row.id)
  } catch (e) {
    // ignore
  } finally {
    detailLoading.value = false
  }
}

async function handlePass(row) {
  try {
    await ElMessageBox.confirm(`确定通过计划「${row.name || row.id}」的审核吗？`, '审核通过', { type: 'success' })
    await auditPlan(row.id, { status: 1 })
    ElMessage.success('已通过')
    fetchList()
  } catch (e) {
    if (e === 'cancel' || e?.toString?.().includes('cancel')) return
  }
}

function openReject(row) {
  rejectForm.id = row.id
  rejectForm.rejectReason = ''
  rejectForm.rejectDays = []
  rejectVisible.value = true
}

async function confirmReject() {
  await rejectFormRef.value.validate()
  submitting.value = true
  try {
    await auditPlan(rejectForm.id, {
      status: 2,
      rejectReason: rejectForm.rejectReason.trim(),
      rejectDays: rejectForm.rejectDays
    })
    ElMessage.success('已驳回')
    rejectVisible.value = false
    fetchList()
  } catch (e) {
    // ignore（拦截器已提示）
  } finally {
    submitting.value = false
  }
}

// ===== 下架弹窗 =====
const offlineVisible = ref(false)
const offlineFormRef = ref(null)
const offlineForm = reactive({ id: null, rejectReason: '' })
const offlineRules = {
  rejectReason: [
    { required: true, whitespace: true, message: '下架原因必填', trigger: 'blur' }
  ]
}

function openOffline(row) {
  offlineForm.id = row.id
  offlineForm.rejectReason = ''
  offlineVisible.value = true
}

async function confirmOffline() {
  await offlineFormRef.value.validate()
  submitting.value = true
  try {
    await offlinePlan(offlineForm.id, { rejectReason: offlineForm.rejectReason.trim() })
    ElMessage.success('已下架')
    offlineVisible.value = false
    fetchList()
  } catch (e) {
    // ignore（拦截器已提示）
  } finally {
    submitting.value = false
  }
}

onMounted(fetchList)
</script>

<style scoped>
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

.list-card { overflow: hidden; }
.list-card :deep(.el-card__body) { padding: 0; }
.list-head,
.row {
  display: grid;
  grid-template-columns: minmax(240px, 2.4fr) 120px 110px 110px 170px 48px;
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
.cover { width: 34px; height: 34px; flex: none; border-radius: 8px; }
.who-text { min-width: 0; }
.t1, .t2 { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.t1 { font-weight: 600; color: var(--text); }
.t2 { font-size: 12.5px; color: var(--text-3); }

.meta { font-size: 13px; color: var(--text-2); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.num { font-variant-numeric: tabular-nums; }
.right { text-align: right; }

.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }
.dot.busy i { background: var(--accent); }

.more {
  width: 28px; height: 28px; border: none; border-radius: var(--radius-sm);
  background: transparent; color: var(--text-3); font-size: 16px; line-height: 1; cursor: pointer;
}
.more:hover { background: var(--surface-2); color: var(--text); }

.empty { padding: 48px 0; text-align: center; color: var(--text-3); font-size: 13px; }
.pager {
  display: flex; justify-content: flex-end; align-items: center;
  padding: 12px 18px; border-top: 1px solid var(--line-solid);
}

/* —— 详情弹窗 —— */
.detail-dialog :deep(.el-dialog__body) { padding: 0; overflow: hidden; }
.detail-dialog :deep(.el-dialog__header) { padding: 0; }
.detail-content { overflow: hidden; border-radius: 12px; }

.detail-cover {
  position: relative; display: flex; align-items: center; gap: 12px;
  padding: 20px 24px; color: #fff; overflow: hidden;
}
.detail-cover-icon { font-size: 32px; flex-shrink: 0; }
.detail-cover-info { display: flex; flex-direction: column; gap: 4px; flex: 1; min-width: 0; }
.detail-cover-name { font-size: 20px; font-weight: 700; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail-cover-author { font-size: 13px; opacity: 0.85; }
.detail-status-tag { flex-shrink: 0; }
.detail-close-btn { position: absolute; top: 12px; right: 16px; font-size: 22px; color: rgba(255,255,255,0.8); cursor: pointer; z-index: 2; line-height: 1; }
.detail-close-btn:hover { color: #fff; }

.detail-body { padding: 20px 24px; max-height: 60vh; overflow-y: auto; }

.detail-stats-row { display: flex; gap: 10px; margin-bottom: 20px; flex-wrap: wrap; }
.detail-stat-card {
  flex: 1; min-width: 72px; background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft, rgba(255,255,255,0.08));
  border-radius: 8px; padding: 10px 6px; text-align: center;
}
.detail-stat-num { display: block; font-size: 22px; font-weight: 700; color: var(--glass-text-primary, #e8edf5); }
.detail-stat-label { display: block; font-size: 11px; color: var(--glass-text-muted, #6b7a94); margin-top: 2px; }

.detail-row { display: flex; align-items: flex-start; gap: 12px; margin-bottom: 14px; }
.detail-row-label { flex-shrink: 0; font-size: 13px; color: var(--glass-text-muted, #6b7a94); min-width: 70px; line-height: 24px; }
.detail-desc-text { flex: 1; font-size: 13px; color: var(--glass-text-primary, #e8edf5); line-height: 1.6; word-break: break-all; }
.detail-tags { flex: 1; }

.detail-section-title {
  font-size: 14px; font-weight: 600; color: var(--glass-text-primary, #e8edf5);
  margin: 16px 0 10px; padding-left: 8px; border-left: 3px solid var(--primary, #379bff);
}

.day-list { display: flex; flex-direction: column; gap: 10px; margin-bottom: 16px; }
.day-card {
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid rgba(255,255,255,0.06);
  border-radius: 8px; padding: 10px 12px;
}
.day-head { display: flex; align-items: center; gap: 10px; margin-bottom: 6px; }
.day-badge {
  font-size: 12px; font-weight: 700; color: #fff; border-radius: 6px;
  background: linear-gradient(135deg, var(--primary, #379bff), #6ab6ff);
  padding: 2px 8px;
}
.day-template { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; }
.day-color { width: 10px; height: 10px; border-radius: 3px; display: inline-block; }
.day-actions { display: flex; flex-direction: column; gap: 6px; }
.day-action-row { display: flex; align-items: center; gap: 10px; padding-left: 18px; }
.day-action-name { flex: 1; font-size: 13px; color: var(--glass-text-primary, #e8edf5); }
.day-action-sets { padding: 2px 8px; background: rgba(55, 155, 255, 0.12); color: var(--primary, #379bff); border-radius: 10px; font-size: 11px; font-weight: 600; }
.detail-empty-text { font-size: 13px; color: var(--glass-text-muted, #6b7a94); text-align: center; padding: 16px 0; }

.data-pre {
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft, rgba(255,255,255,0.08));
  color: var(--glass-text-secondary, #a8b5cc);
  border-radius: 6px; padding: 12px; max-height: 240px; overflow: auto;
  white-space: pre-wrap; word-break: break-all; font-size: 12px; line-height: 1.5;
}
</style>
