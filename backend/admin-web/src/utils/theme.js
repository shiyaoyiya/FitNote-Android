/**
 * 主题（浅色 / 深色）切换。
 * 选择存 localStorage，刷新后保持；applyTheme 在 app 挂载前调用，避免首屏闪烁。
 */

const KEY = 'fitnote_admin_theme'

export function getTheme() {
  try {
    return localStorage.getItem(KEY) === 'dark' ? 'dark' : 'light'
  } catch {
    return 'light'
  }
}

export function applyTheme(theme) {
  const dark = theme === 'dark'
  document.documentElement.classList.toggle('dark', dark)
  document.documentElement.dataset.theme = dark ? 'dark' : 'light'
}

/** 切换并返回新主题 */
export function toggleTheme() {
  const next = getTheme() === 'dark' ? 'light' : 'dark'
  try {
    localStorage.setItem(KEY, next)
  } catch {
    /* 无痕模式下写入失败：本次会话内仍可切换，只是不持久化 */
  }
  applyTheme(next)
  return next
}
