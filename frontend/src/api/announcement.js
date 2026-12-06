import request from '@/api/request'

/**
 * 公告接口。
 * baseURL 已经是 /api，所以这里只写相对路径。
 * request 拦截器会自动解包响应体里的 data 字段。
 */

/* ---------------- 前台（announcement:read） ---------------- */

export const listAnnouncements = (params) => request.get('/announcements', { params })
export const listPinnedAnnouncements = (params) => request.get('/announcements/pinned', { params })
export const getAnnouncement = (id) => request.get(`/announcements/${id}`)

/* ---------------- 管理端（读 announcement:read，写 announcement:manage） ---------------- */

export const adminListAnnouncements = (params) => request.get('/admin/announcements', { params })
export const adminGetAnnouncement = (id) => request.get(`/admin/announcements/${id}`)
export const createAnnouncement = (data) => request.post('/admin/announcements', data)
export const updateAnnouncement = (id, data) => request.put(`/admin/announcements/${id}`, data)
export const pinAnnouncement = (id) => request.post(`/admin/announcements/${id}/pin`)
export const unpinAnnouncement = (id) => request.post(`/admin/announcements/${id}/unpin`)
export const offlineAnnouncement = (id) => request.post(`/admin/announcements/${id}/offline`)
export const republishAnnouncement = (id) => request.post(`/admin/announcements/${id}/republish`)
export const deleteAnnouncement = (id) => request.delete(`/admin/announcements/${id}`)
