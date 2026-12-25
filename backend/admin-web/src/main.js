import { createApp } from 'vue'
import App from './App.vue'
import router from './router'
import pinia from './store'
import hasPerm from './directives/hasPerm'
import { useUserStore } from './store/modules/user'
import { usePermissionStore } from './store/modules/permission'
import './utils/permission' // 注入全局路由守卫
import { installHorizontalWheelScroll } from './utils/hScroll' // 滚轮直接横向滚动表格
import { getTheme, applyTheme } from './utils/theme'

// 主题必须在挂载前落到 <html> 上，否则首屏会先闪一下默认主题
applyTheme(getTheme())

// 全局主题样式：以「字符串」形式引入，由下方 installGlassStyle() 在运行时注入到 <head> 末尾。
// 原因：Element Plus 的样式（dev 下是整份 index.css，build 下是按组件拆分的 css）
// 加载时机不确定，如果我们的覆盖样式先加载，就会被 Element Plus 默认样式顶掉，
// 表现为表格/卡片出现白色边框、主题被冲掉。所以必须保证主题样式永远在最后。
// 旧版深色玻璃样式保留在 styles/liquid-glass.css，需要回滚时把下面这行改回去即可。
import glassCss from './styles/theme.css?inline'

// Element Plus：
// - build（生产）：由 unplugin-vue-components + unplugin-auto-import 按需自动引入（见 vite.config.js）
// - dev（开发）：按需引入会把整包拆成上百个模块请求，开发环境明显更卡，
//   所以这里走全量注册 + 整份样式，交给 vite 预打包成少量大 chunk。
// 中文 locale 统一由 App.vue 的 <el-config-provider> 提供。

// 图标：只注册「模板里以组件名直接使用」以及「菜单表 icon 字段会动态渲染」的那部分，
// 取代原先 import * as Icons 的整套注册（整套图标是主包体积的主要来源之一）。
import {
  // 模板中直接使用
  CaretBottom, Switch, Check, Plus, SwitchButton, Calendar, ArrowDown,
  User, UserFilled, Aim, DataAnalysis, Lock, Sunny, Moon,
  // sys_menu.icon 动态渲染（见 MenuTree.vue / RoleMenu.vue）
  Files, Collection, Bell, ChatDotRound, Setting, Document,
  CircleCheck, Promotion, BellFilled, ChatLineSquare, Avatar, Key
} from '@element-plus/icons-vue'

const ICONS = {
  CaretBottom, Switch, Check, Plus, SwitchButton, Calendar, ArrowDown,
  User, UserFilled, Aim, DataAnalysis, Lock, Sunny, Moon,
  Files, Collection, Bell, ChatDotRound, Setting, Document,
  CircleCheck, Promotion, BellFilled, ChatLineSquare, Avatar, Key
}

const app = createApp(App)
for (const [k, v] of Object.entries(ICONS)) {
  app.component(k, v)
}
app.use(pinia)
app.directive('hasPerm', hasPerm)

// ⚡ 关键：在 app.use(router) 之前预恢复动态路由
// 因为 app.use(router) 会触发 router 初始化（解析当前 URL + 触发 beforeEach）
// 如果此时路由表只有 constantRoutes，访问 /dashboard 会因 to.matched 为空被重定向到 /403
// 所以先从 localStorage 读取 user state，提前 generateRoutes 把动态路由 addRoute 到路由表
const _user = useUserStore()
const _perm = usePermissionStore()
if (_user.token && _user.menus.length > 0 && !_perm.dynamicAdded) {
  _perm.generateRoutes(_user.menus)
}

app.use(router)

/**
 * 把玻璃样式注入 <head> 并保证它始终是最后一个样式节点。
 * 用 MutationObserver 监听 head：每当 Element Plus / 路由组件又插入了新的 <style>/<link>，
 * 就把玻璃样式重新挪到末尾，确保覆盖关系稳定（只做 appendChild，触发变更后不会死循环）。
 */
function installGlassStyle() {
  let el = document.getElementById('fn-glass-style')
  if (!el) {
    el = document.createElement('style')
    el.id = 'fn-glass-style'
    el.textContent = glassCss
    document.head.appendChild(el)
  }
  const ensureLast = () => {
    if (document.head.lastElementChild !== el) document.head.appendChild(el)
  }
  ensureLast()
  new MutationObserver(ensureLast).observe(document.head, { childList: true })
  return ensureLast
}

const ensureGlassLast = installGlassStyle()
installHorizontalWheelScroll()

// dev 环境全量注册 Element Plus（生产构建时该分支被静态消除，不影响包体积）
async function bootstrap() {
  if (import.meta.env.DEV) {
    const [{ default: ElementPlus }] = await Promise.all([
      import('element-plus'),
      import('element-plus/dist/index.css')
    ])
    app.use(ElementPlus)
    ensureGlassLast()
  }
  app.mount('#app')
}

bootstrap()
