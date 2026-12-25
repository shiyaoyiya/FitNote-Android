import request, { cachedGet } from '@/utils/request'

// 举报队列（status：undefined=全部，0 待处理，1 确认违规，2 不违规；targetType：template / plan）
export function getReportPage(params) {
  return cachedGet('/admin/report/page', { params }, 2000)
}

// 处置举报：action 1 = 确认违规（下架 + 通知 + 举报成立）；2 = 不违规（恢复 + 通知 + 记不实举报）
export function handleReport(data) {
  return request({ url: '/admin/report/handle', method: 'put', data })
}