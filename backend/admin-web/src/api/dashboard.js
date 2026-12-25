import request, { cachedGet } from '@/utils/request'

// 看板统计：缓存 10 秒，短时间内重复进入首页不再重复打后端
export function getStats() {
  return cachedGet('/dashboard/stats', {}, 10000)
}

export function getNewUserTrend() {
  return cachedGet('/dashboard/trend/new-users', {}, 10000)
}

export function getActiveUserTrend() {
  return cachedGet('/dashboard/trend/active-users', {}, 10000)
}

/** 手动触发「全用户训练统计权威重算」（异步执行，仅超级管理员） */
export function refreshAllStats() {
  return request({ url: '/dashboard/refresh-stats', method: 'post' })
}
