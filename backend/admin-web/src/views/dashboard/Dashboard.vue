<!--
 * ============================================================
 * 页面：管理后台首页看板（Dashboard）
 * 路由：/dashboard（登录后的默认落地页，侧边栏"首页看板"）
 * 职责：聚合展示系统核心指标——总用户数、今日新增、今日活跃、
 *       累计训练容量(kg)；用 ECharts 渲染"新增/活跃用户趋势"
 *       折线图与"用户状态分布"环形图。
 * 数据流：GET /dashboard/stats、/dashboard/trend/new-users、
 *       /dashboard/trend/active-users 三个接口并行拉取（api/dashboard.js，
 *       实际 baseURL 由 utils/request 拦截器统一拼接）；
 *       任一接口失败时降级为仅渲染饼图，避免整页空白。
 * 展示形态：v3 主题 —— 指标卡去掉大图标（图标本身不承载信息），
 *       改成「小标签 + 大数字 + 一行说明」；折线图与环形图 2:1 并排，
 *       不再上下堆成两整屏。
 * ============================================================
 -->
<template>
  <div class="dashboard-wrap">
    <!-- 顶部工具条：手动触发全站训练统计重算（已取消「首次打开首页自动全量重算」） -->
    <div class="dashboard-toolbar">
      <span class="toolbar-title">数据概览</span>
      <span class="spacer"></span>
      <span class="toolbar-tip">后台异步执行，不会阻塞页面</span>
      <el-button size="small" :loading="refreshing" :icon="Refresh" @click="handleRefreshStats">
        重算全站训练统计
      </el-button>
    </div>

    <!-- 顶部 4 个统计卡片 -->
    <div class="stat-grid">
      <div v-for="c in statCards" :key="c.key" class="stat-card">
        <div class="stat-label">{{ c.label }}</div>
        <div class="stat-value num">{{ c.value }}</div>
        <div class="stat-desc">{{ c.desc }}</div>
      </div>
    </div>

    <!-- 折线图 + 环形图并排（宽屏 2:1，窄屏自动堆叠） -->
    <div class="chart-grid">
      <el-card shadow="never" class="chart-block">
        <template #header>
          <span class="chart-header-title">用户趋势（新增 / 活跃）</span>
        </template>
        <div ref="chartLineRef" class="chart-canvas"></div>
      </el-card>

      <el-card shadow="never" class="chart-block">
        <template #header>
          <span class="chart-header-title">用户状态分布</span>
        </template>
        <div ref="chartPieRef" class="chart-canvas"></div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, reactive, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
// ECharts 按需引入：只打包用到的图表与组件，替代 import * as echarts 全量引入
import * as echarts from 'echarts/core'
import { LineChart, PieChart } from 'echarts/charts'
import { GridComponent, TooltipComponent, LegendComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
echarts.use([LineChart, PieChart, GridComponent, TooltipComponent, LegendComponent, CanvasRenderer])
// 看板接口：GET /dashboard/stats（统计指标）、/dashboard/trend/new-users（新增趋势）、/dashboard/trend/active-users（活跃趋势）
import { getStats, getNewUserTrend, getActiveUserTrend, refreshAllStats } from '@/api/dashboard'
import { invalidateGetCache } from '@/utils/request'
import { Refresh } from '@element-plus/icons-vue'

const refreshing = ref(false)

/** 手动触发全站训练统计重算（服务端异步执行） */
async function handleRefreshStats() {
  refreshing.value = true
  try {
    const msg = await refreshAllStats()
    ElMessage.success(msg || '已开始后台重算')
    // 统计值可能有变化，清掉前端 GET 短缓存以便下次拉取拿到最新值
    invalidateGetCache()
  } catch (e) {
    // 错误提示已在 request 拦截器中处理
  } finally {
    refreshing.value = false
  }
}

// 统计指标：总用户数 / 今日新增 / 今日活跃 / 累计训练容量（来源 /dashboard/stats）
const stats = reactive({
  totalUsers: 0,
  todayNew: 0,
  todayActive: 0,
  totalVolumeKg: 0
})

/** 容量数字格式化：非法值返回 '0'，否则按千分位展示 */
function formatVolume(v) {
  if (v === null || v === undefined || isNaN(Number(v))) return '0'
  return Number(v).toLocaleString()
}

// 指标卡：只留「标签 + 数值 + 一行说明」，数值统一千分位
const statCards = computed(() => {
  const total = stats.totalUsers || 0
  const active = stats.todayActive || 0
  return [
    {
      key: 'total',
      label: '总用户数',
      value: formatVolume(stats.totalUsers),
      desc: `今日活跃率 ${total ? ((active / total) * 100).toFixed(1) : '0.0'}%`
    },
    {
      key: 'new',
      label: '今日新增',
      value: formatVolume(stats.todayNew),
      desc: '自然日 00:00 起统计'
    },
    {
      key: 'active',
      label: '今日活跃',
      value: formatVolume(stats.todayActive),
      desc: '当日有训练记录的用户'
    },
    {
      key: 'volume',
      label: '累计训练容量',
      value: formatVolume(stats.totalVolumeKg),
      desc: '单位 kg · 全站累计'
    }
  ]
})

// 图表容器 DOM 引用（模板 ref 绑定），ECharts 实例在其上初始化
const chartLineRef = ref(null)
const chartPieRef = ref(null)
let lineChart = null
let pieChart = null

// 图表配色跟随主题变量，避免深浅切换后图表文字看不见
function chartColors() {
  const dark = document.documentElement.classList.contains('dark')
  return {
    text: dark ? '#A8B5CC' : '#475467',
    muted: dark ? '#7A89A3' : '#8A94A6',
    line: dark ? 'rgba(255,255,255,.08)' : 'rgba(16,24,40,.08)',
    split: dark ? 'rgba(255,255,255,.05)' : 'rgba(16,24,40,.05)',
    accent: dark ? '#5B9DFF' : '#2F6BFF',
    ok: dark ? '#3DD68C' : '#12B76A'
  }
}

/** 渲染"新增/活跃用户趋势"折线图：x 轴为日期，新增/活跃双系列平滑曲线 */
function renderLineChart(newUsers, activeUsers) {
  if (!chartLineRef.value) return
  if (!lineChart) lineChart = echarts.init(chartLineRef.value)
  const c = chartColors()
  const dates = newUsers.map(i => i.date)
  lineChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { data: ['新增用户', '活跃用户'], textStyle: { color: c.text }, icon: 'roundRect', itemWidth: 10, itemHeight: 10 },
    grid: { left: 40, right: 16, top: 40, bottom: 30 },
    xAxis: {
      type: 'category', data: dates, boundaryGap: false,
      axisLabel: { color: c.muted }, axisLine: { lineStyle: { color: c.line } },
      axisTick: { show: false }
    },
    yAxis: {
      type: 'value', minInterval: 1,
      axisLabel: { color: c.muted }, splitLine: { lineStyle: { color: c.split } }
    },
    series: [
      {
        name: '新增用户', type: 'line', smooth: true, symbol: 'none',
        data: newUsers.map(i => i.count),
        itemStyle: { color: c.accent },
        lineStyle: { width: 2 },
        areaStyle: { color: c.accent, opacity: 0.08 }
      },
      {
        name: '活跃用户', type: 'line', smooth: true, symbol: 'none',
        data: activeUsers.map(i => i.count),
        itemStyle: { color: c.ok },
        lineStyle: { width: 2 },
        areaStyle: { color: c.ok, opacity: 0.08 }
      }
    ]
  })
}

/** 渲染"用户状态分布"环形图：总用户 / 今日新增 / 今日活跃 三段占比 */
function renderPieChart() {
  if (!chartPieRef.value) return
  if (!pieChart) pieChart = echarts.init(chartPieRef.value)
  const c = chartColors()
  pieChart.setOption({
    tooltip: { trigger: 'item' },
    legend: { bottom: 0, textStyle: { color: c.text }, icon: 'roundRect', itemWidth: 10, itemHeight: 10 },
    color: [c.accent, c.ok, c.muted],
    series: [
      {
        name: '用户状态分布',
        type: 'pie',
        radius: ['52%', '74%'],
        center: ['50%', '45%'],
        itemStyle: { borderColor: 'transparent', borderWidth: 2 },
        label: { show: false },
        data: [
          { name: '总用户数', value: stats.totalUsers || 0 },
          { name: '今日新增', value: stats.todayNew || 0 },
          { name: '今日活跃', value: stats.todayActive || 0 }
        ]
      }
    ]
  })
}

/** 窗口尺寸变化时自适应图表大小 */
function handleResize() {
  lineChart?.resize()
  pieChart?.resize()
}

/** 页面挂载：并行拉取三个统计接口，成功后渲染双图表；失败时降级只渲染饼图，并注册窗口 resize 监听 */
onMounted(async () => {
  try {
    const [s, n, a] = await Promise.all([getStats(), getNewUserTrend(), getActiveUserTrend()])
    Object.assign(stats, s || {})
    await nextTick()
    renderLineChart(n || [], a || [])
    renderPieChart()
  } catch (e) {
    // 单独尝试一次饼图渲染，避免 stats 接口失败时图表不显示
    await nextTick()
    renderPieChart()
    renderLineChart([], [])
  }
  window.addEventListener('resize', handleResize)
})

/** 页面卸载：移除 resize 监听并销毁 ECharts 实例，防止内存泄漏 */
onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  lineChart?.dispose()
  pieChart?.dispose()
  lineChart = null
  pieChart = null
})
</script>

<style scoped>
.dashboard-toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
}

.toolbar-title {
  font-size: 15px;
  font-weight: 650;
}

.spacer { flex: 1; }

.toolbar-tip {
  font-size: 12px;
  color: var(--text-3);
}

/* 指标卡：标签小、数字大、说明一行；列数自适应 */
.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}

.stat-card {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-card);
  padding: 16px 18px;
}

.stat-label {
  font-size: 12.5px;
  color: var(--text-3);
}

.stat-value {
  font-size: 26px;
  font-weight: 650;
  letter-spacing: -.4px;
  margin-top: 6px;
  color: var(--text);
}

.stat-desc {
  font-size: 12px;
  color: var(--text-3);
  margin-top: 4px;
}

/* 图表并排：宽屏 2:1，窄屏堆叠 */
.chart-grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.chart-block :deep(.el-card__body) {
  padding: 8px 12px 12px;
}

.chart-header-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text);
}

.chart-canvas {
  width: 100%;
  height: 300px;
}

@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
