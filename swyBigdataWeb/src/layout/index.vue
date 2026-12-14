<template>
  <el-container class="app-shell">
    <el-aside class="app-sidebar" :width="app.collapsed ? '74px' : '236px'">
      <div class="brand" :class="{ mini: app.collapsed }">
        <div class="brand-mark">BD</div>
        <div v-show="!app.collapsed" class="brand-text">
          <strong>大数据实训</strong>
          <span>Training Platform</span>
        </div>
      </div>
      <el-menu
        :default-active="activeMenu"
        :collapse="app.collapsed"
        :collapse-transition="false"
        router
        class="app-menu"
        background-color="transparent"
        text-color="rgba(226,232,240,.72)"
        active-text-color="#ffffff"
      >
        <el-menu-item v-for="item in menuItems" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <template #title>{{ item.title }}</template>
        </el-menu-item>
      </el-menu>
      <div v-show="!app.collapsed" class="sidebar-footer">
        <span class="dot" :class="app.dockerConnected ? 'ok' : 'bad'"></span>
        Docker {{ app.dockerConnected ? '已连接' : '未连接' }}
        <small>v{{ app.version }}</small>
      </div>
    </el-aside>

    <el-container class="app-body">
      <el-header class="app-header">
        <div class="header-left">
          <el-button text class="collapse-btn" @click="app.toggleSidebar">
            <el-icon><Fold v-if="!app.collapsed" /><Expand v-else /></el-icon>
          </el-button>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/dashboard' }">工作台</el-breadcrumb-item>
            <el-breadcrumb-item v-if="route.path !== '/dashboard'">{{ route.meta.title }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-tag v-if="auth.user" size="small" effect="plain" class="role-tag">
            {{ roleLabel(auth.role) }}
          </el-tag>
          <el-dropdown trigger="click" @command="handleCommand">
            <span class="user-chip">
              <span class="avatar">{{ (auth.displayName || 'U').slice(0, 1) }}</span>
              <span class="user-meta">
                <strong>{{ auth.displayName }}</strong>
                <small>{{ auth.user?.username }}</small>
              </span>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="password">
                  <el-icon><Lock /></el-icon>修改密码
                </el-dropdown-item>
                <el-dropdown-item command="logout" divided>
                  <el-icon><SwitchButton /></el-icon>退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <el-main class="app-main">
        <router-view />
      </el-main>
    </el-container>

    <el-dialog v-model="passwordVisible" title="修改密码" width="420px" :close-on-click-modal="false">
      <el-form ref="passwordFormRef" :model="passwordForm" :rules="passwordRules" label-width="90px">
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password autocomplete="off" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="passwordForm.newPassword" type="password" show-password autocomplete="off" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password autocomplete="off" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" :loading="passwordSaving" @click="submitPassword">保存</el-button>
      </template>
    </el-dialog>
  </el-container>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'
import { changePassword } from '@/api/auth'
import { roleLabel } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const app = useAppStore()

interface MenuItem {
  path: string
  title: string
  icon: string
  roles?: string[]
}

const allMenus: MenuItem[] = [
  { path: '/dashboard', title: '工作台', icon: 'Odometer' },
  { path: '/images', title: '镜像管理', icon: 'Picture', roles: ['ADMIN', 'TEACHER'] },
  { path: '/clusters', title: '集群管理', icon: 'Grid' },
  { path: '/containers', title: '容器管理', icon: 'Box', roles: ['ADMIN', 'TEACHER'] },
  { path: '/tasks', title: '实训任务', icon: 'List' },
  { path: '/terminal', title: '在线终端', icon: 'Monitor' },
  { path: '/environment', title: '环境配置', icon: 'SetUp', roles: ['ADMIN'] },
  { path: '/users', title: '用户管理', icon: 'User', roles: ['ADMIN'] },
  { path: '/logs', title: '操作日志', icon: 'Document', roles: ['ADMIN', 'TEACHER'] },
  { path: '/settings', title: '系统设置', icon: 'Setting', roles: ['ADMIN'] }
]

const menuItems = computed(() =>
  allMenus.filter((item) => !item.roles || auth.hasRole(...item.roles))
)

const activeMenu = computed(() => (route.path.startsWith('/clusters/') ? '/clusters' : route.path))

const passwordVisible = ref(false)
const passwordSaving = ref(false)
const passwordFormRef = ref<FormInstance>()
const passwordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const passwordRules: FormRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度为 6-64 位', trigger: 'blur' }
  ],
  confirmPassword: [
    {
      validator: (_rule, value, callback) => {
        if (!value) callback(new Error('请再次输入新密码'))
        else if (value !== passwordForm.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur'
    }
  ]
}

async function handleCommand(command: string) {
  if (command === 'password') {
    passwordVisible.value = true
    return
  }
  if (command === 'logout') {
    await ElMessageBox.confirm('确定退出当前登录吗？', '退出登录', { type: 'warning' })
    await auth.logoutAction()
    router.replace('/login')
  }
}

async function submitPassword() {
  if (!passwordFormRef.value) return
  await passwordFormRef.value.validate()
  passwordSaving.value = true
  try {
    await changePassword(passwordForm.oldPassword, passwordForm.newPassword)
    ElMessage.success('密码修改成功，请重新登录')
    passwordVisible.value = false
    await auth.logoutAction()
    router.replace('/login')
  } finally {
    passwordSaving.value = false
  }
}

onMounted(() => {
  app.loadPublicInfo()
})
</script>
