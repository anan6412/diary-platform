<template>
  <div class="rbac">
    <header class="rbac__head">
      <h1>用户与权限</h1>
      <p class="rbac__sub">用户管理、角色权限矩阵与审计日志</p>
    </header>

    <div class="rbac__tabs">
      <button type="button" :class="{ active: tab === 'users' }" @click="switchTab('users')">用户管理</button>
      <button type="button" :class="{ active: tab === 'roles' }" @click="switchTab('roles')">角色权限</button>
      <button type="button" :class="{ active: tab === 'logs' }" @click="switchTab('logs')">审计日志</button>
    </div>

    <!-- ============ 用户管理 ============ -->
    <section v-if="tab === 'users'" class="rbac__panel">
      <div class="filters">
        <input v-model.trim="userFilters.keyword" type="search" placeholder="搜索用户名 / 昵称 / 邮箱" @keyup.enter="loadUsers(1)" />
        <select v-model="userFilters.status" @change="loadUsers(1)">
          <option value="">全部状态</option>
          <option value="1">启用</option>
          <option value="0">禁用</option>
        </select>
        <select v-model="userFilters.role" @change="loadUsers(1)">
          <option value="">全部角色</option>
          <option v-for="r in roles" :key="r.code" :value="r.code">{{ r.name }}</option>
        </select>
        <button class="btn btn--ghost" type="button" @click="loadUsers(1)">查询</button>
      </div>

      <p v-if="loading" class="state">加载中…</p>
      <p v-else-if="items.length === 0" class="state">没有匹配的用户</p>
      <table v-else class="grid">
        <thead>
          <tr><th>ID</th><th>用户名</th><th>昵称</th><th>邮箱</th><th>角色</th><th>状态</th><th>最后登录</th><th>操作</th></tr>
        </thead>
        <tbody>
          <tr v-for="u in items" :key="u.id">
            <td>{{ u.id }}</td>
            <td>{{ u.username }}</td>
            <td>{{ u.nickname || '-' }}</td>
            <td>{{ u.email || '-' }}</td>
            <td>{{ (u.roles || []).join(', ') || '-' }}</td>
            <td>
              <span class="badge" :class="u.locked ? 'badge--off' : (isEnabled(u) ? 'badge--on' : 'badge--off')">{{ accountStatus(u) }}</span>
            </td>
            <td>{{ formatTime(u.lastLoginAt) }}</td>
            <td class="ops">
              <button type="button" v-if="u.username !== auth.user?.username" @click="toggleStatus(u)">{{ isEnabled(u) ? '禁用' : '启用' }}</button>
              <button type="button" v-if="u.locked" @click="unlock(u)">解锁</button>
              <button type="button" @click="openRoles(u)">分配角色</button>
            </td>
          </tr>
        </tbody>
      </table>
      <footer v-if="userPage.totalPages > 1" class="pager">
        <button class="btn btn--ghost" type="button" :disabled="userPage.page <= 1" @click="loadUsers(userPage.page - 1)">上一页</button>
        <span>第 {{ userPage.page }} / {{ userPage.totalPages }} 页 · 共 {{ userPage.total }} 条</span>
        <button class="btn btn--ghost" type="button" :disabled="userPage.page >= userPage.totalPages" @click="loadUsers(userPage.page + 1)">下一页</button>
      </footer>
    </section>

    <!-- ============ 角色权限 ============ -->
    <section v-else-if="tab === 'roles'" class="rbac__panel">
      <p class="panel-hint">勾选权限后点「保存」即覆盖该角色的权限集合；ADMIN 的内置权限由后端锁定，清空操作会被拒绝。</p>
      <p v-if="rolesLoading" class="state">加载中…</p>
      <div v-else class="role-grid">
        <div v-for="role in roles" :key="role.id" class="role-card">
          <div class="role-card__head">
            <div>
              <h3>{{ role.name }}</h3>
              <code>{{ role.code }}</code>
            </div>
            <button class="btn" type="button" :disabled="savingRole === role.id" @click="saveRolePerms(role)">
              {{ savingRole === role.id ? '保存中…' : '保存' }}
            </button>
          </div>
          <div class="role-card__perms">
            <label v-for="p in permissions" :key="p.id" class="perm">
              <input type="checkbox" :value="p.id" v-model="draftPerms[role.id]" />
              <span><code>{{ p.code }}</code> · {{ p.name }}</span>
            </label>
          </div>
        </div>
      </div>
    </section>

    <!-- ============ 审计日志 ============ -->
    <section v-else class="rbac__panel">
      <div class="filters">
        <select v-model="logFilters.module" @change="loadLogs(1)">
          <option value="">全部模块</option>
          <option v-for="m in modules" :key="m" :value="m">{{ m }}</option>
        </select>
        <select v-model="logFilters.success" @change="loadLogs(1)">
          <option value="">全部结果</option>
          <option value="true">成功</option>
          <option value="false">失败</option>
        </select>
        <input v-model.trim="logFilters.keyword" type="search" placeholder="路径 / 动作 / 登录名" @keyup.enter="loadLogs(1)" />
        <button class="btn btn--ghost" type="button" @click="loadLogs(1)">查询</button>
      </div>

      <p v-if="logsLoading" class="state">加载中…</p>
      <p v-else-if="logItems.length === 0" class="state">没有匹配的日志</p>
      <table v-else class="grid">
        <thead>
          <tr><th>时间</th><th>操作人</th><th>模块</th><th>动作</th><th>请求</th><th>IP</th><th>结果</th></tr>
        </thead>
        <tbody>
          <tr v-for="log in logItems" :key="log.id">
            <td>{{ formatTime(log.createdAt) }}</td>
            <td>{{ log.username || '-' }}</td>
            <td>{{ log.module }}</td>
            <td>{{ log.action }}</td>
            <td><code>{{ log.method }} {{ log.uri }}</code></td>
            <td>{{ log.ip || '-' }}</td>
            <td><span class="badge" :class="log.success ? 'badge--on' : 'badge--off'">{{ log.success ? '成功' : '失败' }}</span></td>
          </tr>
        </tbody>
      </table>
      <footer v-if="logPage.totalPages > 1" class="pager">
        <button class="btn btn--ghost" type="button" :disabled="logPage.page <= 1" @click="loadLogs(logPage.page - 1)">上一页</button>
        <span>第 {{ logPage.page }} / {{ logPage.totalPages }} 页 · 共 {{ logPage.total }} 条</span>
        <button class="btn btn--ghost" type="button" :disabled="logPage.page >= logPage.totalPages" @click="loadLogs(logPage.page + 1)">下一页</button>
      </footer>
    </section>

    <!-- 分配角色弹窗 -->
    <div v-if="roleTarget" class="modal" @click.self="roleTarget = null">
      <div class="modal__body">
        <button class="modal__close" type="button" @click="roleTarget = null">×</button>
        <h2>分配角色 · {{ roleTarget.username }}</h2>
        <p class="panel-hint">至少保留一个角色</p>
        <div class="role-checks">
          <label v-for="r in roles" :key="r.id" class="perm">
            <input type="checkbox" :value="r.id" v-model="draftRoles" />
            <span>{{ r.name }}（{{ r.code }}）</span>
          </label>
        </div>
        <p v-if="roleError" class="modal__error">{{ roleError }}</p>
        <div class="modal__actions">
          <button class="btn btn--ghost" type="button" @click="roleTarget = null">取消</button>
          <button class="btn" type="button" @click="saveUserRoles">保存</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import {
  listUsers, changeUserStatus, unlockUser, assignUserRoles,
  listRoles, listPermissions, replaceRolePermissions,
  listOperationLogs, listLogModules
} from '@/api/admin'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const tab = ref('users')

/* ---- 用户管理 ---- */
const items = ref([])
const userPage = ref({ page: 1, totalPages: 0, total: 0 })
const userFilters = reactive({ keyword: '', status: '', role: '' })
const loading = ref(false)
const roles = ref([])
const roleTarget = ref(null)
const draftRoles = ref([])
const roleError = ref('')

/* ---- 角色权限 ---- */
const permissions = ref([])
const draftPerms = reactive({})
const rolesLoading = ref(false)
const savingRole = ref(null)

/* ---- 审计日志 ---- */
const logItems = ref([])
const logPage = ref({ page: 1, totalPages: 0, total: 0 })
const logFilters = reactive({ module: '', success: '', keyword: '' })
const logsLoading = ref(false)
const modules = ref([])

async function switchTab(next) {
  tab.value = next
  if (next === 'users') await loadUsers(1)
  else if (next === 'roles') await loadRolesAndPerms()
  else await Promise.all([loadLogs(1), loadModules()])
}

async function loadUsers(target = 1) {
  loading.value = true
  try {
    const params = { page: target, size: 10 }
    if (userFilters.keyword) params.keyword = userFilters.keyword
    if (userFilters.status !== '') params.status = Number(userFilters.status)
    if (userFilters.role) params.role = userFilters.role
    const data = await listUsers(params)
    items.value = data.records || []
    userPage.value = data
  } catch (e) {
    window.alert(e.message || '用户列表加载失败')
    items.value = []
  } finally {
    loading.value = false
  }
}

function isEnabled(u) {
  return u.status === 'ENABLED' || u.status === 'ACTIVE' || u.status === 1 || u.status === true
}

function statusLabel(status) {
  return isEnabled({ status }) ? '启用' : '禁用'
}

function accountStatus(u) {
  if (u.locked) {
    const n = Number(u.failedLoginCount || 0)
    return n > 0 ? `已锁定（失败 ${n} 次）` : '已锁定'
  }
  return statusLabel(u.status)
}

async function toggleStatus(u) {
  const next = !isEnabled(u)
  if (!window.confirm(`确定要${next ? '启用' : '禁用'}用户 ${u.username} 吗？`)) return
  try {
    await changeUserStatus(u.id, next)
    await loadUsers(userPage.value.page)
  } catch (e) {
    window.alert(e.message || '操作失败')
  }
}

async function unlock(u) {
  if (!window.confirm(`确定解锁用户 ${u.username} 吗？`)) return
  try {
    await unlockUser(u.id)
    await loadUsers(userPage.value.page)
  } catch (e) {
    window.alert(e.message || '解锁失败')
  }
}

function openRoles(u) {
  roleTarget.value = u
  roleError.value = ''
  const roleByName = (code) => roles.value.find((r) => r.code === code)?.id
  draftRoles.value = (u.roles || []).map(roleByName).filter(Boolean)
}

async function saveUserRoles() {
  if (draftRoles.value.length === 0) {
    roleError.value = '至少需要分配一个角色'
    return
  }
  try {
    await assignUserRoles(roleTarget.value.id, draftRoles.value)
    roleTarget.value = null
    await loadUsers(userPage.value.page)
  } catch (e) {
    roleError.value = e.message || '分配角色失败'
  }
}

async function loadRolesAndPerms() {
  rolesLoading.value = true
  try {
    const [r, p] = await Promise.all([listRoles(), listPermissions()])
    roles.value = r || []
    permissions.value = p || []
    for (const role of roles.value) {
      draftPerms[role.id] = [...(role.permissionIds || [])]
    }
  } catch (e) {
    window.alert(e.message || '角色权限加载失败')
  } finally {
    rolesLoading.value = false
  }
}

async function saveRolePerms(role) {
  savingRole.value = role.id
  try {
    const updated = await replaceRolePermissions(role.id, draftPerms[role.id] || [])
    role.permissionIds = updated.permissionIds || []
    window.alert('权限已保存，该角色用户重新登录后生效')
  } catch (e) {
    window.alert(e.message || '保存权限失败')
  } finally {
    savingRole.value = null
  }
}

async function loadModules() {
  try {
    modules.value = await listLogModules()
  } catch {
    modules.value = []
  }
}

async function loadLogs(target = 1) {
  logsLoading.value = true
  try {
    const params = { page: target, size: 20 }
    if (logFilters.module) params.module = logFilters.module
    if (logFilters.success !== '') params.success = logFilters.success === 'true'
    if (logFilters.keyword) params.keyword = logFilters.keyword
    const data = await listOperationLogs(params)
    logItems.value = data.records || []
    logPage.value = data
  } catch (e) {
    window.alert(e.message || '日志加载失败')
    logItems.value = []
  } finally {
    logsLoading.value = false
  }
}

function formatTime(value) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '-'
}

onMounted(async () => {
  await Promise.all([loadUsers(1), loadRolesAndPerms()])
})
</script>

<style scoped>
.rbac { max-width: 1080px; }
.rbac__head { margin-bottom: 20px; }
.rbac__sub { margin-top: 4px; color: #888; font-size: 13px; }
.rbac__tabs { display: flex; gap: 4px; margin-bottom: 20px; border-bottom: 1px solid #e8e8e8; }
.rbac__tabs button { padding: 10px 18px; color: #888; font-size: 14px; }
.rbac__tabs button.active { color: #2c7a5b; font-weight: 600; border-bottom: 2px solid #2c7a5b; }
.rbac__panel { min-height: 200px; }
.filters { display: flex; gap: 10px; margin-bottom: 18px; }
.filters input, .filters select { padding: 8px 10px; border: 1px solid #ddd; border-radius: 6px; font-size: 13px; outline: none; }
.filters input { flex: 1; }
.state { padding: 40px 0; color: #999; text-align: center; }
.panel-hint { margin-bottom: 16px; color: #999; font-size: 12px; line-height: 1.7; }
.grid { width: 100%; border-collapse: collapse; font-size: 13px; }
.grid th, .grid td { padding: 10px 8px; border-bottom: 1px solid #eee; text-align: left; }
.grid th { color: #888; font-weight: 500; background: #fafafa; }
.grid code { color: #666; font-size: 12px; }
.ops { white-space: nowrap; }
.ops button { margin-right: 10px; color: #2c7a5b; font-size: 12px; }
.badge { padding: 2px 8px; border-radius: 10px; font-size: 12px; }
.badge--on { background: #e8f5ec; color: #2c7a5b; }
.badge--off { background: #fdecea; color: #c0392b; }
.pager { display: flex; align-items: center; justify-content: center; gap: 16px; margin-top: 20px; color: #888; font-size: 13px; }
.role-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.role-card { padding: 18px 20px; border: 1px solid #e8e8e8; border-radius: 8px; background: #fff; }
.role-card__head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; }
.role-card__head h3 { font-size: 15px; }
.role-card__head code { color: #999; font-size: 12px; }
.role-card__perms { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px; max-height: 320px; overflow-y: auto; }
.perm { display: flex; align-items: center; gap: 5px; font-size: 12px; color: #555; cursor: pointer; }
.perm code { color: #2c7a5b; }
.modal { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px; background: rgba(0,0,0,.45); z-index: 100; }
.modal__body { position: relative; width: 460px; padding: 28px 32px; border-radius: 10px; background: #fff; }
.modal__close { position: absolute; right: 16px; top: 12px; color: #999; font-size: 24px; }
.modal__body h2 { font-size: 18px; }
.role-checks { display: flex; flex-direction: column; gap: 10px; margin-top: 10px; }
.modal__error { margin-top: 10px; color: #c0392b; font-size: 12px; }
.modal__actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 20px; }
.btn { padding: 7px 14px; border-radius: 6px; color: #fff; background: #2c7a5b; font-size: 12px; }
.btn--ghost { color: #555; background: #f4f4f4; }
.btn:disabled { opacity: .6; cursor: not-allowed; }
</style>
