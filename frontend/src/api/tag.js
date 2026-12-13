import request from '@/api/request'

/** 标签接口：任何人登录后可读取全部标签，供日记编辑器多选使用。 */
export const listTags = () => request.get('/tags')
