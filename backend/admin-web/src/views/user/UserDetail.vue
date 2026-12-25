<!--
 * ============================================================
 * 页面：用户画像详情（UserDetail）
 * 路由：/user/detail?id=xxx（隐藏路由，从「用户管理」列表点行进）
 *
 * 版式：三条横带，不走「页头 + 卡片墙 + Tab 列表」的老后台骨架
 *   ① 身份带  sticky 吸顶，姓名 / ID / 元信息 chips，右侧只剩一个 ⋯ 菜单
 *   ② 画像带  左「训练热力图」（53×7，按当日容量分四档）+ 里程碑 + 节奏三数
 *             右「训练强度」（出勤率 / 最长连续 / 月均）+ 部位容量横条
 *   ③ 内容带  备份 / 模板 / 动作 / 反馈四类共用一张表 + 分段切换 + 一个分页器
 *
 * 数据流：
 *   GET /admin/user/{id}                                用户基础资料
 *   GET /admin/user/{id}/training-stats                  部位分布 + 总量
 *   GET /admin/user/{id}/training-calendar/year?year=    全年逐日（热力图唯一数据源）
 *   GET /admin/user/{id}/training-templates              模板信息
 *   GET /admin/user/{id}/training-actions                动作信息
 *   GET /admin/user/{id}/share-templates                 分享模板分页
 *   GET /admin/backup/list?userId=                       备份分页
 *   GET /admin/feedback/page?userId=                     反馈分页
 *   GET /admin/backup/{id}/download                      下载备份（blob，带 token）
 *   DELETE /admin/user/{id}                              删除用户（输入用户名二次确认）
 *
 * 性能红线（与全站玻璃重构一致）：
 *   · 表格行内零玻璃（自动玻璃化已排除 .el-table / .list-body）
 *   · 热力图 371 个格子只用一个跟随鼠标的浮层，不给每格挂 tooltip
 *   · 页面主体是素面面板，玻璃只给外壳与控件
 * ============================================================
 -->
<template>
  <div class="page-wrap ud">
    <!-- ===================== ① 身份带 ===================== -->
    <header class="ident">
      <div class="avatar">
        <img v-if="resolveAvatarUrl(user?.avatarUrl)" :src="resolveAvatarUrl(user?.avatarUrl)" alt="" />
        <span v-else>{{ (user?.username || '?').slice(0, 1) }}</span>
      </div>

      <div class="ident-main">
        <div class="name-row">
          <h1 class="name">{{ user?.username || '用户 #' + userId }}</h1>
          <span class="uid">ID {{ user?.id || userId }}</span>
        </div>
        <div class="chips">
          <span class="chip"><span class="k">登录方式</span><span class="v">{{ loginTypeText(user?.loginType) }}</span></span>
          <span class="chip-div"></span>
          <span class="chip"><span class="k">邮箱</span><span class="v">{{ user?.emailBound ? user?.emailMasked : '未绑定' }}</span></span>
          <span class="chip-div"></span>
          <span class="chip"><span class="k">注册</span><span class="v">{{ formatTime(user?.registerTime) }}</span></span>
          <span class="chip-div"></span>
          <span class="chip"><span class="k">最后登录</span><span class="v">{{ formatTime(user?.lastLoginTime) }}</span></span>
          <span class="chip-div"></span>
          <span class="chip"><span class="k">最后活跃</span><span class="v">{{ formatTime(user?.lastActiveTime) }}</span></span>
        </div>
      </div>

      <div class="ident-actions">
        <el-dropdown
          trigger="click"
          placement="bottom-end"
          popper-class="ud-more-menu"
          @command="onIdentCommand"
        >
          <button class="more-btn" type="button" title="更多操作">⋯</button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="delete" :disabled="!user" v-hasPerm="'user:status'">
                <span class="danger-text">删除用户</span>
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <!-- ===================== ② 画像带 ===================== -->
    <section class="portrait">
      <!-- 左：全年热力图 -->
      <div class="panel heat-card">
        <div class="card-head">
          <span class="card-title">训练热力图</span>
          <span class="card-sub">一年 {{ yearTotalDays }} 天，颜色深浅 = 当日容量</span>
          <span class="grow"></span>
          <div class="year-nav">
            <button type="button" class="nav-btn" title="上一年" @click="shiftYear(-1)">‹</button>
            <span class="year-label">{{ yearQueryYear }}</span>
            <button
              type="button"
              class="nav-btn"
              title="下一年"
              :disabled="yearQueryYear >= currentYear"
              @click="shiftYear(1)"
            >›</button>
          </div>
        </div>

        <div v-loading="loading.yearCal" class="heat-wrap">
          <div class="heat-days">
            <span></span><span>一</span><span></span><span>三</span><span></span><span>五</span><span></span>
          </div>
          <div class="heat-body">
            <div class="heat-months">
              <span
                v-for="m in monthLabels"
                :key="m.month"
                :style="{ left: m.left + '%' }"
              >{{ m.month }}月</span>
            </div>
            <div class="heat-scroll">
              <div
                class="heat-grid"
                @mouseover="onHeatOver"
                @mousemove="moveTip"
                @mouseleave="hideTip"
                @click="onHeatClick"
              >
                <div
                  v-for="c in heatCells"
                  :key="c.date"
                  class="heat-cell"
                  :class="[c.level ? 'lv' + c.level : '', {
                    'is-pad': c.pad,
                    'is-rest': c.rest && !c.trained,
                    'is-today': c.isToday,
                    'is-future': c.future
                  }]"
                  :data-date="c.date"
                ></div>
              </div>
            </div>
            <div v-if="yearEmpty" class="heat-empty">该年暂无训练记录</div>
          </div>
        </div>

        <!-- 里程碑：首练 / 第 100 次 / 最近一次 -->
        <div class="miles">
          <div class="mi"><i></i><span>首次训练</span><b>{{ milestone.first }}</b></div>
          <div class="mi"><i></i><span>第 100 次</span><b>{{ milestone.hundred }}</b></div>
          <div class="mi"><i></i><span>最近一次</span><b>{{ milestone.last }}</b></div>
        </div>

        <!-- 节奏三数 -->
        <div class="heat-facts">
          <div class="hf"><span>平均每周</span><b>{{ rhythm.perWeek }}<i>次 / 周</i></b></div>
          <div class="hf"><span>平均每次</span><b>{{ rhythm.avgLoad }}<i>kg</i></b></div>
          <div class="hf"><span>累计时长</span><b>{{ rhythm.hours }}<i>小时有氧</i></b></div>
        </div>

        <div class="heat-foot">
          <span class="sum">本年训练 <b>{{ yearCal.trainedDays || 0 }}</b> 天，累计容量 <b>{{ formatVolume(yearCal.totalVolumeKg) }}</b> kg</span>
          <span class="grow"></span>
          <span class="legend">
            <span>少</span>
            <i class="lg lv0"></i><i class="lg lv1"></i><i class="lg lv2"></i><i class="lg lv3"></i><i class="lg lv4"></i>
            <span>多</span>
          </span>
        </div>
      </div>

      <!-- 右：训练强度 -->
      <div class="panel side-card">
        <div class="card-head">
          <span class="card-title">训练强度</span>
          <span class="grow"></span>
          <span class="card-sub">按本年已过天数计</span>
        </div>

        <div class="metric">
          <span class="lab">出勤率</span>
          <div class="num"><span>{{ yearRate }}</span><small>%</small></div>
          <div class="note">训练 {{ yearCal.trainedDays || 0 }} 天 / 已过 {{ yearCal.elapsedDays || 0 }} 天</div>
        </div>
        <div class="metric">
          <span class="lab">最长连续</span>
          <div class="num"><span>{{ yearCal.longestStreak || 0 }}</span><small>天</small></div>
          <div class="note">{{ streakRange }}</div>
        </div>
        <div class="metric">
          <span class="lab">月均训练</span>
          <div class="num"><span>{{ monthAvg }}</span><small>天</small></div>
          <div class="note">按已过 {{ elapsedMonths }} 个月折算</div>
        </div>

        <div class="parts">
          <div class="parts-head">
            <span>部位容量</span>
            <span class="card-sub">最新备份 · 胸 / 背 / 腿 / 肩 / 臂 / 核心</span>
          </div>
          <div v-if="!partBars.length" class="empty">最新备份里没有可解析的部位</div>
          <div v-for="p in partBars" :key="p.name" class="part">
            <span class="pn">{{ p.name }}</span>
            <span class="pt"><i :style="{ width: p.pct + '%', background: p.color }"></i></span>
            <span class="pv">{{ p.kg }}<em>{{ p.share }}%</em></span>
          </div>
        </div>
      </div>
    </section>

    <!-- ===================== ③ 内容带 ===================== -->
    <section class="panel content">
      <div class="content-bar">
        <div class="seg">
          <button
            v-for="t in tabOptions"
            :key="t.name"
            type="button"
            class="seg-btn"
            :class="{ on: activeTab === t.name }"
            @click="switchTab(t.name)"
          >{{ t.label }}<i v-if="t.count !== null">{{ t.count }}</i></button>
        </div>
        <span class="grow"></span>
        <el-input
          v-model="keyword"
          :placeholder="'搜索' + currentTabLabel"
          clearable
          size="small"
          class="content-search"
        />
      </div>

      <!-- 备份历史 -->
      <el-table
        v-if="activeTab === 'backup'"
        v-loading="loading.backup"
        :data="pagedBackups"
        class="ud-table"
        empty-text="暂无备份记录"
      >
        <el-table-column label="备份文件" min-width="280">
          <template #default="{ row }">
            <div class="cell-main">{{ row.fileName || '—' }}</div>
            <div class="cell-sub">
              #{{ row.id }} · {{ row.totalDays ?? 0 }} 天 · {{ row.totalTemplates ?? 0 }} 模板 · {{ row.totalActions ?? 0 }} 动作
            </div>
          </template>
        </el-table-column>
        <el-table-column label="来源" width="110">
          <template #default="{ row }">{{ backupTypeText(row.backupType) }}</template>
        </el-table-column>
        <el-table-column label="体量" width="150" align="right">
          <template #default="{ row }">
            <span class="num-cell">{{ Number(row.totalVolumeKg || 0).toLocaleString() }} kg</span>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="150" align="right">
          <template #default="{ row }">
            <span class="num-cell muted">{{ formatTime(row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="140" align="right">
          <template #default="{ row }">
            <button class="link-btn" type="button" @click="openBackupPreview(row)">预览</button>
            <button class="link-btn" type="button" @click="handleDownloadBackup(row)">下载</button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 训练模板 -->
      <el-table
        v-else-if="activeTab === 'template'"
        v-loading="loading.templates"
        :data="pagedTemplates"
        class="ud-table"
        empty-text="暂无模板数据"
      >
        <el-table-column label="模板" min-width="240">
          <template #default="{ row }">
            <div class="cell-main">
              <i class="color-dot" :style="{ background: row.color || 'var(--accent)' }"></i>{{ row.name || '—' }}
            </div>
            <div class="cell-sub">{{ (row.actions || []).length }} 个动作 · 目标 {{ row.targetSets || 0 }} 组</div>
          </template>
        </el-table-column>
        <el-table-column label="动作数" width="110" align="right">
          <template #default="{ row }"><span class="num-cell">{{ row.actionCount || 0 }}</span></template>
        </el-table-column>
        <el-table-column label="练过" width="120" align="right">
          <template #default="{ row }"><span class="num-cell">{{ row.trainedDays || 0 }} 天</span></template>
        </el-table-column>
        <el-table-column label="累计容量" width="160" align="right">
          <template #default="{ row }"><span class="num-cell">{{ formatVolume(row.totalVolumeKg) }} kg</span></template>
        </el-table-column>
        <el-table-column label="最近使用" width="150" align="right">
          <template #default="{ row }"><span class="num-cell muted">{{ row.lastTrainedDate || '—' }}</span></template>
        </el-table-column>
      </el-table>

      <!-- 动作清单 -->
      <el-table
        v-else-if="activeTab === 'action'"
        v-loading="loading.actions"
        :data="pagedActions"
        class="ud-table"
        empty-text="暂无动作数据"
      >
        <el-table-column label="动作" min-width="200">
          <template #default="{ row }"><div class="cell-main">{{ row.name || '—' }}</div></template>
        </el-table-column>
        <el-table-column label="部位" width="110">
          <template #default="{ row }">
            <span v-if="row.categoryName" class="cat-tag">{{ row.categoryName }}</span>
            <span v-else class="muted">未分类</span>
          </template>
        </el-table-column>
        <el-table-column label="累计容量" width="150" align="right">
          <template #default="{ row }"><span class="num-cell">{{ formatVolume(row.totalVolumeKg) }} kg</span></template>
        </el-table-column>
        <el-table-column label="组数" width="110" align="right">
          <template #default="{ row }"><span class="num-cell">{{ row.setCount || 0 }}</span></template>
        </el-table-column>
        <el-table-column label="训练天数" width="120" align="right">
          <template #default="{ row }"><span class="num-cell">{{ row.usageDays || 0 }}</span></template>
        </el-table-column>
        <el-table-column label="最近使用" width="150" align="right">
          <template #default="{ row }"><span class="num-cell muted">{{ row.lastUsedDate || '—' }}</span></template>
        </el-table-column>
      </el-table>

      <!-- 反馈历史 -->
      <el-table
        v-else-if="activeTab === 'feedback'"
        v-loading="loading.feedback"
        :data="pagedFeedback"
        class="ud-table"
        empty-text="暂无反馈记录"
      >
        <el-table-column label="反馈" min-width="260">
          <template #default="{ row }">
            <div class="cell-main">{{ row.title || '—' }}</div>
            <div class="cell-sub">#{{ row.id }} · {{ fbCategoryText(row.category) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="分类" width="130">
          <template #default="{ row }">{{ fbCategoryText(row.category) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <span class="dot" :class="fbStatusClass(row.status)"><i></i>{{ fbStatusText(row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="160" align="right">
          <template #default="{ row }"><span class="num-cell muted">{{ formatTime(row.createTime) }}</span></template>
        </el-table-column>
      </el-table>

      <!-- 分享模板 -->
      <el-table
        v-else
        v-loading="loading.share"
        :data="pagedShare"
        class="ud-table"
        empty-text="暂无分享模板"
      >
        <el-table-column label="模板" min-width="260">
          <template #default="{ row }">
            <div class="cell-main">
              <i class="color-dot" :style="{ background: row.coverColor || '#379bff' }"></i>{{ row.name || '—' }}
            </div>
            <div class="cell-sub">
              #{{ row.id }} · {{ row.actionCount ?? 0 }} 动作 · {{ row.totalSets ?? 0 }} 组 ·
              浏览 {{ row.viewCount ?? 0 }} · 收藏 {{ row.collectCount ?? 0 }}
            </div>
          </template>
        </el-table-column>
        <el-table-column label="审核" width="130">
          <template #default="{ row }">
            <span class="dot" :class="shareStatusClass(row.status)"><i></i>{{ shareStatusText(row.status) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" width="160" align="right">
          <template #default="{ row }"><span class="num-cell muted">{{ formatTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="拒绝原因" min-width="200">
          <template #default="{ row }">
            <span class="muted ellipsis-one">{{ row.rejectReason || '—' }}</span>
          </template>
        </el-table-column>
      </el-table>

      <div class="content-pager">
        <el-pagination
          :current-page="pager.page"
          :page-size="pager.size"
          :total="pager.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          background
          @size-change="onSizeChange"
          @current-change="onPageChange"
        />
      </div>
    </section>

    <!-- ===================== 当日详情抽屉 ===================== -->
    <el-drawer
      v-model="drawerVisible"
      append-to-body
      :with-header="false"
      direction="rtl"
      size="380px"
      class="ud-drawer"
    >
      <div class="dr-head">
        <div class="dr-date">
          <b>{{ drawerTitle }}</b>
          <span>{{ drawerWeek }}</span>
        </div>
        <div class="dr-state">
          <span class="dot" :class="drawerRec && drawerRec.trained ? 'ok' : 'idle'">
            <i></i>{{ drawerState }}
          </span>
        </div>
      </div>

      <div class="dr-body">
        <template v-if="drawerRec && drawerRec.trained">
          <div v-for="(t, i) in drawerTemplates" :key="i" class="tpl-block">
            <div class="tpl-h"><b>{{ t.name }}</b><span>{{ t.sets }} 组</span></div>
            <div class="tpl-acts">
              <span v-for="(a, j) in t.actions" :key="j">{{ a.name }} {{ a.sets }}×{{ a.reps || '' }}</span>
            </div>
          </div>
          <div class="sum-row">
            <div><b>{{ Number(drawerRec.volumeKg || 0).toLocaleString() }}</b><span>容量 kg</span></div>
            <div><b>{{ drawerRec.setCount || 0 }}</b><span>组数</span></div>
            <div><b>{{ drawerRec.minutes || 0 }}</b><span>有氧 分钟</span></div>
          </div>
        </template>
        <div v-else-if="drawerRec && drawerRec.restDay" class="tpl-block">
          <div class="tpl-h"><b>主动休息</b></div>
          <div class="tpl-acts"><span>{{ drawerRec.restReason || '未安排训练' }}</span></div>
        </div>
        <div v-else class="tpl-block">
          <div class="tpl-h"><b>这一天没有记录</b></div>
          <div class="tpl-acts"><span>可能没打开小程序</span></div>
        </div>

        <!-- 当月迷你日历 -->
        <div class="mini-cal">
          <div class="mc-head">
            <span>{{ miniMonth }} 月出勤</span>
            <span>训练 {{ miniTrained }} 天</span>
          </div>
          <div class="mc-grid mc-lbl">
            <span v-for="w in ['一','二','三','四','五','六','日']" :key="w">{{ w }}</span>
          </div>
          <div class="mc-grid">
            <span v-for="(c, i) in miniCells" :key="i" :class="c.classes" :style="c.blank ? 'background:transparent' : ''">{{ c.label }}</span>
          </div>
        </div>
      </div>

      <div class="dr-foot">
        <button type="button" :disabled="!canShift(-1)" @click="shiftDay(-1)">‹ 前一天</button>
        <button type="button" :disabled="!canShift(1)" @click="shiftDay(1)">后一天 ›</button>
      </div>
    </el-drawer>

    <!-- 热力图悬停浮层（全页只有一个，跟随鼠标） -->
    <div ref="tipRef" class="heat-tip" :class="{ on: tipVisible }">
      <div class="tip-date">{{ tipDate }}</div>
      <template v-if="tipRec && tipRec.trained">
        <div class="tip-line"><b>{{ (tipRec.templates || []).join(' / ') || '训练' }}</b></div>
        <div class="tip-line">
          容量 <b>{{ Number(tipRec.volumeKg || 0).toLocaleString() }}</b> kg ·
          {{ tipRec.setCount || 0 }} 组 · {{ tipRec.actionCount || 0 }} 动作
        </div>
        <div v-if="tipRec.minutes" class="tip-line muted">有氧 {{ tipRec.minutes }} 分钟</div>
      </template>
      <div v-else-if="tipRec && tipRec.restDay" class="tip-line">休息日 · {{ tipRec.restReason || '主动休息' }}</div>
      <div v-else class="tip-line muted">未训练</div>
    </div>

    <!-- 备份详情预览（与「备份列表」共用组件） -->
    <BackupPreviewDialog
      v-model="previewVisible"
      :backup-id="previewBackupId"
      :file-name="previewFileName"
    />
  </div>
</template>

<script setup>
import { reactive, ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  getUserDetail, getUserTrainingStats, getUserTrainingYearCalendar,
  getUserTrainingTemplates, getUserTrainingActions, getUserShareTemplates, deleteUser
} from '@/api/user'
import { getBackupList, downloadBackup } from '@/api/backup'
import { getFeedbackPage } from '@/api/feedback'
import { resolveAvatarUrl } from '@/utils/avatar'
import BackupPreviewDialog from '@/components/BackupPreviewDialog.vue'

const route = useRoute()
const router = useRouter()
const userId = computed(() => Number(route.query.id) || 0)

const loading = reactive({
  profile: false,
  stats: false,
  yearCal: false,
  templates: false,
  actions: false,
  backup: false,
  share: false,
  feedback: false,
})

// =================== 通用格式化 ===================
function pad2(n) { return String(n).padStart(2, '0') }
/** 本地时区的 yyyy-MM-dd（不能用 toISOString，东八区会跨天） */
function localDateStr(d) { return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}` }

const today = new Date()
const todayStr = localDateStr(today)
const currentYear = today.getFullYear()

function formatTime(t) {
  if (!t) return '-'
  const s = String(t).replace('T', ' ')
  return s.length >= 16 ? s.slice(0, 16) : s
}
function formatVolume(v) {
  if (v === null || v === undefined || isNaN(Number(v))) return '0'
  return Number(v).toLocaleString()
}
function loginTypeText(t) {
  if (t === 1) return '用户名密码'
  if (t === 2) return '微信登录'
  return '-'
}
function backupTypeText(t) {
  if (t === 1) return '本地'
  if (t === 2) return '云端'
  return '—'
}
function shareStatusText(s) {
  if (s === 0) return '待审核'
  if (s === 1) return '已发布'
  if (s === 2) return '已拒绝'
  if (s === 3) return '已下架'
  return '未知'
}
function shareStatusClass(s) {
  if (s === 0) return 'busy'
  if (s === 1) return 'ok'
  if (s === 2) return 'no'
  if (s === 3) return 'idle'
  return ''
}
function fbCategoryText(c) {
  if (c === 1) return '功能建议'
  if (c === 2) return 'Bug反馈'
  if (c === 3) return '数据问题'
  if (c === 4) return '其他'
  return '-'
}
function fbStatusText(s) {
  if (s === 0) return '待处理'
  if (s === 1) return '处理中'
  if (s === 2) return '已解决'
  if (s === 3) return '已拒绝'
  return '-'
}
function fbStatusClass(s) {
  if (s === 0) return 'busy'
  if (s === 1) return 'busy'
  if (s === 2) return 'ok'
  if (s === 3) return 'no'
  return ''
}

// =================== ① 身份带 ===================
const user = ref(null)

async function loadProfile() {
  if (!userId.value) return
  loading.profile = true
  try {
    user.value = await getUserDetail(userId.value)
  } finally {
    loading.profile = false
  }
}

function onIdentCommand(cmd) {
  if (cmd === 'delete') handleDelete()
}

/**
 * 删除用户：必须手打用户名才允许提交。
 * 单纯的「确定/取消」对逻辑删除太轻了，一个误点就是账号消失。
 */
async function handleDelete() {
  const name = user.value?.username || ''
  if (!name) return
  try {
    const { value } = await ElMessageBox.prompt(
      `该账号将无法再登录，备份与模板数据仍保留在数据库中。请输入用户名「${name}」确认：`,
      '删除用户',
      {
        type: 'error',
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        inputPlaceholder: name,
        inputValidator: v => (v || '').trim() === name || '输入的用户名不一致',
      }
    )
    if ((value || '').trim() !== name) return
    await deleteUser(userId.value)
    ElMessage.success('已删除')
    router.push('/user')
  } catch (e) {
    // 取消或校验失败：静默返回
  }
}

// =================== ② 画像带：训练统计 ===================
const stats = ref({ bodyPartDist: [], totalTrainDays: 0, totalVolumeKg: 0, totalTemplates: 0, totalActions: 0 })

async function loadStats() {
  if (!userId.value) return
  loading.stats = true
  try {
    const s = (await getUserTrainingStats(userId.value)) || {}
    stats.value = {
      bodyPartDist: Array.isArray(s.bodyPartDist) ? s.bodyPartDist : [],
      totalTrainDays: s.totalTrainDays || 0,
      totalVolumeKg: s.totalVolumeKg || 0,
      totalTemplates: s.totalTemplates || 0,
      totalActions: s.totalActions || 0,
    }
  } finally {
    loading.stats = false
  }
}

/** 部位固定色板：按名字前缀命中，未知部位走轮换色，配色不随数据顺序变化 */
const PART_COLORS = [
  ['胸', '#2F6BFF'],
  ['背', '#12B76A'],
  ['腿', '#7A5AF8'],
  ['肩', '#F79009'],
  ['臂', '#0BA5EC'],
  ['核心', '#F04438'],
]
const FALLBACK_COLORS = ['#2F6BFF', '#12B76A', '#F79009', '#7A5AF8', '#0BA5EC', '#F04438']

function partColor(name, i) {
  const hit = PART_COLORS.find(([k]) => String(name || '').includes(k))
  return hit ? hit[1] : FALLBACK_COLORS[i % FALLBACK_COLORS.length]
}

/** 部位容量横条：条长按最大值归一，右侧同时给 kg 与占比 */
const partBars = computed(() => {
  const list = (stats.value.bodyPartDist || [])
    .map(d => ({ name: String(d.name || '其他'), kg: Number(d.valueKg) || 0 }))
    .filter(d => d.kg > 0)
    .sort((a, b) => b.kg - a.kg)
  const max = list.length ? list[0].kg : 0
  const total = list.reduce((s, d) => s + d.kg, 0)
  return list.map((d, i) => ({
    name: d.name,
    kg: d.kg.toLocaleString(),
    pct: max ? Math.max(3, Math.round(d.kg / max * 100)) : 0,
    share: total ? Math.round(d.kg / total * 100) : 0,
    color: partColor(d.name, i),
  }))
})

// =================== ② 画像带：全年热力图 ===================
const yearQueryYear = ref(currentYear)
const yearCal = ref({
  year: currentYear, elapsedDays: 0, trainedDays: 0, restDays: 0,
  totalVolumeKg: 0, longestStreak: 0, days: [],
})

const isLeap = y => (y % 4 === 0 && y % 100 !== 0) || y % 400 === 0
const yearTotalDays = computed(() => (isLeap(yearQueryYear.value) ? 366 : 365))

/** 日期 -> 当天记录；热力图 / 抽屉 / 迷你日历都读这一份 */
const yearMap = computed(() => {
  const m = new Map()
  for (const d of yearCal.value.days || []) if (d && d.date) m.set(String(d.date), d)
  return m
})

/** 容量四分位：分档阈值跟着这一年真实数据走，不写死数字 */
const volumeThresholds = computed(() => {
  const arr = []
  for (const d of yearCal.value.days || []) {
    const v = Number(d.volumeKg) || 0
    if (d.trained && v > 0) arr.push(v)
  }
  if (!arr.length) return [0, 0, 0]
  arr.sort((a, b) => a - b)
  const q = p => arr[Math.min(arr.length - 1, Math.floor(arr.length * p))]
  return [q(0.25), q(0.5), q(0.75)]
})

function levelOf(rec) {
  if (!rec || !rec.trained) return 0
  const v = Number(rec.volumeKg) || 0
  if (v <= 0) return 1 // 纯有氧日：算训练，容量档位最低
  const [p25, p50, p75] = volumeThresholds.value
  if (v <= p25) return 1
  if (v <= p50) return 2
  if (v <= p75) return 3
  return 4
}

/**
 * 热力格：以「周一」为行首，从 1 月 1 日所在周铺到 12 月 31 日所在周。
 * 每格只带渲染结果，模板里不再做判断。
 */
const heatCells = computed(() => {
  const y = yearQueryYear.value
  const offset = (new Date(y, 0, 1).getDay() + 6) % 7
  const cells = []
  const total = yearTotalDays.value
  for (let i = 0; i < offset; i++) cells.push({ date: 'pad-' + i, level: 0, pad: true })
  for (let i = 0; i < total; i++) {
    const d = new Date(y, 0, 1 + i)
    const date = localDateStr(d)
    const rec = yearMap.value.get(date)
    const trained = !!rec?.trained
    cells.push({
      date,
      level: levelOf(rec),
      trained,
      rest: !!rec?.restDay,
      isToday: date === todayStr,
      future: date > todayStr,
    })
  }
  while (cells.length % 7 !== 0) cells.push({ date: 'pad-end-' + cells.length, level: 0, pad: true })
  return cells
})

const heatCols = computed(() => Math.ceil(heatCells.value.length / 7))

/** 月份标签：每月 1 号落在第几列，按列占比定位（列宽是自适应的，不能写死像素） */
const monthLabels = computed(() => {
  const y = yearQueryYear.value
  const offset = (new Date(y, 0, 1).getDay() + 6) % 7
  const cols = heatCols.value || 1
  const out = []
  for (let m = 0; m < 12; m++) {
    const diff = Math.round((new Date(y, m, 1) - new Date(y, 0, 1)) / 86400000)
    const col = Math.floor((diff + offset) / 7)
    if (col >= cols) continue
    out.push({ month: m + 1, left: (col / cols * 100).toFixed(3) })
  }
  return out
})

const yearEmpty = computed(() => {
  if (loading.yearCal) return false
  return !(yearCal.value.days || []).some(d => d.trained || d.restDay)
})

/** 出勤率 = 训练天数 ÷ 该年已过天数 */
const yearRate = computed(() => {
  const elapsed = Number(yearCal.value.elapsedDays) || 0
  if (elapsed <= 0) return 0
  return Math.round((Number(yearCal.value.trainedDays) || 0) / elapsed * 100)
})

const elapsedMonths = computed(() => ((Number(yearCal.value.elapsedDays) || 0) / 30.44).toFixed(1))

const monthAvg = computed(() => {
  const m = Number(elapsedMonths.value) || 0
  if (m <= 0) return '0.0'
  return ((Number(yearCal.value.trainedDays) || 0) / m).toFixed(1)
})

/** 最长连续的起止日期：后端只给天数，这里按日期重算一遍区间 */
const streakRange = computed(() => {
  const keys = (yearCal.value.days || [])
    .filter(d => d.trained)
    .map(d => String(d.date))
    .sort()
  let best = 0, run = 0, start = '', bestStart = '', bestEnd = '', prev = ''
  for (const k of keys) {
    const gap = prev ? Math.round((new Date(k) - new Date(prev)) / 86400000) : 0
    if (prev && gap === 1) run++
    else { run = 1; start = k }
    if (run > best) { best = run; bestStart = start; bestEnd = k }
    prev = k
  }
  if (!best) return '该年暂无连续记录'
  return bestStart.slice(5).replace('-', '-') + ' → ' + bestEnd.slice(5)
})

/** 里程碑：首练 / 第 100 次 / 最近一次（都取当年） */
const milestone = computed(() => {
  const keys = (yearCal.value.days || [])
    .filter(d => d.trained)
    .map(d => String(d.date))
    .sort()
  const md = k => (k ? k.slice(5).replace('-', '.') : '—')
  return {
    first: keys.length ? md(keys[0]) : '—',
    hundred: keys.length >= 100 ? md(keys[99]) : '—',
    last: keys.length ? md(keys[keys.length - 1]) : '—',
  }
})

/** 节奏三数：周频次 / 每次平均容量 / 有氧总时长 */
const rhythm = computed(() => {
  const days = (yearCal.value.days || []).filter(d => d.trained)
  const trained = days.length
  const elapsed = Number(yearCal.value.elapsedDays) || 0
  const perWeek = elapsed > 0 ? (trained / (elapsed / 7)) : 0
  const totalVol = days.reduce((s, d) => s + (Number(d.volumeKg) || 0), 0)
  const minutes = days.reduce((s, d) => s + (Number(d.minutes) || 0), 0)
  return {
    perWeek: perWeek.toFixed(1),
    avgLoad: trained ? Math.round(totalVol / trained).toLocaleString() : '0',
    hours: Math.round(minutes / 60).toLocaleString(),
  }
})

async function loadYearCalendar(year) {
  if (!userId.value) return
  loading.yearCal = true
  try {
    const res = (await getUserTrainingYearCalendar(userId.value, year)) || {}
    yearCal.value = {
      year: res.year || year,
      elapsedDays: res.elapsedDays || 0,
      trainedDays: res.trainedDays || 0,
      restDays: res.restDays || 0,
      totalVolumeKg: res.totalVolumeKg || 0,
      longestStreak: res.longestStreak || 0,
      days: Array.isArray(res.days) ? res.days : [],
    }
    yearQueryYear.value = yearCal.value.year
  } catch (e) {
    // 接口异常只让热力图空着，不影响其它模块
    yearCal.value = {
      year, elapsedDays: 0, trainedDays: 0, restDays: 0,
      totalVolumeKg: 0, longestStreak: 0, days: [],
    }
    yearQueryYear.value = year
  } finally {
    loading.yearCal = false
  }
}

function shiftYear(delta) {
  if (delta > 0 && yearQueryYear.value >= currentYear) return
  loadYearCalendar(yearQueryYear.value + delta)
}

// =================== 热力图悬停浮层 ===================
const tipRef = ref(null)
const tipVisible = ref(false)
const tipDate = ref('')
const tipRec = ref(null)

function recOf(date) { return yearMap.value.get(date) || null }

function showTipFor(date, e) {
  const rec = recOf(date)
  tipDate.value = date.replace(/-/g, '.')
  tipRec.value = rec
  tipVisible.value = true
  moveTip(e)
}

function onHeatOver(e) {
  const cell = e.target.closest('.heat-cell')
  if (!cell || !cell.dataset.date || String(cell.dataset.date).startsWith('pad')) return hideTip()
  showTipFor(cell.dataset.date, e)
}

function moveTip(e) {
  const el = tipRef.value
  if (!el || !tipVisible.value) return
  const w = 210
  const h = el.offsetHeight || 70
  let x = e.clientX + 14
  let y = e.clientY - h - 12
  if (x + w > window.innerWidth - 8) x = e.clientX - w - 14
  if (y < 8) y = e.clientY + 16
  el.style.left = x + 'px'
  el.style.top = y + 'px'
}

function hideTip() {
  tipVisible.value = false
}

// =================== 当日详情抽屉 ===================
const drawerVisible = ref(false)
const drawerDate = ref('')

const drawerRec = computed(() => (drawerDate.value ? recOf(drawerDate.value) : null))
const drawerTitle = computed(() => {
  if (!drawerDate.value) return ''
  const d = new Date(drawerDate.value + 'T00:00:00')
  return `${d.getMonth() + 1} 月 ${d.getDate()} 日`
})
const drawerWeek = computed(() => {
  if (!drawerDate.value) return ''
  return '周' + ['日', '一', '二', '三', '四', '五', '六'][new Date(drawerDate.value + 'T00:00:00').getDay()]
})
const drawerState = computed(() => {
  const r = drawerRec.value
  if (r?.trained) return '训练日'
  if (r?.restDay) return '休息日'
  return '未训练'
})

/**
 * 抽屉里的模板清单：年度接口只给当天练了哪些模板名 + 组数合计，
 * 逐动作明细来自模板接口（同一份备份），这里按名字对齐。
 */
const drawerTemplates = computed(() => {
  const rec = drawerRec.value
  if (!rec || !Array.isArray(rec.templates)) return []
  const tpl = templateList.value || []
  return rec.templates.map(name => {
    const hit = tpl.find(t => t.name === name)
    const sets = hit?.targetSets || 0
    const actions = (hit?.actions || []).map(a => ({ name: a.name, sets: a.sets, reps: a.reps }))
    return { name, sets, actions }
  })
})

/** 当月迷你日历：按抽屉日期所在月铺 */
const miniCells = computed(() => {
  if (!drawerDate.value) return []
  const d = new Date(drawerDate.value + 'T00:00:00')
  const y = d.getFullYear(), m = d.getMonth()
  const pad = (new Date(y, m, 1).getDay() + 6) % 7
  const dim = new Date(y, m + 1, 0).getDate()
  const out = []
  for (let i = 0; i < pad; i++) out.push({ blank: true, label: '', classes: '' })
  for (let day = 1; day <= dim; day++) {
    const iso = `${y}-${pad2(m + 1)}-${pad2(day)}`
    const rec = recOf(iso)
    const lv = levelOf(rec)
    const cls = []
    if (lv) cls.push('lv' + lv)
    if (iso === drawerDate.value) cls.push('sel')
    if (iso > todayStr) cls.push('is-future')
    out.push({ blank: false, label: day, classes: cls.join(' ') })
  }
  return out
})

const miniMonth = computed(() => (drawerDate.value ? new Date(drawerDate.value + 'T00:00:00').getMonth() + 1 : 0))
const miniTrained = computed(() => {
  if (!drawerDate.value) return 0
  const d = new Date(drawerDate.value + 'T00:00:00')
  const prefix = `${d.getFullYear()}-${pad2(d.getMonth() + 1)}`
  let n = 0
  for (const [k, v] of yearMap.value) if (k.startsWith(prefix) && v.trained) n++
  return n
})

function openDrawerFor(date) {
  drawerDate.value = date
  drawerVisible.value = true
}

function onHeatClick(e) {
  const cell = e.target.closest('.heat-cell')
  const date = cell?.dataset?.date
  if (!date || String(date).startsWith('pad')) return
  if (String(date) > todayStr) return
  // 抽屉里的逐动作明细依赖模板接口，首次打开补一次
  if (!templateList.value.length && activeTab.value !== 'template') loadTemplates()
  openDrawerFor(date)
}

function canShift(n) {
  if (!drawerDate.value) return false
  const d = new Date(drawerDate.value + 'T00:00:00')
  d.setDate(d.getDate() + n)
  const iso = localDateStr(d)
  return iso <= todayStr && iso >= `${yearQueryYear.value}-01-01` && iso <= `${yearQueryYear.value}-12-31`
}
function shiftDay(n) {
  if (!canShift(n)) return
  const d = new Date(drawerDate.value + 'T00:00:00')
  d.setDate(d.getDate() + n)
  drawerDate.value = localDateStr(d)
}

// =================== ③ 内容带 ===================
const activeTab = ref('backup')
const keyword = ref('')

const backupList = ref([])
const backupTotal = ref(0)
const backupQuery = reactive({ page: 1, size: 10 })

const shareList = ref([])
const shareTotal = ref(0)
const shareQuery = reactive({ page: 1, size: 10 })

const feedbackList = ref([])
const feedbackTotal = ref(0)
const feedbackQuery = reactive({ page: 1, size: 10 })

// 模板 / 动作是一次性全量接口，分页在前端切片
const templateList = ref([])
const actionList = ref([])
const localPage = reactive({ template: 1, action: 1 })
const localSize = reactive({ template: 10, action: 10 })

const kw = computed(() => keyword.value.trim().toLowerCase())
const match = (...fields) => !kw.value || fields.some(f => String(f ?? '').toLowerCase().includes(kw.value))

const filteredBackups = computed(() =>
  backupList.value.filter(r => match(r.fileName, r.id)))
const pagedBackups = computed(() => filteredBackups.value)

const filteredShare = computed(() =>
  shareList.value.filter(r => match(r.name, r.id)))
const pagedShare = computed(() => filteredShare.value)

const filteredFeedback = computed(() =>
  feedbackList.value.filter(r => match(r.title, r.id)))
const pagedFeedback = computed(() => filteredFeedback.value)

const filteredTemplates = computed(() =>
  templateList.value.filter(r => match(r.name)))
const pagedTemplates = computed(() => {
  const p = localPage.template, s = localSize.template
  return filteredTemplates.value.slice((p - 1) * s, p * s)
})

const filteredActions = computed(() =>
  actionList.value.filter(r => match(r.name, r.categoryName)))
const pagedActions = computed(() => {
  const p = localPage.action, s = localSize.action
  return filteredActions.value.slice((p - 1) * s, p * s)
})

const tabOptions = computed(() => [
  { name: 'backup', label: '备份', count: backupTotal.value || null },
  { name: 'template', label: '模板', count: templateList.value.length || null },
  { name: 'action', label: '动作', count: actionList.value.length || null },
  { name: 'feedback', label: '反馈', count: feedbackTotal.value || null },
])

const currentTabLabel = computed(() => {
  const hit = tabOptions.value.find(t => t.name === activeTab.value)
  return hit ? hit.label : ''
})

/** 统一分页器：四类数据源各有一套游标，这里只做分发 */
const pager = computed(() => {
  if (activeTab.value === 'backup') {
    return { page: backupQuery.page, size: backupQuery.size, total: backupTotal.value }
  }
  if (activeTab.value === 'share') {
    return { page: shareQuery.page, size: shareQuery.size, total: shareTotal.value }
  }
  if (activeTab.value === 'feedback') {
    return { page: feedbackQuery.page, size: feedbackQuery.size, total: feedbackTotal.value }
  }
  if (activeTab.value === 'template') {
    return { page: localPage.template, size: localSize.template, total: filteredTemplates.value.length }
  }
  return { page: localPage.action, size: localSize.action, total: filteredActions.value.length }
})

function onPageChange(p) {
  if (activeTab.value === 'backup') { backupQuery.page = p; return fetchBackups() }
  if (activeTab.value === 'share') { shareQuery.page = p; return fetchShare() }
  if (activeTab.value === 'feedback') { feedbackQuery.page = p; return fetchFeedback() }
  if (activeTab.value === 'template') { localPage.template = p; return }
  localPage.action = p
}

function onSizeChange(s) {
  if (activeTab.value === 'backup') { backupQuery.size = s; backupQuery.page = 1; return fetchBackups() }
  if (activeTab.value === 'share') { shareQuery.size = s; shareQuery.page = 1; return fetchShare() }
  if (activeTab.value === 'feedback') { feedbackQuery.size = s; feedbackQuery.page = 1; return fetchFeedback() }
  if (activeTab.value === 'template') { localSize.template = s; localPage.template = 1; return }
  localSize.action = s; localPage.action = 1
}

function switchTab(name) {
  activeTab.value = name
  keyword.value = ''
  hideTip()
  if (name === 'backup' && !backupList.value.length) fetchBackups()
  if (name === 'share' && !shareList.value.length) fetchShare()
  if (name === 'feedback' && !feedbackList.value.length) fetchFeedback()
  if (name === 'template' && !templateList.value.length) loadTemplates()
  if (name === 'action' && !actionList.value.length) loadActions()
}

// ---- 数据拉取 ----
async function fetchBackups() {
  if (!userId.value) return
  loading.backup = true
  try {
    const res = await getBackupList({ page: backupQuery.page, size: backupQuery.size, userId: userId.value })
    backupList.value = res?.records || []
    backupTotal.value = res?.total || 0
  } finally {
    loading.backup = false
  }
}

async function fetchShare() {
  if (!userId.value) return
  loading.share = true
  try {
    const res = await getUserShareTemplates(userId.value, { page: shareQuery.page, size: shareQuery.size })
    shareList.value = res?.records || []
    shareTotal.value = res?.total || 0
  } finally {
    loading.share = false
  }
}

async function fetchFeedback() {
  if (!userId.value) return
  loading.feedback = true
  try {
    const res = await getFeedbackPage({ page: feedbackQuery.page, size: feedbackQuery.size, userId: userId.value })
    feedbackList.value = res?.records || []
    feedbackTotal.value = res?.total || 0
  } finally {
    loading.feedback = false
  }
}

async function loadTemplates() {
  if (!userId.value) return
  loading.templates = true
  try {
    const res = await getUserTrainingTemplates(userId.value)
    templateList.value = Array.isArray(res) ? res : []
  } catch (e) {
    templateList.value = []
  } finally {
    loading.templates = false
  }
}

async function loadActions() {
  if (!userId.value) return
  loading.actions = true
  try {
    const res = await getUserTrainingActions(userId.value)
    actionList.value = Array.isArray(res) ? res : []
  } catch (e) {
    actionList.value = []
  } finally {
    loading.actions = false
  }
}

// ---- 备份预览 / 下载 ----
const previewVisible = ref(false)
const previewBackupId = ref(null)
const previewFileName = ref('')

function openBackupPreview(row) {
  if (!row?.id) return
  previewBackupId.value = row.id
  previewFileName.value = row.fileName || ''
  previewVisible.value = true
}

async function handleDownloadBackup(row) {
  if (!row?.id) return
  try {
    const blob = await downloadBackup(row.id)
    const url = window.URL.createObjectURL(new Blob([blob]))
    const link = document.createElement('a')
    link.href = url
    link.setAttribute('download', row.fileName || `backup_${row.id}.json`)
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    window.URL.revokeObjectURL(url)
  } catch (e) {
    // 错误已在 request 拦截器里提示
  }
}

// =================== 生命周期 ===================
/** 滚动时浮层会留在原地晃，干脆收掉 */
const mainScroller = () => document.querySelector('.app-main')

onMounted(async () => {
  if (!userId.value) {
    ElMessage.warning('缺少用户 id 参数')
    return
  }
  mainScroller()?.addEventListener('scroll', hideTip, { passive: true })
  await Promise.all([
    loadProfile(),
    loadStats(),
    loadYearCalendar(currentYear),
    fetchBackups(),
  ])
})

onUnmounted(() => {
  mainScroller()?.removeEventListener('scroll', hideTip)
  hideTip()
})

watch(() => route.query.id, async () => {
  if (!userId.value) return
  activeTab.value = 'backup'
  keyword.value = ''
  backupQuery.page = 1; shareQuery.page = 1; feedbackQuery.page = 1
  localPage.template = 1; localPage.action = 1
  shareList.value = []; feedbackList.value = []
  templateList.value = []; actionList.value = []
  drawerVisible.value = false
  await Promise.all([loadProfile(), loadStats(), loadYearCalendar(currentYear), fetchBackups()])
})
</script>

<style scoped>
/* ============================================================
 * 三条横带：身份带 / 画像带 / 内容带
 * 页面主体素面，玻璃留在外壳与控件上（全站规则）
 * ============================================================ */
.ud {
  --cell: 11px;
  --cell-gap: 2px;
  --ident-bg: rgba(249, 251, 255, .97);
  --scroll-thumb: rgba(16, 24, 40, .16);
  /* 这套变量原先由 glass-shell.css 提供。外壳已回档到旧骨架（theme.css），
     变量名不同，这里就地补一份，页面不再依赖任何玻璃样式表。 */
  --panel: rgba(255, 255, 255, .78);
  --panel-strong: rgba(255, 255, 255, .94);
  --panel-line: rgba(16, 24, 40, .07);
  --panel-line-strong: rgba(16, 24, 40, .12);
  --text-4: rgba(16, 24, 40, .42);
  --font-num: 'SF Mono', 'JetBrains Mono', ui-monospace, 'Menlo', monospace;
}
html.dark .ud {
  --ident-bg: rgba(15, 19, 28, .97);
  --scroll-thumb: rgba(255, 255, 255, .18);
  --panel: rgba(20, 24, 32, .72);
  --panel-strong: rgba(24, 29, 39, .92);
  --panel-line: rgba(255, 255, 255, .08);
  --panel-line-strong: rgba(255, 255, 255, .14);
  --text-4: rgba(255, 255, 255, .4);
}

.panel {
  background: var(--panel);
  border: 1px solid var(--panel-line);
  border-radius: 20px;
  box-shadow: 0 1px 2px rgba(16, 24, 40, .04), 0 18px 40px -28px rgba(16, 24, 40, .5);
}
html.dark .panel {
  box-shadow: 0 1px 2px rgba(0, 0, 0, .3), 0 20px 44px -30px rgba(0, 0, 0, .8);
}

.grow { flex: 1; }
.num-cell { font-variant-numeric: tabular-nums; }
.num-cell.muted, .muted { color: var(--text-3); }
.ellipsis-one { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

/* ---------- ① 身份带 ---------- */
.ident {
  position: sticky;
  /* main 顶部有 4px padding，吸顶时要盖住这条缝，否则内容会从上面穿出来 */
  top: -4px;
  z-index: 14;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 14px 18px;
  border-radius: 18px;
  border: 1px solid var(--panel-line);
  background: var(--ident-bg);
  /* 吸顶带必须吃满：它下面每帧都有内容穿过，backdrop-filter 会让浏览器
     对 1240×80 的区域逐帧重新模糊，是滚动掉帧的第二大来源。改成实色 + 轻投影。 */
  box-shadow: 0 10px 22px -20px rgba(24, 40, 80, .55);
}
html.dark .ident { border-color: var(--panel-line-strong); }

.avatar {
  width: 52px;
  height: 52px;
  flex: none;
  border-radius: 15px;
  background: color-mix(in srgb, var(--accent) 14%, transparent);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-size: 19px;
  font-weight: 700;
  overflow: hidden;
}
.avatar img { width: 100%; height: 100%; object-fit: cover; }

.ident-main { flex: 1; min-width: 0; }

.name-row { display: flex; align-items: baseline; gap: 10px; }
.name {
  margin: 0;
  font-size: 21px;
  font-weight: 750;
  letter-spacing: -.022em;
  color: var(--text);
}
.uid {
  font-size: 11.5px;
  color: var(--text-3);
  font-family: var(--font-num, ui-monospace, monospace);
  padding: 2px 7px;
  border-radius: 7px;
  background: rgba(16, 24, 40, .05);
}
html.dark .uid { background: rgba(255, 255, 255, .07); }

.chips { display: flex; align-items: center; flex-wrap: wrap; gap: 10px; margin-top: 7px; }
.chip { display: inline-flex; align-items: baseline; gap: 6px; font-size: 12px; }
.chip .k { color: var(--text-3); }
.chip .v { color: var(--text-2); font-variant-numeric: tabular-nums; }
.chip-div { width: 1px; height: 11px; background: var(--panel-line-strong); }

.ident-actions { display: flex; align-items: center; gap: 8px; }
.more-btn {
  width: 36px; height: 36px;
  border-radius: 12px;
  border: 1px solid var(--panel-line);
  background: var(--panel-strong);
  color: var(--text-2);
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
  transition: color .16s, border-color .16s;
}
.more-btn:hover { color: var(--text); border-color: var(--panel-line-strong); }
.danger-text { color: var(--danger, #F04438); }

/* ---------- ② 画像带 ---------- */
.portrait {
  display: grid;
  grid-template-columns: minmax(0, 8fr) minmax(0, 4fr);
  gap: 14px;
}

.card-head { display: flex; align-items: center; gap: 10px; }
.card-title { font-size: 13.5px; font-weight: 700; letter-spacing: -.01em; }
.card-sub { font-size: 11px; color: var(--text-3); }

.heat-card { padding: 16px 18px 14px; display: flex; flex-direction: column; }

.year-nav { display: inline-flex; align-items: center; gap: 2px; }
.nav-btn {
  width: 22px; height: 22px;
  border: 0; border-radius: 7px;
  background: transparent;
  color: var(--text-3);
  font-size: 14px;
  cursor: pointer;
}
.nav-btn:hover:not(:disabled) { background: rgba(16, 24, 40, .06); color: var(--text); }
html.dark .nav-btn:hover:not(:disabled) { background: rgba(255, 255, 255, .08); }
.nav-btn:disabled { opacity: .3; cursor: default; }
.year-label { font-size: 12px; color: var(--text-2); font-variant-numeric: tabular-nums; min-width: 34px; text-align: center; }

.heat-wrap { position: relative; display: flex; gap: 8px; margin-top: 12px; }
.heat-days {
  display: grid;
  grid-template-rows: repeat(7, var(--cell));
  gap: var(--cell-gap);
  padding-top: 18px;
  flex: 0 0 auto;
}
.heat-days span { font-size: 9px; line-height: var(--cell); color: var(--text-3); }
.heat-body { flex: 1; min-width: 0; }
.heat-months { position: relative; height: 18px; }
.heat-months span {
  position: absolute;
  top: 2px;
  font-size: 9.5px;
  color: var(--text-3);
  white-space: nowrap;
}
.heat-scroll { overflow: hidden; padding-bottom: 2px; }

/* 53 列铺满容器：列宽用 1fr 自适应，格子高度固定，任何宽度都不横滚、不溢出 */
.heat-grid {
  display: grid;
  grid-template-rows: repeat(7, auto);
  grid-auto-flow: column;
  grid-auto-columns: 1fr;
  gap: var(--cell-gap);
  width: 100%;
}
.heat-cell {
  width: 100%;
  aspect-ratio: 1;
  border-radius: 3px;
  background: rgba(16, 24, 40, .06);
  cursor: pointer;
  transition: transform .12s, filter .12s;
}
html.dark .heat-cell { background: rgba(255, 255, 255, .05); }
.heat-cell.lv1 { background: #cfe0ff; }
.heat-cell.lv2 { background: #9dbcff; }
.heat-cell.lv3 { background: #5b8ff9; }
.heat-cell.lv4 { background: #2f6bff; }
html.dark .heat-cell.lv1 { background: #1c2f52; }
html.dark .heat-cell.lv2 { background: #24437a; }
html.dark .heat-cell.lv3 { background: #2f6bff; }
html.dark .heat-cell.lv4 { background: #6ea0ff; }
.heat-cell.is-rest { box-shadow: inset 0 0 0 1px rgba(47, 107, 255, .26); }
html.dark .heat-cell.is-rest { box-shadow: inset 0 0 0 1px rgba(150, 180, 255, .22); }
.heat-cell.is-today { box-shadow: 0 0 0 1.5px var(--accent), 0 0 0 4px rgba(47, 107, 255, .16); }
.heat-cell.is-future { background: transparent; border: 1px dashed var(--panel-line-strong); cursor: default; }
.heat-cell.is-pad { background: transparent; border: 0; pointer-events: none; }
.heat-cell:hover { transform: scale(1.35); filter: brightness(1.06); }
.heat-cell.is-future:hover, .heat-cell.is-pad:hover { transform: none; filter: none; }

.heat-empty {
  margin-top: 8px;
  padding: 9px 12px;
  border-radius: 10px;
  border: 1px dashed var(--panel-line-strong);
  font-size: 11.5px;
  color: var(--text-3);
  text-align: center;
}

/* 里程碑 */
.miles { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-top: 16px; }
.miles .mi { position: relative; padding-top: 14px; }
.miles .mi::before {
  content: '';
  position: absolute;
  top: 0; left: 0; right: 0;
  height: 1px;
  background: var(--panel-line-strong);
}
.miles .mi i {
  position: absolute;
  top: -2.5px; left: 0;
  width: 6px; height: 6px;
  border-radius: 50%;
  background: var(--accent);
  box-shadow: 0 0 0 3px rgba(47, 107, 255, .14);
}
.miles .mi span { display: block; font-size: 11px; color: var(--text-3); margin-bottom: 3px; }
.miles .mi b { font-size: 13px; font-weight: 700; font-variant-numeric: tabular-nums; }

/* 节奏三数 */
.heat-facts {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px solid var(--panel-line);
}
.heat-facts .hf { display: flex; flex-direction: column; gap: 4px; }
.heat-facts .hf span { font-size: 11px; color: var(--text-3); }
.heat-facts .hf b { font-size: 15px; font-weight: 750; letter-spacing: -.01em; font-variant-numeric: tabular-nums; }
.heat-facts .hf b i { font-style: normal; font-size: 11px; font-weight: 500; color: var(--text-3); margin-left: 5px; letter-spacing: 0; }

.heat-foot {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 12px;
  padding-top: 11px;
  border-top: 1px solid var(--panel-line);
}
.heat-foot .sum { font-size: 12px; color: var(--text-2); }
.heat-foot .sum b { font-size: 13px; color: var(--text); font-weight: 700; font-variant-numeric: tabular-nums; }
.legend { display: inline-flex; align-items: center; gap: 4px; font-size: 10.5px; color: var(--text-3); }
.legend .lg { width: 11px; height: 11px; border-radius: 3px; background: rgba(16, 24, 40, .06); }
html.dark .legend .lg { background: rgba(255, 255, 255, .05); }
.legend .lg.lv1 { background: #cfe0ff; }
.legend .lg.lv2 { background: #9dbcff; }
.legend .lg.lv3 { background: #5b8ff9; }
.legend .lg.lv4 { background: #2f6bff; }
html.dark .legend .lg.lv1 { background: #1c2f52; }
html.dark .legend .lg.lv2 { background: #24437a; }
html.dark .legend .lg.lv3 { background: #2f6bff; }
html.dark .legend .lg.lv4 { background: #6ea0ff; }

/* 右卡：三指标 + 部位横条 */
.side-card { padding: 16px 18px; display: flex; flex-direction: column; }
.metric {
  display: grid;
  grid-template-columns: 78px auto;
  align-items: baseline;
  column-gap: 10px;
  padding: 12px 0;
  border-bottom: 1px dashed var(--panel-line);
}
.side-card .metric:first-of-type { padding-top: 14px; }
.metric .lab { font-size: 11.5px; color: var(--text-3); }
.metric .num { font-size: 27px; font-weight: 750; letter-spacing: -.03em; line-height: 1; font-variant-numeric: tabular-nums; }
.metric .num small { font-size: 12px; font-weight: 600; color: var(--text-3); margin-left: 2px; }
.metric .note { grid-column: 2; font-size: 10.5px; color: var(--text-3); margin-top: 4px; font-variant-numeric: tabular-nums; }

.parts { margin-top: 14px; }
.parts-head { display: flex; align-items: baseline; gap: 8px; font-size: 11.5px; color: var(--text-2); margin-bottom: 8px; }

.part {
  display: grid;
  grid-template-columns: 30px minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  padding: 3.5px 0;
}
.part .pn { font-size: 11.5px; color: var(--text-2); }
.part .pt { height: 8px; border-radius: 99px; background: rgba(16, 24, 40, .05); overflow: hidden; }
html.dark .part .pt { background: rgba(255, 255, 255, .07); }
.part .pt i { display: block; height: 100%; border-radius: 99px; transition: width .4s cubic-bezier(.22, .61, .36, 1); }
.part .pv {
  font-size: 11px;
  color: var(--text-2);
  font-variant-numeric: tabular-nums;
  min-width: 76px;
  text-align: right;
}
.part .pv em { font-style: normal; color: var(--text-3); margin-left: 5px; }

/* ---------- ③ 内容带 ---------- */
.content { padding: 14px 16px 6px; }
.content-bar { display: flex; align-items: center; gap: 10px; margin-bottom: 4px; }
.content-search { width: 210px; }

.seg-btn i {
  font-style: normal;
  margin-left: 5px;
  font-size: 10.5px;
  opacity: .55;
  font-variant-numeric: tabular-nums;
}

.ud-table {
  background: transparent;
  --el-table-bg-color: transparent;
  --el-table-tr-bg-color: transparent;
  --el-table-header-bg-color: transparent;
  --el-table-row-hover-bg-color: rgba(16, 24, 40, .028);
  --el-table-border-color: transparent;
}
.ud-table :deep(.el-table__inner-wrapper::before) { display: none; }
.ud-table :deep(th.el-table__cell) {
  background: transparent;
  font-weight: 600;
  color: var(--text-3);
  font-size: 11.5px;
  border-bottom: 1px solid var(--panel-line-strong);
}
.ud-table :deep(td.el-table__cell) {
  background: transparent;
  border-bottom: 1px solid var(--panel-line);
  padding: 6px 0;
}
.ud-table :deep(.cell) { padding: 0 10px; line-height: 1.35; }
.ud-table :deep(.el-table__empty-block) { background: transparent; }

.cell-main {
  font-size: 13px;
  color: var(--text);
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 7px;
}
.cell-sub {
  font-size: 11px;
  color: var(--text-3);
  margin-top: 3px;
  font-variant-numeric: tabular-nums;
}
.color-dot { width: 7px; height: 7px; border-radius: 50%; flex: none; }

.link-btn {
  border: 0;
  background: transparent;
  padding: 0 6px;
  font-size: 12px;
  color: var(--accent);
  cursor: pointer;
  border-radius: 6px;
}
.link-btn:hover { text-decoration: underline; }

.cat-tag {
  display: inline-block;
  padding: 1px 7px;
  border-radius: 6px;
  font-size: 10.5px;
  color: var(--text-2);
  background: rgba(16, 24, 40, .05);
}
html.dark .cat-tag { background: rgba(255, 255, 255, .07); }

.dot {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--text-2);
  white-space: nowrap;
}
.dot i { width: 6px; height: 6px; border-radius: 50%; background: var(--text-4, #98a2b3); }
.dot.ok i { background: #12B76A; }
.dot.busy i { background: #F79009; }
.dot.no i { background: #F04438; }
.dot.idle i { background: #98a2b3; }

.status-ok { color: #12B76A; }

.content-pager {
  display: flex;
  justify-content: flex-end;
  padding: 9px 0 9px;
}
.content-pager :deep(.el-pagination) { --el-pagination-bg-color: transparent; }

/* ---------- 热力图浮层 ---------- */
.heat-tip {
  position: fixed;
  z-index: 60;
  width: 210px;
  padding: 9px 11px;
  border-radius: 12px;
  background: var(--panel-strong);
  border: 1px solid var(--panel-line-strong);
  box-shadow: 0 12px 32px -12px rgba(16, 24, 40, .45);
  /* 浮层底色已经 96% 不透明，模糊看不出来，只是白烧 GPU */
  pointer-events: none;
  opacity: 0;
  transform: translateY(4px);
  transition: opacity .14s, transform .14s;
}
.heat-tip.on { opacity: 1; transform: translateY(0); }
.tip-date { font-size: 11px; color: var(--text-3); font-variant-numeric: tabular-nums; margin-bottom: 4px; }
.tip-line { font-size: 11.5px; color: var(--text-2); line-height: 1.55; }
.tip-line b { color: var(--text); font-weight: 650; }

/* ---------- 抽屉（内容在 <style> 末尾的非 scoped 块里，drawer 会 teleport 到 body） ---------- */

/* ---------- 响应式 ---------- */
@media (max-width: 1180px) {
  .portrait { grid-template-columns: 1fr; }
  .ud { --cell: 10px; }
}
@media (max-width: 820px) {
  .ident { flex-wrap: wrap; }
  .chips { gap: 8px; }
  .chip-div { display: none; }
  .content-bar { flex-wrap: wrap; }
  .content-search { width: 100%; }
}
</style>

<!-- 抽屉走 teleport 到 body，scoped 样式够不着，这一段必须是全局的 -->
<style>
<style>
/* 分段控件（备份 / 模板 / 动作 / 反馈）：这套样式原在 glass-shell.css，
   外壳回档到旧骨架后就地补一份，选择器收在 .ud 里不外溢。 */
.ud .seg {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 2px;
  background: rgba(16, 24, 40, .05);
  border: 1px solid rgba(16, 24, 40, .05);
  border-radius: 12px;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, .55);
}

.ud .seg-btn {
  height: 28px;
  padding: 0 13px;
  border: none;
  background: transparent;
  border-radius: 10px;
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: .01em;
  cursor: pointer;
  transition: background .16s ease, color .16s ease, box-shadow .16s ease;
}

.ud .seg-btn:hover {
  color: var(--text);
  background: rgba(16, 24, 40, .045);
}

.ud .seg-btn.on {
  background: var(--panel-strong);
  color: var(--text);
  font-weight: 700;
  box-shadow: 0 2px 6px -2px rgba(16, 24, 40, .2), inset 0 1px 0 rgba(255, 255, 255, .8);
}

html.dark .ud .seg {
  background: rgba(255, 255, 255, .05);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, .06);
}

html.dark .ud .seg-btn:hover {
  background: rgba(255, 255, 255, .07);
}

/* 身份带的「⋯」菜单：贴 body 渲染，scoped 够不着，单独放全局块 */
.el-popper.ud-more-menu {
  border-radius: 14px !important;
  padding: 6px !important;
  overflow: hidden;
}
.el-popper.ud-more-menu .el-dropdown-menu { padding: 0; }
.el-popper.ud-more-menu .el-dropdown-menu__item {
  border-radius: 9px;
  padding: 9px 12px;
  font-size: 13px;
  line-height: 1.2;
}
.el-popper.ud-more-menu .el-popper__arrow { display: none; }

.ud-drawer .el-drawer {
  border-radius: 24px 0 0 24px;
  background: rgba(255, 255, 255, .94);
  border-left: 1px solid rgba(255, 255, 255, .7);
  box-shadow: -20px 30px 70px -40px rgba(24, 40, 80, .8);
  /* 92% 白底上再糊 24px，肉眼零差别，却是整屏 100vh 的逐帧模糊 */
}
html.dark .ud-drawer .el-drawer {
  background: rgba(20, 25, 35, .92);
  border-left-color: rgba(255, 255, 255, .1);
  box-shadow: -20px 30px 70px -40px rgba(0, 0, 0, .9);
}
.ud-drawer .el-drawer__body {
  display: flex;
  flex-direction: column;
  padding: 0;
  overflow: hidden;
}

.ud-drawer .dr-head { padding: 20px 20px 14px; border-bottom: 1px solid var(--panel-line); }
.ud-drawer .dr-date { display: flex; align-items: baseline; gap: 8px; }
.ud-drawer .dr-date b { font-size: 19px; font-weight: 750; letter-spacing: -.02em; color: var(--text); }
.ud-drawer .dr-date span { font-size: 12px; color: var(--text-3); }
.ud-drawer .dr-state { margin-top: 8px; }

/* 抽屉里的状态点也要复制一份：scoped 的 .dot 够不到 teleport 内容 */
.ud-drawer .dot {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11.5px;
  color: var(--text-2);
  white-space: nowrap;
}
.ud-drawer .dot i { width: 6px; height: 6px; border-radius: 50%; background: #98a2b3; }
.ud-drawer .dot.ok i { background: #12b76a; }
.ud-drawer .dot.idle i { background: #98a2b3; }

.ud-drawer .dr-body { flex: 1; overflow-y: auto; padding: 14px 20px; }
.ud-drawer .dr-body::-webkit-scrollbar { width: 8px; }
.ud-drawer .dr-body::-webkit-scrollbar-thumb {
  background: transparent;
  border: 3px solid transparent;
  border-radius: 99px;
  background-clip: content-box;
}
.ud-drawer .dr-body:hover::-webkit-scrollbar-thumb {
  background: rgba(16, 24, 40, .16);
  background-clip: content-box;
}

.ud-drawer .tpl-block {
  border: 1px solid var(--panel-line);
  border-radius: 13px;
  padding: 11px 12px;
  margin-bottom: 9px;
  background: rgba(16, 24, 40, .02);
}
html.dark .ud-drawer .tpl-block { background: rgba(255, 255, 255, .04); }
.ud-drawer .tpl-h { display: flex; align-items: center; justify-content: space-between; }
.ud-drawer .tpl-h b { font-size: 13px; color: var(--text); }
.ud-drawer .tpl-h span { font-size: 11px; color: var(--text-3); font-variant-numeric: tabular-nums; }
.ud-drawer .tpl-acts { margin-top: 7px; display: flex; flex-wrap: wrap; gap: 5px; }
.ud-drawer .tpl-acts span {
  font-size: 11px;
  color: var(--text-2);
  padding: 2.5px 7px;
  border-radius: 6px;
  background: rgba(16, 24, 40, .045);
}
html.dark .ud-drawer .tpl-acts span { background: rgba(255, 255, 255, .07); }

.ud-drawer .sum-row { display: flex; gap: 9px; margin-top: 12px; }
.ud-drawer .sum-row div {
  flex: 1;
  border-radius: 11px;
  padding: 9px 11px;
  border: 1px solid var(--panel-line);
}
.ud-drawer .sum-row b { display: block; font-size: 16px; font-weight: 750; font-variant-numeric: tabular-nums; color: var(--text); }
.ud-drawer .sum-row span { font-size: 10.5px; color: var(--text-3); }

.ud-drawer .mini-cal { margin-top: 16px; }
.ud-drawer .mc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11.5px;
  color: var(--text-3);
  margin-bottom: 8px;
}
.ud-drawer .mc-grid { display: grid; grid-template-columns: repeat(7, 30px); gap: 4px; justify-content: start; }
.ud-drawer .mc-grid span {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  background: rgba(16, 24, 40, .06);
  display: grid;
  place-items: center;
  font-size: 10px;
  font-weight: 600;
  color: var(--text-3);
  font-variant-numeric: tabular-nums;
}
html.dark .ud-drawer .mc-grid span { background: rgba(255, 255, 255, .05); }
.ud-drawer .mc-grid.mc-lbl span {
  background: transparent;
  height: 14px;
  font-size: 9.5px;
  font-weight: 500;
  color: #98a2b3;
}
.ud-drawer .mc-grid span.lv1 { background: #cfe0ff; color: #fff; }
.ud-drawer .mc-grid span.lv2 { background: #9dbcff; color: #fff; }
.ud-drawer .mc-grid span.lv3 { background: #5b8ff9; color: #fff; }
.ud-drawer .mc-grid span.lv4 { background: #2f6bff; color: #fff; }
html.dark .ud-drawer .mc-grid span.lv1 { background: #1c2f52; }
html.dark .ud-drawer .mc-grid span.lv2 { background: #24437a; }
html.dark .ud-drawer .mc-grid span.lv3 { background: #2f6bff; }
html.dark .ud-drawer .mc-grid span.lv4 { background: #6ea0ff; }
.ud-drawer .mc-grid span.sel { box-shadow: 0 0 0 1.5px #2f6bff, 0 0 0 3.5px rgba(255, 255, 255, .9); }
html.dark .ud-drawer .mc-grid span.sel { box-shadow: 0 0 0 1.5px #2f6bff, 0 0 0 3.5px rgba(16, 20, 28, .9); }
.ud-drawer .mc-grid span.is-future {
  background: transparent;
  border: 1px dashed var(--panel-line-strong);
  color: #98a2b3;
}

.ud-drawer .dr-foot { display: flex; gap: 8px; padding: 12px 20px 18px; border-top: 1px solid var(--panel-line); }
.ud-drawer .dr-foot button {
  flex: 1;
  height: 34px;
  border-radius: 10px;
  border: 1px solid var(--panel-line);
  background: transparent;
  color: var(--text-2);
  font-size: 12px;
  cursor: pointer;
  transition: color .16s, border-color .16s;
}
.ud-drawer .dr-foot button:hover:not(:disabled) { color: var(--text); border-color: var(--panel-line-strong); }
.ud-drawer .dr-foot button:disabled { opacity: .4; cursor: default; }
</style>

