import request, { cachedGet } from '@/utils/request'

// 机审词表分页
export function getModerationTermPage(params) {
  return cachedGet('/admin/moderation/term/page', { params }, 2000)
}

// 新增 / 编辑词条
export function saveModerationTerm(data) {
  return request({ url: '/admin/moderation/term/save', method: 'post', data })
}

// 删除词条
export function deleteModerationTerm(id) {
  return request({ url: `/admin/moderation/term/${id}`, method: 'delete' })
}