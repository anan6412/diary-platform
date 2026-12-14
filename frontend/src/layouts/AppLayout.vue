<template>
  <div class="layout">
    <aside class="layout__nav">
      <router-link class="layout__brand" to="/diaries">日迹 <span>DayTrace</span></router-link>
      <nav class="layout__nav-inner">
        <p class="layout__group">日记</p>
        <ul class="layout__menu">
          <li><router-link to="/diaries">我的日记</router-link></li>
          <li v-if="auth.hasPermission('diary:create')">
            <router-link to="/diaries/new">写日记</router-link>
          </li>
          <li v-if="auth.hasPermission('diary:read:public')">
            <router-link to="/reading">公开日记</router-link>
          </li>
          <li v-if="auth.hasPermission('diary:audit')">
            <router-link to="/review">审核台</router-link>
          </li>
        </ul>

        <p class="layout__group">社区</p>
        <ul class="layout__menu">
          <li v-if="auth.hasPermission('report:read:own')">
            <router-link to="/reports">我的举报</router-link>
          </li>
          <li v-if="auth.hasPermission('report:read:all')">
            <router-link to="/admin/reports">举报治理</router-link>
          </li>
          <li v-if="auth.hasPermission('announcement:read')">
            <router-link to="/announcements">公告</router-link>
          </li>
        </ul>

        <template v-if="auth.hasPermission('announcement:manage') || auth.hasPermission('role:manage') || auth.hasPermission('tag:manage') || auth.hasPermission('stats:view')">
          <p class="layout__group">管理</p>
          <ul class="layout__menu">
            <li v-if="auth.hasPermission('tag:manage')">
              <router-link to="/admin/tags">标签库管理</router-link>
            </li>
            <li v-if="auth.hasPermission('stats:view')">
              <router-link to="/admin/stats">统计看板</router-link>
            </li>
            <li v-if="auth.hasPermission('announcement:manage')">
              <router-link to="/admin/announcements">公告管理</router-link>
            </li>
            <li v-if="auth.hasPermission('role:manage')">
              <router-link to="/rbac">用户与权限</router-link>
            </li>
          </ul>
        </template>
      </nav>

      <div class="layout__user">
        <div class="layout__avatar">{{ initial }}</div>
        <div class="layout__user-info">
          <strong>{{ auth.user?.nickname || auth.user?.username || '用户' }}</strong>
          <small>{{ (auth.roles || []).join(' / ') || '已登录' }}</small>
        </div>
        <button type="button" title="修改密码" @click="showPwdDialog = true">改密</button>
        <button type="button" title="退出登录" @click="doLogout">退出</button>
      </div>
    </aside>

    <main class="layout__main">
      <router-view />
    </main>

    <ChangePasswordDialog :visible="showPwdDialog" @close="showPwdDialog = false" />
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import ChangePasswordDialog from '@/components/ChangePasswordDialog.vue'

const router = useRouter()
const auth = useAuthStore()
const showPwdDialog = ref(false)

const initial = computed(() => {
  const name = auth.user?.nickname || auth.user?.username || '?'
  return name.slice(0, 1).toUpperCase()
})

async function doLogout() {
  try {
    await auth.doLogout()
  } finally {
    router.replace('/login')
  }
}
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  min-height: 100vh;
}

.layout__nav {
  position: sticky;
  top: 0;
  height: 100vh;
  display: flex;
  flex-direction: column;
  border-right: 1px solid #e5e5e5;
  padding: 24px 16px 16px;
  background: #fafbfa;
}

.layout__brand {
  padding: 0 10px 20px;
  color: #2c7a5b;
  font-size: 20px;
  font-weight: 700;
  letter-spacing: 2px;
  text-decoration: none;
}
.layout__brand span { margin-left: 6px; color: #aaa; font-size: 11px; font-weight: 400; letter-spacing: 0; }

.layout__nav-inner { flex: 1; overflow-y: auto; }
.layout__group { margin: 18px 10px 6px; color: #aaa; font-size: 11px; letter-spacing: 1px; }
.layout__group:first-of-type { margin-top: 8px; }

.layout__menu {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.layout__menu a {
  display: block;
  padding: 9px 10px;
  border-radius: 6px;
  color: #555;
  font-size: 14px;
  text-decoration: none;
}

.layout__menu a:hover { background: #f0f3f1; }
.layout__menu a.router-link-active { color: #2c7a5b; background: #eef6f1; font-weight: 600; }

.layout__user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 8px 0;
  border-top: 1px solid #ececec;
}
.layout__avatar {
  width: 32px;
  height: 32px;
  flex: none;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  color: #fff;
  background: #2c7a5b;
  font-size: 14px;
}
.layout__user-info { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.layout__user-info strong { font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.layout__user-info small { color: #aaa; font-size: 11px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.layout__user button { color: #999; font-size: 12px; }

.layout__main {
  min-width: 0;
  padding: 32px 40px 48px;
}
</style>
