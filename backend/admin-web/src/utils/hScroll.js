/**
 * 横向滚轮支持：让「鼠标滚轮」可以直接横向滚动表格，不再必须按住 Shift。
 *
 * 背景：Element Plus 的 el-table 把横向滚动交给内部的 .el-scrollbar__wrap，
 * 它只认 deltaX。鼠标滚轮默认只产生 deltaY，于是垂直滚轮被页面（el-main）吃掉，
 * 表格横向滚动只能靠 Shift + 滚轮（浏览器把 deltaY 临时当成 deltaX）。
 *
 * 方案：在 document 上挂一个 capture 阶段的 wheel 监听（passive: false），
 * 找到指针下方的「纯横向可滚动容器」，把 deltaY 翻译成 scrollLeft。
 *
 * 保护规则（避免抢走页面纵向滚动）：
 *   1. 已经按了 Shift / Ctrl / Meta → 交给浏览器默认行为；
 *   2. 本身能纵向滚动的容器（如带 height 的表格、弹窗）→ 不拦截；
 *   3. 容器在当前方向已经滚到头 → 不拦截，事件继续冒泡给页面纵向滚动；
 *   4. deltaY 为 0（触控板横向滑动）→ 不拦截。
 */

const SCROLL_SELECTOR = '.el-scrollbar__wrap, .h-scroll'

/** 指针下方是否存在「只能横向滚动」的容器 */
function findHorizontalScroller(target) {
  let el = target
  while (el && el !== document.body && el.nodeType === 1) {
    if (el.matches?.(SCROLL_SELECTOR)) {
      const canX = el.scrollWidth - el.clientWidth > 2
      const canY = el.scrollHeight - el.clientHeight > 2
      // 只接管「纯横向」容器：能横滚但不能纵滚
      if (canX && !canY) return el
    }
    el = el.parentElement
  }
  return null
}

function onWheel(e) {
  // Shift+滚轮：浏览器已原生支持横向滚动，直接放行
  if (e.shiftKey || e.ctrlKey || e.metaKey || e.altKey) return

  let delta = e.deltaY
  if (!delta) return
  // Firefox 行滚动模式换算成像素
  if (e.deltaMode === 1) delta *= 32
  else if (e.deltaMode === 2) delta *= 400

  const el = findHorizontalScroller(e.target)
  if (!el) return

  const max = el.scrollWidth - el.clientWidth
  // 滚到头/尾时放行，让页面继续纵向滚动（不会「卡住」在表格里）
  if (delta > 0 && el.scrollLeft >= max - 1) return
  if (delta < 0 && el.scrollLeft <= 1) return

  el.scrollLeft += delta
  e.preventDefault()
}

let installed = false

/** 安装全局监听（幂等，HMR 重复执行也安全） */
export function installHorizontalWheelScroll() {
  if (installed || typeof document === 'undefined') return
  installed = true
  document.addEventListener('wheel', onWheel, { passive: false, capture: true })
}
