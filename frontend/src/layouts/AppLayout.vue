<template>
  <div class="layout">
    <!-- 侧栏结构先占位，样式与菜单项等设计稿确定后填充；
         公告模块落地后先把入口挂进来，避免页面做完了却没地方进。 -->
    <aside class="layout__nav">
      <slot name="nav">
        <nav class="layout__nav-inner">
          <p class="layout__tip">侧栏占位 · 等设计稿</p>
          <ul class="layout__menu">
            <li><router-link to="/diaries">我的日记</router-link></li>
            <li v-if="auth.hasPermission('diary:audit')">
              <router-link to="/review">审核台</router-link>
            </li>
            <li v-if="auth.hasPermission('announcement:read')">
              <router-link to="/announcements">公告</router-link>
            </li>
            <li v-if="auth.hasPermission('announcement:manage')">
              <router-link to="/admin/announcements">公告管理</router-link>
            </li>
            <li v-if="auth.hasPermission('role:manage')">
              <router-link to="/rbac">用户与权限</router-link>
            </li>
          </ul>
        </nav>
      </slot>
    </aside>

    <main class="layout__main">
      <router-view />
    </main>
  </div>
</template>

<script setup>
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 248px minmax(0, 1fr);
  min-height: 100vh;
}

.layout__nav {
  border-right: 1px solid #e5e5e5;
  padding: 24px 16px;
}

.layout__tip {
  font-size: 12px;
  color: #999;
}

.layout__menu {
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.layout__menu a {
  display: block;
  padding: 8px 10px;
  border-radius: 6px;
  color: #555;
  font-size: 14px;
}

.layout__menu a:hover {
  background: #f5f5f5;
}

.layout__menu a.router-link-active {
  color: #2c7a5b;
  background: #eef6f1;
}

.layout__main {
  min-width: 0;
  padding: 32px 40px 48px;
}
</style>
