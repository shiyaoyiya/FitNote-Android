import request, { cachedGet } from '@/utils/request'

// 计划审核列表（status：undefined=全部，0 待审核，1 已通过，2 已驳回，3 已下架）
export function getAuditPlanList(params) {
  return cachedGet('/admin/plan/audit/page', { params }, 3000)
}

// 计划审核详情（含 days 逐日展开与 planData 原始快照）
export function getAuditPlanDetail(id) {
  return cachedGet(`/admin/plan/audit/${id}`, {}, 5000)
}

// 审核操作：status=1 通过 / status=2 驳回（rejectReason 必填，rejectDays 可选第几天多选）
export function auditPlan(id, data) {
  return request({ url: `/admin/plan/audit/${id}`, method: 'put', data })
}

// 下架已通过的计划：status 1 → 3（rejectReason 必填，作者端可见并推送站内通知）
export function offlinePlan(id, data) {
  return request({ url: `/admin/plan/audit/${id}/offline`, method: 'put', data })
}
