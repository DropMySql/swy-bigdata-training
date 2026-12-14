import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    component: () => import('@/layout/index.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'dashboard',
        component: () => import('@/views/DashboardView.vue'),
        meta: { title: '工作台', icon: 'Odometer' }
      },
      {
        path: 'images',
        name: 'images',
        component: () => import('@/views/ImagesView.vue'),
        meta: { title: '镜像管理', icon: 'Picture', roles: ['ADMIN', 'TEACHER'] }
      },
      {
        path: 'clusters',
        name: 'clusters',
        component: () => import('@/views/ClustersView.vue'),
        meta: { title: '集群管理', icon: 'Grid' }
      },
      {
        path: 'clusters/:id',
        name: 'cluster-detail',
        component: () => import('@/views/ClusterDetailView.vue'),
        meta: { title: '集群详情', hidden: true }
      },
      {
        path: 'containers',
        name: 'containers',
        component: () => import('@/views/ContainerCenterView.vue'),
        meta: { title: '容器管理', icon: 'Box' }
      },
      {
        path: 'tasks',
        name: 'tasks',
        component: () => import('@/views/TasksView.vue'),
        meta: { title: '实训任务', icon: 'List' }
      },
      {
        path: 'terminal',
        name: 'terminal',
        component: () => import('@/views/TerminalView.vue'),
        meta: { title: '在线终端', icon: 'Monitor' }
      },
      {
        path: 'services',
        redirect: { path: '/containers', query: { tab: 'services' } }
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('@/views/UsersView.vue'),
        meta: { title: '用户管理', icon: 'User', roles: ['ADMIN'] }
      },
      {
        path: 'logs',
        name: 'logs',
        component: () => import('@/views/LogsView.vue'),
        meta: { title: '操作日志', icon: 'Document', roles: ['ADMIN', 'TEACHER'] }
      },
      {
        path: 'environment',
        name: 'environment',
        component: () => import('@/views/EnvironmentView.vue'),
        meta: { title: '环境配置', icon: 'SetUp', roles: ['ADMIN'] }
      },
      {
        path: 'settings',
        name: 'settings',
        component: () => import('@/views/SettingsView.vue'),
        meta: { title: '系统设置', icon: 'Setting', roles: ['ADMIN'] }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'not-found',
    component: () => import('@/views/NotFoundView.vue'),
    meta: { title: '页面不存在', public: true }
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  const app = useAppStore()
  document.title = `${to.meta.title || '工作台'} - ${app.platformName}`
  if (to.meta.public) {
    if (to.path === '/login' && auth.isLoggedIn) {
      return '/dashboard'
    }
    return true
  }
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (!auth.user) {
    try {
      await auth.fetchMe()
    } catch {
      await auth.logoutAction()
      return { path: '/login', query: { redirect: to.fullPath } }
    }
  }
  const roles = (to.meta.roles as string[] | undefined) || []
  if (roles.length > 0 && !auth.hasRole(...roles)) {
    ElMessage.warning('当前账号无权访问该页面')
    return '/dashboard'
  }
  return true
})

export default router
