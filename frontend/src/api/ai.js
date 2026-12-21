import request from '@/api/request'

/**
 * AI 能力接口（作用于用户自己的日记）。
 * 后端强制校验归属：处理别人的日记返回 403；AI 不可用时返回 503，
 * 不会伪装成成功结果。三个接口均需 ai:summary 权限码。
 *
 * 超时单独设为 60 秒：全局 axios 是 10 秒，而真实大模型调用常在 10~30 秒，
 * 后端 ai.timeout-seconds 默认 30 秒。若沿用全局 10 秒，前端会先于后端超时，
 * 用户看到"请求超时"但后端其实还在正常生成，造成误判。这里给足 60 秒余量。
 */
const AI_TIMEOUT = 60000

export const aiSummary = (diaryId) => request.post(`/ai/summary/${diaryId}`, null, { timeout: AI_TIMEOUT })
export const aiTags = (diaryId) => request.post(`/ai/tags/${diaryId}`, null, { timeout: AI_TIMEOUT })
export const aiMood = (diaryId) => request.post(`/ai/mood/${diaryId}`, null, { timeout: AI_TIMEOUT })
