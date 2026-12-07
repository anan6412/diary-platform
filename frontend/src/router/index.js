import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

/**
 * 路由表。
 * meta.layout    —— 'blank' 表示不带侧栏的独立页面（登录、公开阅读）
 * meta.requiresAuth —— 是否需要登录
 * meta.permission —— 需要的权限码，与后端 sys_permission.code 完全一致，
 *                    这样后端 @PreAuthorize("hasAuthority('diary:audit')") 和前端菜单能对上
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
    meta: { requiresAuth: true, title: '我的日记' }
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
    path: '/review',
    name: 'review',
    component: () => import('@/views/ReviewView.vue'),
    meta: { requiresAuth: true, permission: 'diary:audit', title: '审核台' }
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
    path: '/p/:id',
    name: 'reading',
    component: () => import('@/views/ReadingView.vue'),
    meta: { layout: 'blank', requiresAuth: false, title: '阅读' }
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

router.beforeEach((to) => {
  const auth = useAuthStore()

  if (to.meta.requiresAuth && !auth.isLoggedIn) {
    return { name: 'login', query: { redirect: to.fullPath } }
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
