<!--
 * ============================================================
 * 页面：举报管理（ReportList）
 * 路由：/report（「模板广场」目录下的「举报管理」菜单，权限标识 share:report）
 * 职责：按内容聚合展示举报数、理由分布、举报人信用；
 *       对每条被举报内容执行「确认违规（下架 + 通知作者 + 举报成立）」
 *       或「不违规（恢复展示/私链解析 + 通知作者 + 记举报者不实举报）」。
 * 数据流：
 *   GET  /admin/report/page     举报分页（status / targetType / page / size）
 *   PUT  /admin/report/handle   处置：{targetType, targetId, action: 1|2}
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
      <div class="seg">
        <button
          v-for="opt in typeOptions"
          :key="opt.value"
          type="button"
          class="seg-btn"
          :class="{ on: activeType === opt.value }"
          @click="handleTypeChange(opt.value)"
        >{{ opt.label }}</button>
      </div>
      <span class="spacer"></span>
      <span class="hint">同一内容 24 小时内被 2 个不同账号举报会自动隐藏；累计 3 次不实举报的账号不再触发自动隐藏</span>
    </div>

    <div v-loading="loading" class="report-list">
      <div v-if="!groups.length && !loading" class="empty">暂无举报记录</div>

      <el-card v-for="g in groups" :key="g.key" shadow="never" class="report-card">
        <div class="card-head">
          <div class="who">
            <div class="cover" :style="{ background: coverColor(g) }"></div>
            <div class="who-text">
              <div class="t1">
                <el-tag size="small" :type="g.targetType === 'template' ? 'primary' : 'success'" effect="plain" class="type-tag">
                  {{ g.targetType === 'template' ? '模板' : '计划' }}
                </el-tag>
                {{ g.targetName || '（内容已删除）' }}
              </div>
              <div class="t2">作者 {{ g.authorName || '—' }} · #{{ g.targetId }}</div>
            </div>
          </div>

          <div class="head-meta">
            <span class="dot" :class="targetClass(g.targetStatus)">
              <i></i>{{ targetStatusText(g) }}
            </span>
            <span class="count-tag">
              举报 {{ g.reporters.size }} 人 / {{ g.reports.length }} 条
            </span>
          </div>

          <div class="head-actions">
            <el-dropdown v-if="g.pendingCount > 0" trigger="click" @command="cmd => handleCommand(cmd, g)">
              <button class="more" type="button" v-hasPerm="'share:report'">处置 ⋯</button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="violation">确认违规（下架并通知）</el-dropdown-item>
                  <el-dropdown-item command="ok" divided>不违规（恢复并记不实举报）</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <span v-else class="done-text">已处置</span>
          </div>
        </div>

        <div class="card-body">
          <div class="reasons">
            <span class="label">理由分布</span>
            <span v-for="(cnt, text) in g.reasonCounts" :key="text" class="chip">{{ text }} × {{ cnt }}</span>
          </div>

          <div class="reporters">
            <span class="label">举报人</span>
            <div class="reporter-list">
              <div
                v-for="rep in g.reports"
                :key="rep.id"
                class="reporter-row"
                :class="{ handled: rep.status !== 0 }"
              >
                <span class="rep-name">{{ rep.reporterName || ('用户#' + rep.reporterId) }}</span>
                <el-tag
                  v-if="rep.reporterUnfairCount > 0"
                  size="small"
                  :type="rep.reporterUnfairCount >= 3 ? 'danger' : 'warning'"
                  effect="light"
                >不实 {{ rep.reporterUnfairCount }} 次{{ rep.reporterUnfairCount >= 3 ? '（已不计触发）' : '' }}</el-tag>
                <span class="rep-reason">{{ rep.reasonText }}</span>
                <span v-if="rep.detail" class="rep-detail">“{{ rep.detail }}”</span>
                <span class="rep-time">{{ formatTime(rep.createTime) }}</span>
                <el-tag size="small" :type="reportStatusType(rep.status)" effect="plain">
                  {{ reportStatusText(rep.status) }}
                </el-tag>
              </div>
            </div>
          </div>
        </div>
      </el-card>
    </div>

    <el-card shadow="never" class="list-card">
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
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted } from 'vue'
import { getReportPage, handleReport } from '@/api/report'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const activeTab = ref('all')
const activeType = ref('all')

const query = reactive({
  status: undefined,
  targetType: undefined,
  page: 1,
  size: 10
})

const statusOptions = [
  { label: '全部', value: 'all' },
  { label: '待处理', value: '0' },
  { label: '确认违规', value: '1' },
  { label: '不违规', value: '2' }
]
const typeOptions = [
  { label: '全部内容', value: 'all' },
  { label: '模板', value: 'template' },
  { label: '计划', value: 'plan' }
]

/** 把当前页举报按「内容」聚合展示 */
const groups = computed(() => {
  const map = new Map()
  for (const r of tableData.value) {
    const key = `${r.targetType}:${r.targetId}`
    if (!map.has(key)) {
      map.set(key, {
        key,
        targetType: r.targetType,
        targetId: r.targetId,
        targetName: r.targetName,
        targetStatus: r.targetStatus,
        targetVisibility: r.targetVisibility,
        authorName: r.authorName,
        reports: [],
        reporters: new Set(),
        reasonCounts: {},
        pendingCount: 0
      })
    }
    const g = map.get(key)
    g.reports.push(r)
    if (r.reporterId != null) g.reporters.add(r.reporterId)
    const rt = r.reasonText || '其他'
    g.reasonCounts[rt] = (g.reasonCounts[rt] || 0) + 1
    if (r.status === 0) g.pendingCount++
  }
  return Array.from(map.values())
})

function coverColor(g) {
  return g.targetType === 'template' ? '#379bff' : '#22b07d'
}

function targetStatusText(g) {
  if (g.targetStatus === 4) return '被举报隐藏待复核'
  if (g.targetVisibility === 0) {
    return g.targetStatus === 0 ? '私链可见（未公开）' : '私链已失效'
  }
  if (g.targetStatus === 1) return '广场已上架'
  if (g.targetStatus === 0) return '广场审核中'
  if (g.targetStatus === 2) return '已驳回'
  if (g.targetStatus === 3) return '已下架'
  return '—'
}

function targetClass(s) {
  if (s === 4) return 'busy'
  if (s === 1) return 'ok'
  if (s === 2 || s === 3) return 'no'
  return ''
}

function reportStatusText(s) {
  if (s === 0) return '待处理'
  if (s === 1) return '确认违规'
  if (s === 2) return '不违规'
  return '—'
}

function reportStatusType(s) {
  if (s === 0) return 'warning'
  if (s === 1) return 'danger'
  if (s === 2) return 'info'
  return 'info'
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

function handleTypeChange(name) {
  activeType.value = name
  query.targetType = name === 'all' ? undefined : name
  query.page = 1
  fetchList()
}

function handleSearch() {
  query.page = 1
  fetchList()
}

async function fetchList() {
  loading.value = true
  try {
    const res = await getReportPage({ ...query })
    tableData.value = res?.records || []
    total.value = res?.total || 0
  } catch (e) {
    // 错误已在 request 拦截器中提示
  } finally {
    loading.value = false
  }
}

async function handleCommand(cmd, g) {
  const action = cmd === 'violation' ? 1 : 2
  const title = action === 1 ? '确认违规' : '判定不违规'
  const msg = action === 1
    ? `确认「${g.targetName || g.targetId}」违规？将立即下架（私链同时失效）并通知作者，所有待处理举报记为成立。`
    : `判定「${g.targetName || g.targetId}」不违规？将恢复展示/私链解析并通知作者，同时把待处理举报记为不实举报（影响举报者信用）。`
  try {
    await ElMessageBox.confirm(msg, title, { type: action === 1 ? 'warning' : 'info' })
    await handleReport({ targetType: g.targetType, targetId: g.targetId, action })
    ElMessage.success(action === 1 ? '已下架并通知作者' : '已恢复并记录不实举报')
    fetchList()
  } catch (e) {
    if (e === 'cancel' || e?.toString?.().includes('cancel')) return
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

.report-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 120px;
}
.empty { padding: 48px 0; text-align: center; color: var(--text-3); font-size: 13px; }

.report-card :deep(.el-card__body) { padding: 0; }
.card-head {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 18px;
  border-bottom: 1px solid rgba(16, 24, 40, .05);
}
.who { display: flex; align-items: center; gap: 12px; min-width: 0; flex: 1; }
.cover { width: 34px; height: 34px; flex: none; border-radius: 8px; }
.who-text { min-width: 0; }
.t1 {
  display: flex; align-items: center; gap: 6px;
  font-weight: 600; color: var(--text);
  white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.type-tag { flex: none; }
.t2 { font-size: 12.5px; color: var(--text-3); margin-top: 2px; }

.head-meta { display: flex; align-items: center; gap: 12px; flex: none; }
.dot { display: inline-flex; align-items: center; gap: 7px; font-size: 13px; color: var(--text-2); }
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-3); flex: none; }
.dot.ok i { background: var(--ok); }
.dot.no i { background: var(--danger); }
.dot.busy i { background: var(--accent); }

.count-tag {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--text-2);
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(16, 24, 40, .05);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.head-actions { flex: none; }
.more {
  height: 30px; padding: 0 12px; border: none; border-radius: var(--radius-sm);
  background: var(--surface-2); color: var(--text-2); font-size: 13px; cursor: pointer;
}
.more:hover { color: var(--text); }
.done-text { font-size: 12.5px; color: var(--text-3); }

.card-body { padding: 12px 18px 14px; display: flex; flex-direction: column; gap: 10px; }
.label {
  flex: none;
  width: 64px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-3);
  padding-top: 3px;
}
.reasons { display: flex; align-items: flex-start; gap: 8px; flex-wrap: wrap; }
.chip {
  font-size: 12.5px;
  color: var(--text-2);
  background: rgba(16, 24, 40, .045);
  border-radius: 6px;
  padding: 3px 9px;
}
.reporters { display: flex; align-items: flex-start; gap: 8px; }
.reporter-list { flex: 1; display: flex; flex-direction: column; gap: 6px; min-width: 0; }
.reporter-row {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-2);
  min-width: 0;
  flex-wrap: wrap;
}
.reporter-row.handled { opacity: .6; }
.rep-name { font-weight: 600; color: var(--text); }
.rep-reason { color: var(--text-2); }
.rep-detail { color: var(--text-3); font-size: 12.5px; }
.rep-time { color: var(--text-3); font-size: 12px; margin-left: auto; font-variant-numeric: tabular-nums; }

.list-card { margin-top: 12px; }
.list-card :deep(.el-card__body) { padding: 0; }
.pager {
  display: flex; justify-content: flex-end; align-items: center;
  padding: 12px 18px;
}
</style>