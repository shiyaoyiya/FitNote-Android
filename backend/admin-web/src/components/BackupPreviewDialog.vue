<!--
 * ============================================================
 * 组件：备份详情预览弹窗（BackupPreviewDialog）
 * 来源：从「备份管理 → 备份列表」的预览弹窗原样抽出，供两处复用：
 *       ① /backup/list 备份列表 —— 点行 / 「⋯ → 预览备份」
 *       ② /user/detail 用户画像 —— 「备份历史」Tab 点行 / 「预览」
 * 职责：按 id 拉取 GET /admin/backup/{id}/preview，用 5 个 Tab 展示
 *       概览（基本信息 + 统计）/ 模板 / 训练数据（含组明细展开）/ 动作库 / 纪念日，
 *       底部可下载原始备份 JSON。
 * 用法：
 *   <BackupPreviewDialog v-model="visible" :backup-id="id" :file-name="name" />
 * ============================================================
 -->
<template>
  <el-dialog
    :model-value="modelValue"
    title="备份详情预览"
    width="820px"
    :close-on-click-modal="false"
    class="backup-preview-dialog"
    append-to-body
    @update:model-value="v => emit('update:modelValue', v)"
  >
    <div v-loading="loading" class="preview-wrapper">
      <el-tabs v-model="activeTab" class="preview-tabs">
        <!-- 概览 Tab -->
        <el-tab-pane label="概览" name="overview">
          <div class="overview-section">
            <div class="section-title">基本信息</div>
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="版本">
                {{ previewData.version || '-' }}
              </el-descriptions-item>
              <el-descriptions-item label="备份类型">
                <el-tag size="small" :type="backupTypeTagType(previewData.backupType)">
                  {{ backupTypeText(previewData.backupType) }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="备份时间">
                {{ formatBackupTime(previewData.backupTime) }}
              </el-descriptions-item>
              <el-descriptions-item label="文件名">
                {{ fileName || '-' }}
              </el-descriptions-item>
            </el-descriptions>
          </div>

          <div class="overview-section">
            <div class="section-title">数据统计</div>
            <div class="stats-grid">
              <div class="stat-card stat-blue">
                <div class="stat-value">{{ previewData.totalDays || 0 }}</div>
                <div class="stat-label">训练天数</div>
              </div>
              <div class="stat-card stat-green">
                <div class="stat-value">{{ previewData.totalTemplates || 0 }}</div>
                <div class="stat-label">模板数量</div>
              </div>
              <div class="stat-card stat-orange">
                <div class="stat-value">{{ previewData.totalActions || 0 }}</div>
                <div class="stat-label">动作数量</div>
              </div>
              <div class="stat-card stat-purple">
                <div class="stat-value">{{ formatVolume(previewData.totalVolumeKg) }}</div>
                <div class="stat-label">总容量 (kg)</div>
              </div>
              <div class="stat-card stat-pink">
                <div class="stat-value">{{ previewData.totalAnniversaries || 0 }}</div>
                <div class="stat-label">纪念日</div>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <!-- 模板 Tab -->
        <el-tab-pane :label="`模板 (${previewData.templates?.length || 0})`" name="templates">
          <div v-if="!previewData.templates?.length" class="empty-state">
            <el-empty description="暂无模板数据" />
          </div>
          <div v-else class="template-list">
            <div
              v-for="(tpl, index) in visibleTemplates"
              :key="tpl.id || index"
              class="template-card"
            >
              <div class="template-header" :style="{ borderLeftColor: tpl.color || '#409eff' }">
                <div class="template-title">
                  <span class="template-index">{{ index + 1 }}</span>
                  <span class="template-name">{{ tpl.name }}</span>
                </div>
                <div class="template-meta">
                  <el-tag size="small" type="info">{{ tpl.actionCount || 0 }} 个动作</el-tag>
                </div>
              </div>
              <div class="template-actions">
                <div
                  v-for="(action, actIndex) in tpl.actions"
                  :key="actIndex"
                  class="action-item"
                >
                  <span class="action-name">{{ action }}</span>
                  <span class="action-sets">
                    {{ tpl.actionSets && tpl.actionSets[action] ? tpl.actionSets[action] : 4 }} 组
                  </span>
                </div>
              </div>
            </div>
            <div
              v-if="previewData.templates.length > tplLimit"
              class="load-more-bar"
            >
              <el-button size="small" @click="loadMoreTemplates">
                加载更多模板（已显示 {{ visibleTemplates.length }} / {{ previewData.templates.length }}）
              </el-button>
            </div>
          </div>
        </el-tab-pane>

        <!-- 训练数据 Tab -->
        <el-tab-pane :label="`训练数据 (${previewData.dayDataList?.length || 0})`" name="daydata">
          <div v-if="!previewData.dayDataList?.length" class="empty-state">
            <el-empty description="暂无训练数据" />
          </div>
          <div v-else class="day-list">
            <div
              v-for="day in visibleDays"
              :key="day.date"
              class="day-card"
            >
              <div class="day-header">
                <div class="day-date">
                  <el-icon><Calendar /></el-icon>
                  <span>{{ day.date }}</span>
                </div>
                <div class="day-stats">
                  <el-tag size="small" type="primary">{{ day.actionCount }} 个动作</el-tag>
                  <el-tag size="small" type="success">{{ formatVolume(day.totalVolumeKg) }} kg</el-tag>
                </div>
              </div>
              <div v-if="day.templateNames?.length" class="day-templates">
                <span class="day-label">使用模板：</span>
                <el-tag
                  v-for="(tpl, ti) in day.templateNames"
                  :key="ti"
                  size="small"
                  type="warning"
                  effect="plain"
                  class="day-tpl-tag"
                >{{ tpl }}</el-tag>
              </div>
              <div class="day-actions">
                <span class="day-label">动作：</span>
                <div class="day-action-list">
                  <div
                    v-for="(act, ai) in day.actionNames"
                    :key="ai"
                    class="day-action-item"
                    :class="{ active: isExpanded(day.date, act) }"
                    @click="toggleActionExpand(day.date, act)"
                  >
                    <span class="day-action-name">{{ act }}</span>
                    <span class="day-action-count">
                      {{ day.actionEntries?.[act]?.length || 0 }}组
                    </span>
                    <el-icon class="expand-icon">
                      <ArrowDown />
                    </el-icon>
                  </div>
                </div>
              </div>
              <!-- 展开的组详情：v-if 而不是 v-show，未展开时完全不创建 DOM -->
              <template v-for="(act, ai) in day.actionNames" :key="'detail_' + ai">
                <div
                  v-if="isExpanded(day.date, act) && day.actionEntries?.[act]?.length"
                  class="day-action-detail"
                >
                  <div class="detail-table">
                    <div class="detail-row detail-header">
                      <span class="detail-col-idx">组</span>
                      <span class="detail-col-type">类型</span>
                      <span class="detail-col-stages">组内明细</span>
                      <span class="detail-col-total">容量 (kg)</span>
                    </div>
                    <div
                      v-for="(entry, ei) in day.actionEntries[act]"
                      :key="ei"
                      class="detail-row"
                    >
                      <span class="detail-col-idx">{{ ei + 1 }}</span>
                      <span class="detail-col-type">
                        <el-tag
                          v-if="entryTypeLabel(entry)"
                          size="small"
                          :type="entryTypeTagType(entry)"
                          effect="plain"
                        >{{ entryTypeLabel(entry) }}</el-tag>
                        <span v-else class="type-empty">-</span>
                      </span>
                      <span class="detail-col-stages">
                        <span
                          v-for="(st, si) in entryStages(entry)"
                          :key="si"
                          class="stage-chip"
                        >
                          <span class="stage-text">{{ stageText(entry, st) }}</span>
                          <span class="stage-total">{{ formatVolume(st.total) }} kg</span>
                        </span>
                      </span>
                      <span class="detail-col-total">{{ formatVolume(entry.total) }}</span>
                    </div>
                  </div>
                </div>
              </template>
            </div>
            <div
              v-if="previewData.dayDataList.length > dayLimit"
              class="load-more-bar"
            >
              <el-button size="small" @click="loadMoreDays">
                加载更多训练日（已显示 {{ visibleDays.length }} / {{ previewData.dayDataList.length }}）
              </el-button>
            </div>
          </div>
        </el-tab-pane>

        <!-- 动作库 Tab -->
        <el-tab-pane :label="`动作库 (${previewData.actions?.length || 0})`" name="actions">
          <div v-if="!previewData.actions?.length" class="empty-state">
            <el-empty description="暂无动作数据" />
          </div>
          <div v-else class="actions-grid">
            <div
              v-for="(act, idx) in previewData.actions"
              :key="act.id || idx"
              class="action-card"
            >
              <div class="action-card-name">{{ act.name }}</div>
              <div class="action-card-cat">
                <el-tag size="small" type="info">{{ act.categoryName || '未分类' }}</el-tag>
              </div>
            </div>
          </div>
        </el-tab-pane>

        <!-- 纪念日 Tab -->
        <el-tab-pane :label="`纪念日 (${previewData.anniversaries?.length || 0})`" name="annivs">
          <div v-if="!previewData.anniversaries?.length" class="empty-state">
            <el-empty description="暂无纪念日数据" />
          </div>
          <div v-else class="anniv-list">
            <div
              v-for="(anniv, idx) in previewData.anniversaries"
              :key="anniv.id || idx"
              class="anniv-card"
            >
              <div class="anniv-emoji">{{ anniv.emoji || '📅' }}</div>
              <div class="anniv-info">
                <div class="anniv-title">{{ anniv.title }}</div>
                <div class="anniv-date">{{ anniv.date }}</div>
              </div>
              <el-tag size="small" type="warning">{{ anniv.type || '纪念日' }}</el-tag>
            </div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </div>

    <template #footer>
      <div class="dialog-footer">
        <div class="footer-info">
          共 <b>{{ previewData.totalDays || 0 }}</b> 天训练 ·
          <b>{{ previewData.totalTemplates || 0 }}</b> 个模板 ·
          <b>{{ previewData.totalActions || 0 }}</b> 个动作
        </div>
        <div class="footer-actions">
          <el-button @click="close">关闭</el-button>
          <el-button type="primary" :icon="Download" @click="handleDownload">
            下载完整备份
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, computed, shallowRef, watch } from 'vue'
import { Download, Calendar, ArrowDown } from '@element-plus/icons-vue'
import { getBackupPreview, downloadBackup } from '@/api/backup'

const props = defineProps({
  /** 弹窗显隐（v-model） */
  modelValue: { type: Boolean, default: false },
  /** 备份记录 id */
  backupId: { type: [Number, String], default: null },
  /** 备份文件名（仅用于展示与下载命名） */
  fileName: { type: String, default: '' }
})
const emit = defineEmits(['update:modelValue'])

const loading = ref(false)
const activeTab = ref('overview')
// 预览数据是整份备份（实测 ~1MB / 数白天），用 shallowRef 避免整棵对象树变成深度响应式
const previewData = shallowRef({})
const expandedKey = ref(null)

const DAY_PAGE_SIZE = 20
const TPL_PAGE_SIZE = 20
const dayLimit = ref(DAY_PAGE_SIZE)
const tplLimit = ref(TPL_PAGE_SIZE)

const visibleDays = computed(() => (previewData.value.dayDataList || []).slice(0, dayLimit.value))
const visibleTemplates = computed(() => (previewData.value.templates || []).slice(0, tplLimit.value))

function loadMoreDays() { dayLimit.value += DAY_PAGE_SIZE }
function loadMoreTemplates() { tplLimit.value += TPL_PAGE_SIZE }

function close() { emit('update:modelValue', false) }

/** 打开（或切换备份 id）时拉数据：每次重置 Tab、分片条数、展开状态，避免串数据 */
watch(
  () => [props.modelValue, props.backupId],
  async ([visible]) => {
    if (!visible) return
    activeTab.value = 'overview'
    previewData.value = {}
    expandedKey.value = null
    dayLimit.value = DAY_PAGE_SIZE
    tplLimit.value = TPL_PAGE_SIZE
    if (!props.backupId) return
    loading.value = true
    try {
      previewData.value = (await getBackupPreview(props.backupId)) || {}
    } catch (e) {
      // 错误已在 request 拦截器中提示
    } finally {
      loading.value = false
    }
  },
  { immediate: true }
)

/** 切换动作展开/收起（互斥：展开新动作自动关闭上一个） */
function toggleActionExpand(date, actionName) {
  const key = `${date}_${actionName}`
  expandedKey.value = expandedKey.value === key ? null : key
}

function isExpanded(date, actionName) {
  return expandedKey.value === `${date}_${actionName}`
}

/** 组类型标签文案：对齐小程序端 dayHelper 语义（暂停/递减/复合/递增） */
function entryTypeLabel(entry) {
  const t = entry?.type
  if (t === 'decreasing') return '🔻 递减'
  if (t === 'paused') return '⏸ 暂停'
  if (t === 'composite') {
    const sub = compositeSubType(entry.stages)
    if (sub === 'decreasing') return '🔻 递减'
    if (sub === 'paused') return '⏸ 暂停'
    if (sub === 'increasing') return '🔺 递增'
    return '🔗 复合'
  }
  // normal（普通组）与旧数据无 type 字段：统一显示"正常组"
  return '正常组'
}

function entryTypeTagType(entry) {
  const t = entry?.type
  if (t === 'decreasing') return 'danger'
  if (t === 'paused') return 'warning'
  if (t === 'composite') {
    const sub = compositeSubType(entry.stages)
    if (sub === 'decreasing') return 'danger'
    if (sub === 'paused') return 'warning'
    if (sub === 'increasing') return 'success'
    return 'primary'
  }
  return 'info'
}

function compositeSubType(stages) {
  if (!stages || stages.length < 2) return null
  const main = Number(stages[0]?.weight) || 0
  let first = null
  for (let i = 1; i < stages.length; i++) {
    const w = Number(stages[i]?.weight) || 0
    const t = w === main ? 'paused' : w < main ? 'decreasing' : 'increasing'
    if (first === null) first = t
    else if (first !== t) return 'mixed'
  }
  return first
}

function entryStages(entry) {
  if (entry?.stages?.length) return entry.stages
  return [{ reps: entry?.reps, weight: entry?.weight, total: entry?.total }]
}

function stageText(entry, st) {
  const bw = entry?.bwMode
  if (bw === 'bodyweight') return `${st.reps ?? '-'}次`
  if (bw === 'assisted') return `${st.reps ?? '-'}次(-${formatWeight(st.weight)}kg)`
  if (bw === 'weighted') return `${st.reps ?? '-'}次(+${formatWeight(st.weight)}kg)`
  const w = Number(st?.weight)
  if (w && w > 0) return `${st.reps ?? '-'}×${formatWeight(w)}kg`
  return `${st.reps ?? '-'}次`
}

function formatWeight(w) {
  const n = Number(w)
  if (!n && n !== 0) return '-'
  if (Number.isInteger(n)) return String(n)
  return String(Math.round(n * 100) / 100)
}

function formatVolume(v) {
  if (v == null) return '0'
  const n = Number(v)
  if (isNaN(n)) return '0'
  if (Number.isInteger(n)) return n.toLocaleString()
  return n.toFixed(1)
}

function formatBackupTime(ts) {
  if (!ts) return '-'
  const d = new Date(Number(ts))
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

/** 备份类型文案兼容：后端可能传数字 1/2 或字符串 full/incremental/template_export */
function backupTypeText(type) {
  if (type === 'full' || type === 1) return '全量'
  if (type === 'incremental' || type === 2) return '增量'
  if (type === 'template_export') return '模板导出'
  return type || '-'
}

function backupTypeTagType(type) {
  if (type === 'full' || type === 1) return 'primary'
  if (type === 'incremental' || type === 2) return 'warning'
  return 'info'
}

/** 下载原始备份：GET /admin/backup/{id}/download 返回二进制流，转成本地文件保存 */
async function handleDownload() {
  if (!props.backupId) return
  try {
    const blob = await downloadBackup(props.backupId)
    const url = window.URL.createObjectURL(new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.setAttribute('download', props.fileName || `backup_${props.backupId}.json`)
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
    ElMessage.success('备份下载成功')
  } catch (e) {
    // 错误已在 request 拦截器中提示
  }
}
</script>

<style scoped>
/* 弹窗通过 append-to-body 传送到 body，样式需用 :global 才能作用到弹窗外壳 */
:global(.backup-preview-dialog .el-dialog__body) {
  padding: 0 20px 16px;
}

.preview-wrapper {
  min-height: 400px;
}

.preview-tabs {
  margin-top: 0;
}

.preview-tabs :global(.el-tabs__header) {
  margin: 0 0 16px 0;
}

.empty-state {
  padding: 40px 0;
}

/* --- 概览 Tab --- */
.overview-section {
  margin-bottom: 24px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--glass-text);
  margin-bottom: 12px;
  padding-left: 8px;
  border-left: 3px solid var(--accent-primary);
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 12px;
}

.stat-card {
  text-align: center;
  padding: 16px 8px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft);
}

.stat-value {
  font-size: 24px;
  font-weight: 700;
  margin-bottom: 4px;
}

.stat-label {
  font-size: 12px;
  color: var(--glass-text-muted);
}

.stat-blue .stat-value { color: var(--accent-primary); }
.stat-green .stat-value { color: var(--accent-success); }
.stat-orange .stat-value { color: var(--accent-warning); }
.stat-purple .stat-value { color: #b78eff; }
.stat-pink .stat-value { color: var(--accent-danger); }

/* --- 模板 Tab --- */
.template-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.template-card {
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--glass-border-soft);
}

.template-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
  background: rgba(255, 255, 255, 0.04);
  border-left: 4px solid var(--accent-primary);
  border-bottom: 1px solid var(--glass-border-soft);
}

.template-title {
  display: flex;
  align-items: center;
  gap: 10px;
}

.template-index {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  background: rgba(91, 157, 255, 0.15);
  color: var(--accent-primary-light);
  border-radius: 50%;
  font-size: 12px;
  font-weight: 600;
}

.template-name {
  font-size: 15px;
  font-weight: 600;
  color: var(--glass-text);
}

.template-meta { flex-shrink: 0; }

.template-actions {
  padding: 12px 16px;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.action-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 6px 10px;
  background: rgba(255, 255, 255, 0.03);
  border-radius: 4px;
  border: 1px solid var(--glass-border-soft);
  font-size: 13px;
}

.action-name {
  color: var(--glass-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
  margin-right: 8px;
}

.action-sets {
  flex-shrink: 0;
  color: var(--glass-text-muted);
  font-size: 12px;
  background: rgba(255, 255, 255, 0.06);
  padding: 2px 8px;
  border-radius: 10px;
}

/* --- 训练数据 Tab --- */
.day-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.load-more-bar {
  display: flex;
  justify-content: center;
  padding: 12px 0 4px;
}

.day-card {
  background: rgba(255, 255, 255, 0.03);
  border-radius: 8px;
  border: 1px solid var(--glass-border-soft);
  padding: 12px 16px;
}

.day-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.day-date {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 600;
  color: var(--glass-text);
}

.day-date .el-icon {
  color: var(--accent-primary);
}

.day-stats {
  display: flex;
  gap: 8px;
}

.day-templates,
.day-actions {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 8px;
}

.day-label {
  flex-shrink: 0;
  font-size: 12px;
  color: var(--glass-text-muted);
  padding-top: 2px;
  width: 60px;
}

.day-tpl-tag {
  margin-right: 4px;
}

.day-action-list {
  flex: 1;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.day-action-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--glass-border-soft);
  border-radius: 14px;
  font-size: 12px;
  color: var(--glass-text-secondary);
  cursor: pointer;
}

.day-action-item:hover {
  border-color: var(--accent-primary);
  color: var(--accent-primary-light);
}

.day-action-item.active {
  background: rgba(91, 157, 255, 0.12);
  border-color: var(--accent-primary);
  color: var(--accent-primary-light);
}

.day-action-name {
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.day-action-count {
  font-size: 11px;
  color: var(--glass-text-muted);
  background: rgba(255, 255, 255, 0.06);
  padding: 1px 6px;
  border-radius: 8px;
}

.day-action-item.active .day-action-count {
  background: rgba(91, 157, 255, 0.15);
  color: var(--accent-primary-light);
}

.expand-icon {
  font-size: 10px;
}

.day-action-item.active .expand-icon {
  transform: rotate(180deg);
}

/* 动作展开详情 */
.day-action-detail {
  margin-top: 10px;
  padding: 10px 12px;
  background: rgba(255, 255, 255, 0.02);
  border: 1px solid var(--glass-border-soft);
  border-radius: 6px;
}

.detail-table {
  width: 100%;
}

.detail-row {
  display: grid;
  grid-template-columns: 44px 84px 1fr 84px;
  gap: 8px;
  padding: 6px 8px;
  font-size: 12px;
  border-bottom: 1px solid var(--glass-border-soft);
  align-items: center;
}

.detail-row:last-child {
  border-bottom: none;
}

.detail-row.detail-header {
  background: rgba(255, 255, 255, 0.04);
  font-weight: 600;
  color: var(--glass-text-secondary);
  border-radius: 4px;
}

.detail-col-idx {
  text-align: center;
  color: var(--glass-text-muted);
}

.detail-col-total {
  text-align: right;
  color: var(--glass-text);
}

.detail-header .detail-col-total {
  color: var(--glass-text-secondary);
}

.detail-header .detail-col-stages {
  color: var(--glass-text-secondary);
}

.type-empty {
  color: var(--glass-text-muted);
}

.detail-col-stages {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  min-width: 0;
}

.stage-chip {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 2px 8px;
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid var(--glass-border-soft);
  border-radius: 12px;
  font-size: 12px;
  white-space: nowrap;
}

.stage-text {
  color: var(--glass-text);
}

.stage-total {
  color: var(--glass-text-muted);
  font-size: 11px;
}

/* --- 动作库 Tab --- */
.actions-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.action-card {
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--glass-border-soft);
  border-radius: 6px;
  padding: 10px 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.action-card-name {
  font-size: 13px;
  color: var(--glass-text);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  flex: 1;
}

.action-card-cat {
  flex-shrink: 0;
}

/* --- 纪念日 Tab --- */
.anniv-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.anniv-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 16px;
  background: rgba(255, 255, 255, 0.03);
  border: 1px solid var(--glass-border-soft);
  border-radius: 8px;
}

.anniv-emoji {
  font-size: 28px;
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(255, 255, 255, 0.04);
  border-radius: 8px;
  flex-shrink: 0;
}

.anniv-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.anniv-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--glass-text);
}

.anniv-date {
  font-size: 12px;
  color: var(--glass-text-muted);
}

/* --- 底部 --- */
.dialog-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}

.footer-info {
  font-size: 13px;
  color: var(--glass-text-muted);
}

.footer-info b {
  color: var(--accent-primary-light);
  font-size: 15px;
  margin: 0 2px;
}

.footer-actions {
  display: flex;
  gap: 8px;
}
</style>
