import request from '@/api/request'

/**
 * 日记接口。
 * - mine / publicFeed 返回 PageResult<DiarySummaryVO>：{ records, total, page, size, totalPages }
 * - detail 返回 DiaryDetailVO，其中 allowedActions 是状态机算出的可执行动作
 * - baseURL 已是 /api，拦截器会自动解包 data 字段
 */

/* ---------------- 作者视角 ---------------- */
export const createDiary = (data) => request.post('/diaries', data)
export const listMyDiaries = (params) => request.get('/diaries', { params })
export const listPublicDiaries = (params) => request.get('/diaries/public', { params })
export const getDiary = (id) => request.get(`/diaries/${id}`)
export const updateDiary = (id, data) => request.put(`/diaries/${id}`, data)
export const deleteDiary = (id) => request.delete(`/diaries/${id}`)
export const submitDiary = (id) => request.post(`/diaries/${id}/submit`)
export const withdrawDiary = (id) => request.post(`/diaries/${id}/withdraw`)
export const unpublishDiary = (id) => request.post(`/diaries/${id}/unpublish`)

/* ---------------- 管理端审核 ---------------- */
export const pendingDiaries = (params) => request.get('/admin/diaries/pending', { params })
export const getDiaryForAudit = (id) => request.get(`/admin/diaries/${id}`)
export const approveDiary = (id, data) => request.post(`/admin/diaries/${id}/approve`, data || {})
export const rejectDiary = (id, data) => request.post(`/admin/diaries/${id}/reject`, data || {})
export const takedownDiary = (id, data) => request.post(`/admin/diaries/${id}/takedown`, data || {})
export const diaryAuditRecords = (id) => request.get(`/admin/diaries/${id}/audit-records`)
