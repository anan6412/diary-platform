import request from '@/api/request'

/**
 * 管理端接口：用户管理、角色与权限、审计日志。
 * 所有接口后端都有 @PreAuthorize 校验，前端隐藏按钮只是体验优化，不是安全边界。
 */

/* ---------------- 用户管理 ---------------- */
export const listUsers = (params) => request.get('/admin/users', { params })
export const getUser = (id) => request.get(`/admin/users/${id}`)
export const changeUserStatus = (id, enabled) =>
  request.patch(`/admin/users/${id}/status`, { enabled })
export const unlockUser = (id) => request.post(`/admin/users/${id}/unlock`)
export const assignUserRoles = (id, roleIds) =>
  request.put(`/admin/users/${id}/roles`, { roleIds })

/* ---------------- 角色与权限 ---------------- */
export const listRoles = () => request.get('/admin/roles')
export const listPermissions = () => request.get('/admin/permissions')
export const replaceRolePermissions = (id, permissionIds) =>
  request.put(`/admin/roles/${id}/permissions`, { permissionIds })

/* ---------------- 审计日志 ---------------- */
export const listOperationLogs = (params) => request.get('/admin/operation-logs', { params })
export const listLogModules = () => request.get('/admin/operation-logs/modules')
