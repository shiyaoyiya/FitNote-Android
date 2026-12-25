import request, { cachedGet } from '@/utils/request'

// 审核列表（支持 status 筛选：null=全部,0,1,2）
export function getAuditList(params) {
  return cachedGet('/admin/template/audit/page', { params }, 3000)
}

// 审核详情（含 templateData，供抽屉预览）
export function getAuditDetail(id) {
  return cachedGet(`/admin/template/audit/${id}`, {}, 5000)
}

// 审核操作：status=1 通过 / status=2 驳回（rejectReason 必填）
export function auditTemplate(id, data) {
  return request({ url: `/admin/template/audit/${id}`, method: 'put', data })
}

// 广场列表（复用公开接口，仅返回 status=1）
export function getSquareList(params) {
  return cachedGet('/template/square/page', { params }, 3000)
}

// 广场模板详情（复用公开接口，返回 TemplateDetailVO 含 templateData）
export function getSquareDetail(id) {
  return cachedGet(`/template/square/${id}`, {}, 5000)
}

// 设为/取消官方（isOfficial:0/1, sortWeight）
export function setOfficial(id, data) {
  return request({ url: `/admin/template/square/${id}/official`, method: 'put', data })
}

// 删除广场模板（逻辑删除）
export function deleteSquareTemplate(id) {
  return request({ url: `/admin/template/square/${id}`, method: 'delete' })
}

// 强制下架已上架模板（与审核接口区分；仅作用于 status=1 已上架模板）
// data: { rejectReason: string } —— 不少于 10 字
export function offlineSquareTemplate(id, data) {
  return request({ url: `/admin/template/square/${id}/offline`, method: 'put', data })
}
