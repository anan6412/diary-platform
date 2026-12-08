import request from '@/api/request'

/**
 * 举报接口。
 * 前台：提交举报 / 我的举报 / 举报详情（仅本人，越权由后端拦截）
 * 管理端：举报队列 / 详情 / 受理（可同时下架）/ 驳回
 */

/* ---------------- 前台 ---------------- */
export const submitReport = (data) => request.post('/reports', data)
export const listMyReports = (params) => request.get('/reports/mine', { params })
export const getReport = (id) => request.get(`/reports/${id}`)

/* ---------------- 管理端 ---------------- */
export const adminListReports = (params) => request.get('/admin/reports', { params })
export const adminGetReport = (id) => request.get(`/admin/reports/${id}`)
export const acceptReport = (id, data) => request.post(`/admin/reports/${id}/accept`, data)
export const rejectReport = (id, data) => request.post(`/admin/reports/${id}/reject`, data)
