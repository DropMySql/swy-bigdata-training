<template>
  <div class="login-page">
    <div class="login-brand">
      <span class="eyebrow">BIG DATA TRAINING PLATFORM</span>
      <h1>轻量化大数据<br />实训管理系统</h1>
      <p>
        用真实 Docker 环境管理 Hadoop、Spark、Hive 实训集群，支持预装环境与组件安装练习两种模式，
        让学生直接在浏览器里进入 Linux 节点完成实训。
      </p>
      <div class="login-features">
        <div class="login-feature">双模式集群：预装环境 / 组件安装练习</div>
        <div class="login-feature">Web 在线终端：xterm.js + Docker Exec</div>
        <div class="login-feature">question 可视化服务统一部署</div>
        <div class="login-feature">JWT 鉴权与实训资源隔离</div>
      </div>
    </div>

    <div class="login-panel">
      <h2>登录平台</h2>
      <div class="sub">{{ app.platformName }}</div>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            size="large"
            placeholder="请输入用户名"
            autocomplete="username"
            @keyup.enter="submit"
          >
            <template #prefix><el-icon><User /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            size="large"
            placeholder="请输入密码"
            show-password
            autocomplete="current-password"
            @keyup.enter="submit"
          >
            <template #prefix><el-icon><Lock /></el-icon></template>
          </el-input>
        </el-form-item>
        <el-button type="primary" size="large" class="login-submit" :loading="loading" @click="submit">
          登录
        </el-button>
      </el-form>
      <div class="login-accounts">
        首次使用默认账号：<br />
        管理员 <strong>admin / admin123</strong> · 教师 <strong>teacher / teacher123</strong> · 学生
        <strong>student / student123</strong><br />
        登录后请立即修改默认密码。
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useAppStore } from '@/stores/app'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const app = useAppStore()

const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: 'admin', password: 'admin123' })
const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate()
  loading.value = true
  try {
    await auth.loginAction(form.username.trim(), form.password)
    ElMessage.success('登录成功')
    const redirect = (route.query.redirect as string) || '/dashboard'
    router.replace(redirect)
  } catch {
    // 请求拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  app.loadPublicInfo()
})
</script>

<style scoped>
.login-submit {
  width: 100%;
  margin-top: 6px;
  height: 44px;
  font-weight: 700;
  letter-spacing: 2px;
}
</style>
