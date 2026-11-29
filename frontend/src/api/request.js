import axios from 'axios'
import { useAuthStore } from '@/stores/auth'

/**
 * 统一请求实例。
 * 后端返回体约定：{ code: 200, message: 'ok', data: ... }
 * code 非 200 一律视为业务失败，抛错交给调用方 catch。
 */
const request = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 10000
})

request.interceptors.request.use((config) => {
  const auth = useAuthStore()
  if (auth.token) {
    config.headers.Authorization = `Bearer ${auth.token}`
  }
  return config
})

request.interceptors.response.use(
  (response) => {
    const body = response.data
    if (body && typeof body.code !== 'undefined' && body.code !== 200) {
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return body && 'data' in body ? body.data : body
  },
  (error) => {
    const status = error.response?.status

    // 401：Token 失效 / 已在服务端注销（Redis 黑名单命中）
    // 这里必须清空本地态并回登录页，否则用户会卡在"看着已登录但什么都点不动"
    if (status === 401) {
      const auth = useAuthStore()
      auth.clear()
      if (window.location.pathname !== '/login') {
        window.location.replace('/login')
      }
    }

    const message =
      error.response?.data?.message ||
      (status === 403 ? '没有权限执行该操作' : error.message)

    return Promise.reject(new Error(message))
  }
)

export default request
