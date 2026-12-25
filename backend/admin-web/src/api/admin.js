import request, { cachedGet } from '@/utils/request'

// 管理员列表
export function getAdminList(params) {
  return cachedGet('/admin/list', { params }, 3000)
}

// 新增/编辑管理员
export function saveAdmin(data) {
  return request({ url: '/admin/save', method: 'post', data })
}

// 重置密码
export function resetAdminPwd(id, newPassword) {
  return request({ url: `/admin/${id}/reset-pwd`, method: 'put', data: { newPassword } })
}

// 启停用
export function setAdminStatus(id, status) {
  return request({ url: `/admin/${id}/status`, method: 'put', params: { status } })
}

// 删除管理员
export function deleteAdmin(id) {
  return request({ url: `/admin/${id}`, method: 'delete' })
}

// ---------- 账号菜单配置 ----------

// 菜单树（完整3级含按钮）—— 结构几乎不变，缓存 30 秒
export function getMenuTree() {
  return cachedGet('/admin/menu/tree', {}, 30000)
}

// 某账号已选菜单ID列表
export function getAdminMenuIds(adminId) {
  return cachedGet('/admin/account/menu-ids', { params: { adminId } }, 5000)
}

// 保存账号菜单绑定
export function saveAdminMenu(data) {
  return request({ url: '/admin/account/menu', method: 'post', data })
}
