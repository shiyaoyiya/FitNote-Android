/**
 * 头像地址解析（管理端统一出口）
 * ------------------------------------------------------
 * 支持的输入：
 *   1. /avatars/xxx.png  → 后端静态映射；与 /api 同源时直接用相对路径（dev 由 vite 代理）
 *   2. http(s)://…        → 直接使用
 *   3. data:image/…       → 直接使用
 *   4. wxfile:// / cloud:// → 直接使用（浏览器可能加载失败，调用方应做兜底）
 *   5. /static/…          → 前端静态资源，直接使用
 *   6. 其它相对路径        → 拼 VITE_API_BASE
 *
 * 说明：小程序早期用微信云存储（cloud://）当头像，管理端浏览器取不到；
 * 这类值由页面回退成「首字母」头像，不要在这里强行拼接。
 *
 * @param {string} url 后端返回的 avatarUrl
 * @returns {string} 可直接给 <img src> 的地址；无头像返回空串
 */
export function resolveAvatarUrl(url) {
  if (!url) return ''
  const s = String(url).trim()
  if (!s) return ''

  // 完整外链 / 协议相对 / base64 直接使用
  if (/^(https?:)?\/\//i.test(s) || s.startsWith('data:')) return s
  // 前端静态资源
  if (s.startsWith('@/static') || s.startsWith('/static')) return s
  // 浏览器无法直接访问的客户端本地/云文件
  if (/^(cloud:\/\/|wxfile:\/\/)/i.test(s)) return ''

  const base = import.meta.env.VITE_API_BASE || '/api'

  // /avatars 走后端静态映射：与 /api 同源时直接用相对路径；
  // 若 VITE_API_BASE 配了完整后端地址，则从其中取出源再拼
  if (s.startsWith('/avatars')) {
    if (/^https?:\/\//.test(base)) {
      return base.replace(/\/+$/, '').replace(/\/api\/?$/, '') + s
    }
    return s
  }
  if (s.startsWith('/')) return base + s
  return base + '/' + s
}

/** 头像兜底文案：取昵称/用户名首字（中文取 1 字，英文取大写首字母） */
export function avatarInitial(name, fallback = '?') {
  const text = String(name || '').trim()
  if (!text) return fallback
  return text.charAt(0).toUpperCase()
}
