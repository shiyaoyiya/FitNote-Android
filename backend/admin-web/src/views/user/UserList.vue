<!--
 * ============================================================
 * 页面：C 端用户列表（小程序注册用户管理）
 * 路由：/user/list（后端菜单表下发，侧边栏"用户管理 → 用户列表"）
 * 职责：分页查看小程序端注册用户；支持按用户名/邮箱搜索；
 *       用户列只展示「头像 + 用户名」，次行展示登录方式与脱敏邮箱；
 *       展示用户的累计训练天数与训练容量；
 *       操作支持：跳转用户画像详情页、删除用户（后端逻辑删除，用于清理测试账号）。
 * 数据流：
 *   GET /admin/user/list          分页查询用户（keyword/page/size）
 *   DELETE /admin/user/{id}       删除用户（逻辑删除，sys_user.deleted=1）
 *   详情跳转：router.push('/user/detail?id=xx')，该路由在 permission store 中硬编码补充（不在菜单树）。
 *   删除按钮显隐受 v-hasPerm="'user:status'" 控制（后端另限超级管理员）。
 * 展示形态：v3 主题样板页 —— 宽表格改为「两行式列表行」，
 *   主信息（用户名）加粗、副信息（登录方式/脱敏邮箱）降到第二行；
 *   状态列随封禁功能一起下线，桌面端 5 列铺满，横向滚动不再是必需。
 * ============================================================
 -->
<template>
  <div class="page-wrap">
    <!-- 工具条：搜索 + 计数 + 重置（不是卡片，吸顶）；状态列已随封禁功能一起下线 -->
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索用户名 / 邮箱"
        clearable
        class="search-input"
        :prefix-icon="Search"
        @input="debouncedSearch"
        @keyup.enter="handleSearch"
      />
      <span class="spacer"></span>
      <span class="count">显示 {{ tableData.length }} / {{ total }} 条</span>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <!-- 列表：六列统一左对齐，竖向对齐成一条条清晰的起始线 -->
    <el-card shadow="never" class="list-card">
      <div class="list-head">
        <div>用户</div>
        <div>登录方式</div>
        <div>注册时间</div>
        <div>训练天数</div>
        <div>训练容量</div>
        <div>操作</div>
      </div>

      <div v-loading="loading" class="list-body">
        <div v-if="!tableData.length && !loading" class="empty">没有匹配的用户</div>

        <div
          v-for="row in tableData"
          :key="row.id"
          class="row"
          @click="goDetail(row)"
        >
          <div class="who">
            <div class="avatar">
              <img
                v-if="avatarSrc(row)"
                :src="avatarSrc(row)"
                alt=""
                @error="markAvatarBroken(row.id)"
              />
              <span v-else>{{ avatarInitial(row.username) }}</span>
            </div>
            <div class="who-text">
              <div class="t1">{{ row.username || '用户#' + row.id }}</div>
            </div>
          </div>

          <div class="meta">
            {{ loginTypeText(row.loginType) }}
            <span class="sub">{{ row.emailBound ? row.emailMasked : '未绑定邮箱' }}</span>
          </div>

          <div class="meta num">{{ formatTime(row.registerTime) }}</div>

          <div class="num">{{ row.totalTrainDays ?? 0 }} 天</div>
          <div class="num">{{ formatVolume(row.totalVolumeKg) }} kg</div>

          <!-- 操作列：阻止冒泡，避免点按钮时同时触发整行跳转 -->
          <div class="ops" @click.stop>
            <button class="op-btn" type="button" @click="goDetail(row)">详情</button>
            <button
              class="op-btn danger"
              type="button"
              v-hasPerm="'user:status'"
              @click="handleDelete(row)"
            >删除</button>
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
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { debounce } from '@/utils/debounce'
import { resolveAvatarUrl, avatarInitial } from '@/utils/avatar'
import { Search, Refresh } from '@element-plus/icons-vue'
// 用户列表/删除接口（@/api/user.js）
import { getUserList, deleteUser } from '@/api/user'

const router = useRouter()
const loading = ref(false)
const tableData = ref([])
const total = ref(0)

// 头像加载失败（文件被清理、外链失效等）的用户 id：这些行走首字母兜底，不再重复请求坏链接
const brokenAvatars = ref(new Set())

/** 行头像地址：取用户真实 avatarUrl；加载失败过的直接返回空，走首字母 */
function avatarSrc(row) {
  if (!row?.avatarUrl || brokenAvatars.value.has(row.id)) return ''
  return resolveAvatarUrl(row.avatarUrl)
}

/** 标记某行头像已失效 */
function markAvatarBroken(id) {
  brokenAvatars.value.add(id)
}

// 查询条件：keyword 用户名/昵称模糊；状态筛选已下线（平台不再区分封禁态）
const query = reactive({
  keyword: '',
  page: 1,
  size: 10
})

/** 时间格式：后端 LocalDateTime 序列化成 2026-11-02T14:20:00，截到分钟展示 */
function formatTime(t) {
  if (!t) return '—'
  const s = String(t).replace('T', ' ')
  return s.length >= 16 ? s.slice(0, 16) : s
}

/** 训练容量(kg)千分位格式化；非法值显示 '0' */
function formatVolume(v) {
  if (v === null || v === undefined || isNaN(Number(v))) return '0'
  return Number(v).toLocaleString()
}

function loginTypeText(t) {
  if (t === 1) return '用户名密码'
  if (t === 2) return '微信登录'
  return '未知方式'
}

function goDetail(row) {
  router.push({ path: '/user/detail', query: { id: row.id } })
}

/** 拉取用户分页：GET /admin/user/list */
async function fetchList() {
  loading.value = true
  try {
    const res = await getUserList({ ...query })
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

/** 输入即搜：300ms 防抖，避免每敲一个字符就打一次接口 */
const debouncedSearch = debounce(handleSearch, 300)

function handleReset() {
  query.keyword = ''
  query.page = 1
  query.size = 10
  fetchList()
}

/** 删除用户：DELETE /admin/user/{id}（后端逻辑删除），二次确认后重拉列表；取消确认时静默忽略 */
async function handleDelete(row) {
  const name = row.username || row.id
  try {
    await ElMessageBox.confirm(
      `确定删除用户「${name}」吗？该账号将无法再登录，其备份与模板数据仍会保留在数据库中。`,
      '删除用户',
      { type: 'error', confirmButtonText: '确认删除', cancelButtonText: '取消' }
    )
    await deleteUser(row.id)
    ElMessage.success('已删除')
    // 删掉的是本页最后一条时回退一页，避免停在空页
    if (tableData.value.length === 1 && query.page > 1) query.page -= 1
    fetchList()
  } catch (e) {
    // 用户点取消（ElMessageBox reject 'cancel'），不弹错误提示
    if (e === 'cancel' || e?.toString?.().includes('cancel')) return
  }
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

.search-input {
  flex: 1;
  max-width: 420px;
}

.spacer { flex: 1; }

.count {
  font-size: 12px;
  color: var(--text-3);
}

/* 状态分段：比下拉更快，一眼看到有几个选项 */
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

/* 6 列按 10 份分配：前五列各 1.6 份、操作列 2 份，列间距统一 32px ——
   这样整行是均匀的栅格，不会出现"左边一大片空白、右边挤成一堆" */
.list-head,
.row {
  display: grid;
  grid-template-columns:
    minmax(0, 1.6fr)   /* 用户 */
    minmax(0, 1.6fr)   /* 登录方式 */
    minmax(0, 1.6fr)   /* 注册时间 */
    minmax(0, 1.6fr)   /* 训练天数 */
    minmax(0, 1.6fr)   /* 训练容量 */
    minmax(0, 2fr);    /* 操作 */
  align-items: center;
  gap: 32px;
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
  cursor: pointer;
  transition: background .12s;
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
  overflow: hidden;
}

/* 有真实头像时铺满圆角方块；object-fit 防止非方图变形 */
.avatar img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.who-text { min-width: 0; }

.t1, .t2 {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.t1 { font-weight: 600; color: var(--text); }
.t2 { font-size: 12.5px; color: var(--text-3); }

.meta {
  font-size: 13px;
  color: var(--text-2);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.meta .sub {
  display: block;
  font-size: 12px;
  color: var(--text-3);
}

/* 全列左对齐：数字列也走同一条起始线 */
.num {
  font-variant-numeric: tabular-nums;
  color: var(--text-2);
  text-align: left;
}

/* 操作列：两个轻文字按钮左对齐，与上方表头同一竖线起头 */
.ops {
  display: flex;
  justify-content: flex-start;
  align-items: center;
  gap: 14px;
}

.op-btn {
  border: none;
  background: transparent;
  padding: 4px 0;
  font-size: 13px;
  color: var(--accent);
  cursor: pointer;
  line-height: 1;
}

.op-btn:hover { text-decoration: underline; }

.op-btn.danger { color: var(--danger); }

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

/* 窄屏：隐藏登录方式与注册时间，只留 用户 / 训练天数 / 训练容量 / 操作 */
@media (max-width: 1200px) {
  .list-head, .row {
    grid-template-columns: minmax(0, 2fr) 96px 140px 104px;
    gap: 20px;
  }
  .list-head > :nth-child(2),
  .row > :nth-child(2),
  .list-head > :nth-child(3),
  .row > :nth-child(3) {
    display: none;
  }
}
</style>
