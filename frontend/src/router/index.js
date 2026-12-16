import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

/**
 * 路由表。
 * meta.layout    —— 'blank' 表示不带侧栏的独立页面（登录）
 * meta.requiresAuth —— 是否需要登录
 * meta.permission —— 需要的权限码，与后端 sys_permission.code 完全一致，
 *                    这样后端 @PreAuthorize("hasPermission(null, 'diary:audit')") 和前端菜单能对上
 *
 * 注意：前端权限判断只是体验优化（挡住没权限的人点进来看到空白），
 * 真正的安全边界在后端每个接口的 @PreAuthorize，任务书 4.2 明确要求后端强制校验。
 */
const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { layout: 'blank', requiresAuth: false, title: '登录' }
  },
  {
    path: '/',
    redirect: '/diaries'
  },
  {
    path: '/diaries',
    name: 'diaries',
    component: () => import('@/views/DiaryListView.vue'),
    meta: { requiresAuth: true, permission: 'diary:read:own', title: '我的日记' }
  },
  {
    path: '/diaries/new',
    name: 'diary-new',
    component: () => import('@/views/DiaryEditorView.vue'),
    meta: { requiresAuth: true, permission: 'diary:create', title: '写日记' }
  },
  {
    path: '/diaries/:id/edit',
    name: 'diary-edit',
    component: () => import('@/views/DiaryEditorView.vue'),
    meta: { requiresAuth: true, permission: 'diary:update:own', title: '编辑日记' }
  },
  {
    path: '/reading',
    name: 'reading',
    component: () => import('@/views/ReadingView.vue'),
    meta: { requiresAuth: true, permission: 'diary:read:public', title: '公开日记' }
  },
  {
    path: '/review',
    name: 'review',
    component: () => import('@/views/ReviewView.vue'),
    meta: { requiresAuth: true, permission: 'diary:audit', title: '审核台' }
  },
  {
    path: '/reports',
    name: 'reports',
    component: () => import('@/views/ReportView.vue'),
    meta: { requiresAuth: true, permission: 'report:read:own', title: '我的举报' }
  },
  {
    path: '/admin/reports',
    name: 'report-admin',
    component: () => import('@/views/AdminReportView.vue'),
    meta: { requiresAuth: true, permission: 'report:read:all', title: '举报治理' }
  },
  {
    path: '/announcements',
    name: 'announcements',
    component: () => import('@/views/AnnouncementListView.vue'),
    meta: { requiresAuth: true, permission: 'announcement:read', title: '公告' }
  },
  {
    path: '/admin/announcements',
    name: 'announcement-admin',
    component: () => import('@/views/AdminAnnouncementView.vue'),
    meta: { requiresAuth: true, permission: 'announcement:manage', title: '公告管理' }
  },
  {
    path: '/rbac',
    name: 'rbac',
    component: () => import('@/views/RbacView.vue'),
    meta: { requiresAuth: true, permission: 'role:manage', title: '用户与权限' }
  },
  {
    path: '/admin/tags',
    name: 'tag-admin',
    component: () => import('@/views/AdminTagView.vue'),
    meta: { requiresAuth: true, permission: 'tag:manage', title: '标签库管理' }
  },
  {
    path: '/admin/stats',
    name: 'stats-admin',
    component: () => import('@/views/AdminStatsView.vue'),
    meta: { requiresAuth: true, permission: 'stats:view', title: '统计看板' }
  },
  // 兜底
  {
    path: '/:pathMatch(.*)*',
    redirect: '/diaries'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }

  // 刷新页面后 token 还在，但 user/permissions 是内存态、已丢失。
  // 这里回源 /me 恢复一次，否则路由守卫会把合法用户误判成无权限、菜单全隐藏。
  if (auth.isLoggedIn && !auth.user) {
    try {
      await auth.loadProfile()
    } catch {
      // 恢复失败（token 过期 / 服务端已注销）：清空本地态，回登录页
      auth.clear()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }

  // 已登录但缺少权限码：直接挡在前端，后端仍会再校验一次（双重保险）
  if (to.meta.permission && !auth.hasPermission(to.meta.permission)) {
    return { name: 'diaries' }
  }

  return true
})

router.afterEach((to) => {
  document.title = to.meta.title ? `${to.meta.title} · 日迹` : '日迹 DayTrace'
})

export default router
