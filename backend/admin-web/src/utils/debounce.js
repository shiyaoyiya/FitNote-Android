/**
 * 创建一个带防抖的函数：连续调用时只在停止调用 wait 毫秒后执行一次。
 * 用于搜索框输入，避免每敲一个字符就打一次后端接口。
 *
 * @param {Function} fn
 * @param {number} [wait=300]
 * @returns {Function} 包装后的函数（带 cancel 方法）
 */
export function debounce(fn, wait = 300) {
  let timer = null
  const wrapped = function (...args) {
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
      timer = null
      fn.apply(this, args)
    }, wait)
  }
  wrapped.cancel = () => {
    if (timer) {
      clearTimeout(timer)
      timer = null
    }
  }
  return wrapped
}
