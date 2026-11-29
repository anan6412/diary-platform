import request from '@/api/request'

export const login = (data) => request.post('/auth/login', data)
export const logout = () => request.post('/auth/logout')
export const fetchProfile = () => request.get('/auth/me')
export const fetchPermissions = () => request.get('/auth/me/permissions')
