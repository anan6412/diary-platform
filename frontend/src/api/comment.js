import request from '@/api/request'

/**
 * 评论接口。
 * 拦截器会自动解包后端的 data 字段，这里直接返回业务数据。
 */

// 某篇日记的评论列表（分页）
export const listComments = (diaryId, params = {}) =>
  request.get('/comments', { params: { diaryId, ...params } })

// 发表评论
export const createComment = (data) => request.post('/comments', data)

// 删除评论（评论人 / 日记作者本人）
export const deleteComment = (id) => request.delete(`/comments/${id}`)
