<!--
 * ============================================================
 * 页面：管理后台登录页
 * 路由：/login（静态路由 constantRoutes 中注册，未登录时由 utils/permission.js 路由守卫跳转至此）
 * 职责：
 *   1) 输入用户名/密码登录；
 *   2) 用 el-autocomplete 展示本地 localStorage 保存过的账号，点选自动填充密码；
 *   3) 登录成功后由 userStore.login() 完成 token/admin/menus 持久化 + 动态路由注入，
 *      再按 route.query.redirect 跳回原目标页。
 * 数据流：
 *   登录请求：POST /auth/admin/login {username, password} → 返回 {token, expiresIn, admin, menus}
 *   token/admin/menus/permsSetArr 通过 pinia-plugin-persistedstate 持久化到 localStorage；
 *   成功后 permissionStore.generateRoutes(menus) 调 router.addRoute 把后端菜单动态注册进路由表；
 *   本页不直接写 token，全部交给 userStore 处理。
 * 备注：云端部署后 admin/auditor 两个旧演示账号已停用，本页不再提示默认测试账号。
 * ============================================================
 -->
<template>
  <div class="login-container">
    <!-- 登录页专属背景层：模糊大图 + 深色渐变遮罩，营造玻璃拟态氛围 -->
    <div class="login-bg"></div>
    <div class="login-bg-overlay"></div>

    <div class="login-card glass-card">
      <!-- 头部 Logo + 标题 -->
      <div class="login-header">
        <div class="logo-icon">
          <img src="/logo.png" alt="FitNote" class="logo-img" />
        </div>
        <h2 class="login-title">FitNote 管理后台</h2>
        <p class="login-subtitle">健身笔记 · 云端管理系统</p>
      </div>

      <!-- 登录表单：用户名用 autocomplete 组件支持历史账号下拉 -->
      <el-form :model="form" :rules="rules" ref="fRef" label-width="80px" size="large" class="login-form">
        <el-form-item label="用户名" prop="username">
          <!-- fetch-suggestions 从本地 savedAccounts 过滤；value-key 绑定 username 作为回填字段 -->
          <el-autocomplete
            v-model="form.username"
            :fetch-suggestions="queryAccounts"
            :prefix-icon="User"
            placeholder="请输入用户名"
            class="login-autocomplete"
            value-key="username"
            :trigger-on-focus="true"
            clearable
            popper-class="login-account-popper"
            @select="handleAccountSelect"
          >
            <!-- 下拉项自定义渲染：昵称 + 用户名 双行 -->
            <template #default="{ item }">
              <div class="account-suggestion">
                <el-icon :size="16"><UserFilled /></el-icon>
                <span class="suggestion-name">{{ item.nickname || item.username }}</span>
                <span class="suggestion-account">{{ item.username }}</span>
              </div>
            </template>
          </el-autocomplete>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input show-password v-model="form.password" placeholder="请输入密码" :prefix-icon="Lock" class="glass-input" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" style="width:100%" :loading="loading" @click="submit" class="glass-btn-primary login-btn">
            <span>登 录</span>
          </el-button>
        </el-form-item>
      </el-form>
    </div>
  </div>
</template>

<script setup>
import { reactive, ref, onMounted, nextTick } from 'vue'
import { useRoute, useRouter } from 'vue-router'
// userStore 里封装了 login/logout：写 token、拉菜单、动态 addRoute、跳首页
import { useUserStore } from '@/store/modules/user'
import { User, Lock, UserFilled } from '@element-plus/icons-vue'

// localStorage key：缓存登录过的账号，下次打开自动填充
const SAVED_ACCOUNTS_KEY = 'fitnote_saved_accounts'

// 首次访问时下拉为空，不再内置默认演示账号（云端原 admin/auditor 已停用）
const DEFAULT_ACCOUNTS = []

const userStore = useUserStore()
const route = useRoute()      // 读 query.redirect：被路由守卫踢回登录前想去的页面
const router = useRouter()
const form = reactive({ username: '', password: '' })
const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}
const fRef = ref(null)
const loading = ref(false)
const savedAccounts = ref([])   // autocomplete 下拉数据源

// 云端已停用的旧演示账号：即便浏览器 localStorage 里还留着，也不再出现在下拉里
const DISABLED_ACCOUNTS = ['admin', 'auditor']

function isDisabledAccount(username) {
  return DISABLED_ACCOUNTS.includes(String(username || '').trim().toLowerCase())
}

/** 从 localStorage 读历史账号；顺手清掉已停用的旧账号，解析失败则按空列表处理 */
function loadSavedAccounts() {
  try {
    const raw = localStorage.getItem(SAVED_ACCOUNTS_KEY)
    if (raw) {
      const parsed = JSON.parse(raw) || []
      const list = parsed.filter(a => a && !isDisabledAccount(a.username))
      // 过滤后与原始条数不同，说明清掉了旧账号，同步回写避免下次又读出来
      if (list.length !== parsed.length) {
        localStorage.setItem(SAVED_ACCOUNTS_KEY, JSON.stringify(list))
      }
      savedAccounts.value = list.length > 0 ? list : [...DEFAULT_ACCOUNTS]
    } else {
      savedAccounts.value = [...DEFAULT_ACCOUNTS]
    }
  } catch {
    savedAccounts.value = [...DEFAULT_ACCOUNTS]
  }
}

/**
 * 登录成功后把当前账号写回 localStorage：
 *   - 去重后 unshift 到最前（最近使用优先）；
 *   - 最多保留 10 条，避免无限膨胀。
 */
function saveAccount(username, password, nickname, role) {
  // 已停用的旧账号不写进本地缓存，避免它继续留在下拉里
  if (isDisabledAccount(username)) return
  const list = savedAccounts.value.filter(a => a && !isDisabledAccount(a.username) && a.username !== username)
  list.unshift({ username, password, nickname, role })
  if (list.length > 10) list.length = 10
  savedAccounts.value = list
  localStorage.setItem(SAVED_ACCOUNTS_KEY, JSON.stringify(list))
}

/** el-autocomplete 回调：按输入串模糊匹配用户名/昵称，无输入时返回全部历史账号 */
function queryAccounts(queryString, cb) {
  const results = queryString
    ? savedAccounts.value.filter(a =>
        a.username.toLowerCase().includes(queryString.toLowerCase()) ||
        (a.nickname && a.nickname.toLowerCase().includes(queryString.toLowerCase()))
      )
    : savedAccounts.value
  cb(results)
}

/** 下拉选中某条历史账号：自动回填用户名 + 密码，省得手打 */
function handleAccountSelect(item) {
  form.username = item.username
  form.password = item.password || ''
  // 点选下拉项时，输入框 blur 会先于 select 触发，按空值跑出"请输入用户名/密码"的红错；
  // 这里等 DOM 写完后清掉两个字段的过期校验态，避免已经填好还挂着红字。
  nextTick(() => {
    fRef.value?.clearValidate(['username', 'password'])
  })
}

// 页面挂载即加载历史账号，保证打开就能看到下拉
onMounted(() => {
  loadSavedAccounts()
})

/**
 * 提交登录：
 *   1) 表单校验 → 2) userStore.login(form) 内部走 POST /auth/admin/login，
 *      把 token/admin/menus 写进 pinia 并持久化，同时调 permissionStore 动态注册路由；
 *   3) 把本次账号缓存到 localStorage；
 *   4) 若 URL 上带 ?redirect=xxx（路由守卫踢过来的原目标），跳回该页；否则由 store 内部 push 第一个菜单。
 */
async function submit() {
  const ok = await fRef.value.validate().catch(() => false)
  if (!ok) return
  loading.value = true
  try {
    const res = await userStore.login(form)
    saveAccount(form.username, form.password, res?.admin?.nickname || form.username, res?.admin?.role)
    ElMessage.success(`欢迎回来，${userStore.admin?.nickname || form.username}`)
    const redirect = route.query.redirect
    if (redirect && typeof redirect === 'string') {
      router.replace(redirect)
    }
  } catch (e) {
    ElMessage.error(e?.message || '登录失败，请检查账号密码')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-container {
  height: 100vh;
  position: relative;
  z-index: 1;
  overflow: hidden;
}

/* 登录页背景：用 public/login.jpg 离线烘焙的 login-light.jpg / login-dark.jpg
   （模糊 + 与主题底色混合，运行时不做任何 filter，零开销）。
   登录页是形象页、没有密集数据，所以照片占比给到 12%，比内页的 5% 更明显。 */
.login-bg {
  position: fixed;
  inset: -20px;
  background: url('/login-light.jpg') center center / cover no-repeat;
  z-index: 0;
  pointer-events: none;
}

html.dark .login-bg {
  background-image: url('/login-dark.jpg');
}

.login-bg-overlay {
  display: none;
}

.login-card {
  position: absolute;
  left: 55vw;
  top: 50%;
  transform: translateY(-50%);
  width: 380px;
  max-width: calc(100vw - 65vw);
  padding: 36px 32px 28px;
  box-sizing: border-box;
  animation: login-card-in 0.6s cubic-bezier(0.16, 1, 0.3, 1);
  z-index: 2;
}

@keyframes login-card-in {
  from {
    opacity: 0;
    transform: translateY(-50%) translateX(40px);
  }
  to {
    opacity: 1;
    transform: translateY(-50%) translateX(0);
  }
}

.login-header {
  text-align: center;
  margin-bottom: 28px;
}

.logo-icon {
  width: 64px;
  height: 64px;
  margin: 0 auto 16px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid var(--glass-border);
  display: flex;
  align-items: center;
  justify-content: center;
}

.logo-img {
  display: block;
  width: 54px;
  height: 54px;
  object-fit: contain;
}

.login-title {
  font-size: 24px;
  font-weight: 700;
  color: var(--glass-text);
  margin: 0 0 6px 0;
  letter-spacing: 0.5px;
}

.login-subtitle {
  font-size: 13px;
  color: var(--glass-text-muted);
  margin: 0;
}

.login-form {
  margin-bottom: 8px;
}

.login-autocomplete {
  width: 100%;
}

.account-suggestion {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 0;
}

.suggestion-name {
  font-weight: 600;
  color: var(--glass-text);
}

.suggestion-account {
  font-size: 12px;
  color: var(--glass-text-muted);
  font-family: 'SF Mono', 'Consolas', monospace;
}

.login-btn {
  height: 46px;
  font-size: 16px;
  letter-spacing: 4px;
}

/* 小屏幕适配 */
@media (max-width: 768px) {
  .login-card {
    left: 50%;
    top: 50%;
    width: 92vw;
    max-width: 92vw;
    transform: translate(-50%, -50%);
    animation: login-card-in-mobile 0.6s cubic-bezier(0.16, 1, 0.3, 1);
  }

  @keyframes login-card-in-mobile {
    from {
      opacity: 0;
      transform: translate(-50%, -50%) scale(0.98);
    }
    to {
      opacity: 1;
      transform: translate(-50%, -50%) scale(1);
    }
  }
}
</style>
