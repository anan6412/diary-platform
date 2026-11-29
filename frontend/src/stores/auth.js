import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import * as authApi from '@/api/auth'

const TOKEN_KEY = 'daytrace_token'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref(null)
  const permissions = ref([])

  const isLoggedIn = computed(() => Boolean(token.value))
  const roles = computed(() => user.value?.roles || [])

  function hasPermission(code) {
    // ADMIN 拥有全部权限，后端也做了同样处理，前端保持一致的短路逻辑
    if (roles.value.includes('ADMIN')) return true
    return permissions.value.includes(code)
  }

  async function doLogin(payload) {
    const data = await authApi.login(payload)
    token.value = data.token
    localStorage.setItem(TOKEN_KEY, data.token)
    user.value = data.user
    permissions.value = data.permissions || []
    return data
  }

  async function loadProfile() {
    const [me, perms] = await Promise.all([
      authApi.fetchProfile(),
      authApi.fetchPermissions()
    ])
    user.value = me
    permissions.value = perms
  }

  async function doLogout() {
    // 关键：必须真的打到后端，让服务端把 jti 写进 Redis 黑名单。
    // 只清本地 token 的做法，旧 Token 在有效期内仍然能调接口，那 4 分就没了。
    try {
      await authApi.logout()
    } finally {
      clear()
    }
  }

  function clear() {
    token.value = ''
    user.value = null
    permissions.value = []
    localStorage.removeItem(TOKEN_KEY)
  }

  return {
    token,
    user,
    permissions,
    roles,
    isLoggedIn,
    hasPermission,
    doLogin,
    doLogout,
    loadProfile,
    clear
  }
})
