import axios from 'axios'
// ElMessage 由 unplugin-auto-import + ElementPlusResolver 自动按需引入（不要再从 'element-plus' 根入口导入，否则整库进包）
import { useUserStore } from '@/store/modules/user'
import router from '@/router'
import { refreshToken } from '@/api/auth'

const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000
})

/* ============================================================
 * 请求层增强：并发去重 + GET 短缓存 + 主动取消
 * ------------------------------------------------------------
 * 1) 并发去重：同一时刻相同的 GET（url + params）只发一次，
 *    多个调用方共享同一个 Promise。用于并行请求/重复点击场景。
 * 2) GET 短缓存：默认 3 秒，命中直接返回，不再打后端。
 *    任何写操作（POST/PUT/DELETE/PATCH）都会清空缓存，避免脏数据。
 * 3) 主动取消：路由切换时可调用 abortAllRequests() 取消未完成请求。
 * ============================================================ */

const DEFAULT_GET_TTL = 3000

/** 进行中的 GET 请求：key -> Promise */
const inflight = new Map()
/** GET 结果缓存：key -> { expireAt, value } */
const getCache = new Map()
/** 进行中的所有请求：key -> AbortController */
const controllers = new Map()

function buildKey(config) {
  const method = (config.method || 'get').toLowerCase()
  const url = config.url || ''
  const params = config.params ? JSON.stringify(config.params) : ''
  return `${method}:${url}?${params}`
}

function clearGetCache() {
  getCache.clear()
}

/** 取消所有未完成的请求（路由切换 / 页面卸载时调用） */
export function abortAllRequests() {
  controllers.forEach(c => {
    try { c.abort() } catch (_) { /* ignore */ }
  })
  controllers.clear()
  inflight.clear()
}

/** 手动清空 GET 缓存（例如某个操作后希望立刻看到最新数据） */
export function invalidateGetCache() {
  clearGetCache()
}

let isRefreshing = false
let retryQueue = []

function flushRetryQueue(newToken) {
  retryQueue.forEach(cb => cb(newToken))
  retryQueue = []
}

request.interceptors.request.use(config => {
  const user = useUserStore()
  if (user.token) {
    config.headers = config.headers || {}
    config.headers.Authorization = 'Bearer ' + user.token
  }

  const method = (config.method || 'get').toLowerCase()
  const key = buildKey(config)

  // 写操作 → 清空 GET 缓存
  if (method !== 'get') {
    clearGetCache()
  }

  // 挂载 AbortController（调用方也可自带 signal）
  if (!config.signal) {
    const controller = new AbortController()
    config.signal = controller.signal
    controllers.set(key, controller)
  }
  return config
}, Promise.reject)

/** 统一的收尾：移除 controller / inflight 记录 */
function cleanup(config) {
  const key = buildKey(config)
  controllers.delete(key)
  inflight.delete(key)
}

/**
 * 带去重与短缓存的 GET。
 * @param {string} url
 * @param {object} [config] axios 配置；可传 params / headers
 * @param {number} [ttl] 缓存毫秒数，传 0 表示不缓存（仍会去重）
 */
export function cachedGet(url, config = {}, ttl = DEFAULT_GET_TTL) {
  const cfg = { ...config, method: 'get', url }
  const key = buildKey(cfg)

  if (ttl > 0) {
    const hit = getCache.get(key)
    if (hit && hit.expireAt > Date.now()) {
      return Promise.resolve(hit.value)
    }
  }

  const pending = inflight.get(key)
  if (pending) return pending

  const p = request(cfg).then(value => {
    if (ttl > 0) getCache.set(key, { expireAt: Date.now() + ttl, value })
    return value
  }).finally(() => {
    inflight.delete(key)
  })

  inflight.set(key, p)
  return p
}

request.interceptors.response.use(
  resp => {
    cleanup(resp.config)
    const body = resp.data
    // 文件流等非 JSON
    if (!body || typeof body.code === 'undefined') return body
    if (body.code === 200) return body.data
    ElMessage.error(body.message || '请求失败')
    return Promise.reject(new Error(body.message || 'UNKNOWN'))
  },
  async err => {
    const config = err?.config
    if (config) cleanup(config)

    // 主动取消的请求：静默失败，不弹错误提示
    if (axios.isCancel(err) || err?.code === 'ERR_CANCELED') {
      return Promise.reject(err)
    }

    const resp = err.response
    if (resp?.status === 401) {
      const msg = resp?.data?.message
      const user = useUserStore()
      if (msg === 'TOKEN_EXPIRED' && !isRefreshing) {
        isRefreshing = true
        try {
          const { token } = await refreshToken()
          user.token = token
          flushRetryQueue(token)
          return request(err.config)
        } catch (e) {
          flushRetryQueue(null)
          user.logout()
        } finally {
          isRefreshing = false
        }
      } else if (msg === 'TOKEN_EXPIRED') {
        return new Promise(resolve => retryQueue.push((t) => {
          if (t) {
            err.config.headers.Authorization = 'Bearer ' + t
            resolve(request(err.config))
          }
        }))
      } else {
        user.logout()
      }
    } else if (resp?.status === 403) {
      ElMessage.error('无操作权限')
      router.push('/403')
    } else {
      ElMessage.error(resp?.data?.message || err.message || '网络错误')
    }
    return Promise.reject(err)
  }
)

export default request
