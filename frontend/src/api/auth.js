import request from '@/api/request'

/**
 * 认证接口。
 * 登录返回 LoginResult = { token: TokenPair, user: MeVO }，
 * TokenPair = { accessToken, refreshToken, tokenType, expiresIn }。
 * 注意结构里的 token 是对象不是字符串，解析逻辑在 stores/auth.js。
 */
export const login = (data) => request.post('/auth/login', data)
export const register = (data) => request.post('/auth/register', data)
export const refreshToken = (refresh) => request.post('/auth/refresh', { refreshToken: refresh })
export const logout = () => request.post('/auth/logout')
export const fetchProfile = () => request.get('/auth/me')
export const fetchPermissions = () => request.get('/auth/me/permissions')
export const checkUsername = (username) => request.get('/auth/username-available', { params: { username } })
export const checkEmail = (email) => request.get('/auth/email-available', { params: { email } })
