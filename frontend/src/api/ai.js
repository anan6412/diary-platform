import request from '@/api/request'

/**
 * AI 能力接口（作用于用户自己的日记）。
 * 后端强制校验归属：处理别人的日记返回 403；AI 不可用时返回 503，
 * 不会伪装成成功结果。三个接口均需 ai:summary 权限码。
 */
export const aiSummary = (diaryId) => request.post(`/ai/summary/${diaryId}`)
export const aiTags = (diaryId) => request.post(`/ai/tags/${diaryId}`)
export const aiMood = (diaryId) => request.post(`/ai/mood/${diaryId}`)
