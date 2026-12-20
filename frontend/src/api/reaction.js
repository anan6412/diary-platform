import request from '@/api/request'

/**
 * 点赞与收藏接口（toggle 语义：再点一次取消）。
 */

// 点赞 / 收藏 / 取消
export const toggleReaction = (diaryId, type) =>
  request.post('/reactions', { diaryId, type })

// 某篇日记的互动统计（点赞数、收藏数、当前用户是否已互动）
export const getReactionStats = (diaryId) =>
  request.get(`/reactions/stats/${diaryId}`)

// 我的点赞 / 收藏列表
export const listMyReactions = (params = {}) =>
  request.get('/reactions/mine', { params })
