<template>
  <div class="auth-page">
    <div class="auth-decor auth-decor-one"></div>
    <div class="auth-decor auth-decor-two"></div>
    <div class="auth-wave"></div>

    <section class="auth-hero">
      <div class="auth-brand">
        <svg class="auth-logo" viewBox="0 0 74 58" aria-hidden="true">
          <path d="M22 46h33a13 13 0 0 0 2.3-25.8A20 20 0 0 0 19 15.7 15.2 15.2 0 0 0 22 46Z" fill="#dbeafe" stroke="#2f6fed" stroke-width="2.4" />
          <ellipse cx="38" cy="25" rx="15" ry="6" fill="#eef6ff" stroke="#2f6fed" stroke-width="2.2" />
          <path d="M23 25v12c0 3.3 6.7 6 15 6s15-2.7 15-6V25" fill="#f4f9ff" stroke="#2f6fed" stroke-width="2.2" />
          <path d="M23 32c0 3.3 6.7 6 15 6s15-2.7 15-6" fill="none" stroke="#2f6fed" stroke-width="2.2" />
          <path d="M23 38c0 3.3 6.7 6 15 6s15-2.7 15-6" fill="none" stroke="#2f6fed" stroke-width="2.2" />
        </svg>
        <div>
          <h1>大数据实训管理系统</h1>
          <p>学以致用 · 实践创新 · 成就未来</p>
        </div>
      </div>

      <div class="auth-illustration" aria-hidden="true">
        <svg viewBox="0 0 520 330" role="presentation">
          <defs>
            <linearGradient id="authServer" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stop-color="#9dc6ff" />
              <stop offset="1" stop-color="#4f8df7" />
            </linearGradient>
            <linearGradient id="authLaptop" x1="0" y1="0" x2="1" y2="1">
              <stop offset="0" stop-color="#dbeafe" />
              <stop offset="1" stop-color="#88b7ff" />
            </linearGradient>
            <filter id="authShadow" x="-30%" y="-30%" width="160%" height="180%">
              <feDropShadow dx="0" dy="12" stdDeviation="12" flood-color="#5b8fe8" flood-opacity=".2" />
            </filter>
          </defs>
          <ellipse cx="260" cy="294" rx="205" ry="22" fill="#b7d3fb" opacity=".45" />
          <g filter="url(#authShadow)">
            <g transform="translate(78 102)">
              <rect x="0" y="0" width="78" height="152" rx="9" fill="url(#authServer)" />
              <rect x="9" y="14" width="60" height="18" rx="4" fill="#eaf3ff" opacity=".9" />
              <rect x="9" y="40" width="60" height="18" rx="4" fill="#eaf3ff" opacity=".7" />
              <rect x="9" y="66" width="60" height="18" rx="4" fill="#eaf3ff" opacity=".9" />
              <circle cx="18" cy="23" r="3" fill="#2f6fed" />
              <circle cx="18" cy="49" r="3" fill="#2f6fed" />
              <circle cx="18" cy="75" r="3" fill="#2f6fed" />
            </g>
            <g transform="translate(166 62)">
              <rect x="0" y="0" width="92" height="192" rx="10" fill="url(#authServer)" />
              <rect x="11" y="16" width="70" height="22" rx="5" fill="#eef6ff" opacity=".92" />
              <rect x="11" y="46" width="70" height="22" rx="5" fill="#eef6ff" opacity=".7" />
              <rect x="11" y="76" width="70" height="22" rx="5" fill="#eef6ff" opacity=".92" />
              <rect x="11" y="106" width="70" height="22" rx="5" fill="#eef6ff" opacity=".7" />
              <rect x="11" y="136" width="70" height="22" rx="5" fill="#eef6ff" opacity=".92" />
              <circle cx="21" cy="27" r="3" fill="#2f6fed" />
              <circle cx="21" cy="57" r="3" fill="#2f6fed" />
              <circle cx="21" cy="87" r="3" fill="#2f6fed" />
              <circle cx="21" cy="117" r="3" fill="#2f6fed" />
              <circle cx="21" cy="147" r="3" fill="#2f6fed" />
            </g>
            <g transform="translate(288 188)">
              <path d="M18 0h136a10 10 0 0 1 10 10v70H8V10A10 10 0 0 1 18 0Z" fill="url(#authLaptop)" />
              <rect x="18" y="12" width="136" height="55" rx="5" fill="#eef6ff" />
              <path d="M4 80h168l18 20H-14L4 80Z" fill="#b8d5ff" />
              <rect x="26" y="24" width="16" height="28" rx="3" fill="#84b3ff" />
              <rect x="50" y="18" width="16" height="34" rx="3" fill="#5f97f7" />
              <rect x="74" y="30" width="16" height="22" rx="3" fill="#9bc4ff" />
              <rect x="98" y="22" width="16" height="30" rx="3" fill="#5f97f7" />
              <rect x="122" y="14" width="16" height="38" rx="3" fill="#3478ee" />
            </g>
          </g>
        </svg>
      </div>
    </section>

    <section class="auth-card">
      <div class="auth-card-head">
        <span class="auth-user-mark">
          <el-icon><UserFilled /></el-icon>
        </span>
        <h2>用户登录</h2>
      </div>

      <div class="auth-roles">
        <button
          v-for="item in roles"
          :key="item.value"
          type="button"
          class="auth-role"
          :class="{ active: role === item.value }"
          @click="selectRole(item.value)"
        >
          <span class="auth-role-icon">{{ item.short }}</span>
          {{ item.label }}
        </button>
      </div>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent>
        <el-form-item prop="username">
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
        <el-form-item prop="password">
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
        <div class="auth-options">
          <el-checkbox v-model="remember">记住账号</el-checkbox>
        </div>
        <el-button type="primary" size="large" class="auth-submit" :loading="loading" @click="submit">
          登 录
        </el-button>
      </el-form>
    </section>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Lock, User, UserFilled } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const REMEMBER_KEY = 'swy_bigdata_remember_username'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const roles = [
  { label: '管理员', short: '管', value: 'ADMIN', username: 'admin' },
  { label: '教师端', short: '教', value: 'TEACHER', username: 'teacher' },
  { label: '学生端', short: '学', value: 'STUDENT', username: 'student' }
]

const role = ref('ADMIN')
const remember = ref(false)
const formRef = ref<FormInstance>()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }]
}

function selectRole(value: string) {
  role.value = value
  const selected = roles.find((item) => item.value === value)
  if (selected) {
    form.username = selected.username
    form.password = ''
    formRef.value?.clearValidate()
  }
}

async function submit() {
  if (!formRef.value) return
  await formRef.value.validate()
  loading.value = true
  try {
    await auth.loginAction(form.username.trim(), form.password)
    if (remember.value) {
      localStorage.setItem(REMEMBER_KEY, form.username.trim())
    } else {
      localStorage.removeItem(REMEMBER_KEY)
    }
    ElMessage.success('登录成功')
    router.replace((route.query.redirect as string) || '/dashboard')
  } catch {
    // 请求拦截器已提示
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  const saved = localStorage.getItem(REMEMBER_KEY)
  if (saved) {
    form.username = saved
    remember.value = true
  }
})
</script>

<style scoped>
.auth-page {
  position: relative;
  min-height: 100vh;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 5vw;
  padding: 4vh 6vw;
  background: linear-gradient(135deg, #f2f8ff 0%, #dcecff 48%, #c9e1ff 100%);
  color: #102a56;
}

.auth-decor {
  position: absolute;
  border-radius: 50%;
  pointer-events: none;
  filter: blur(2px);
}

.auth-decor-one {
  width: 460px;
  height: 460px;
  top: -190px;
  left: -150px;
  background: rgba(255, 255, 255, 0.5);
}

.auth-decor-two {
  width: 360px;
  height: 360px;
  right: -120px;
  bottom: -150px;
  background: rgba(93, 156, 255, 0.14);
}

.auth-wave {
  position: absolute;
  left: -5%;
  right: -5%;
  bottom: -80px;
  height: 190px;
  border-radius: 50% 50% 0 0;
  background: linear-gradient(180deg, rgba(123, 178, 255, 0.22), rgba(83, 145, 240, 0.42));
  transform: rotate(-3deg);
  pointer-events: none;
}

.auth-hero {
  position: relative;
  z-index: 2;
  flex: 1.25;
  max-width: 760px;
}

.auth-brand {
  display: flex;
  align-items: center;
  gap: 18px;
}

.auth-logo {
  width: 82px;
  height: 64px;
  flex: 0 0 auto;
}

.auth-brand h1 {
  margin: 0;
  font-size: clamp(30px, 3.1vw, 46px);
  line-height: 1.1;
  letter-spacing: 0.5px;
  color: #0e2f66;
}

.auth-brand p {
  margin: 12px 0 0;
  color: #5d7da9;
  font-size: 15px;
  letter-spacing: 5px;
}

.auth-illustration {
  margin-top: 5vh;
  width: min(100%, 610px);
}

.auth-illustration svg {
  display: block;
  width: 100%;
  height: auto;
}

.auth-card {
  position: relative;
  z-index: 3;
  width: min(430px, 100%);
  flex: 0 0 430px;
  background: rgba(255, 255, 255, 0.96);
  border-radius: 22px;
  padding: 34px 40px 38px;
  box-shadow: 0 30px 70px rgba(44, 94, 170, 0.18), 0 4px 16px rgba(44, 94, 170, 0.08);
}

.auth-card-head {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding-bottom: 18px;
  border-bottom: 1px solid #e8f0fb;
  margin-bottom: 22px;
}

.auth-card-head h2 {
  margin: 0;
  color: #102a56;
  font-size: 26px;
  letter-spacing: 1px;
}

.auth-user-mark {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  background: #e8f2ff;
  color: #2f6fed;
  font-size: 23px;
}

.auth-roles {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 20px;
}

.auth-role {
  height: 40px;
  border: 1px solid #e1ebf8;
  border-radius: 9px;
  background: #f8fbff;
  color: #4d678b;
  font-size: 13px;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  transition: all .18s ease;
}

.auth-role:hover {
  border-color: #9fc4ff;
  color: #245bb5;
}

.auth-role.active {
  border-color: #2f6fed;
  background: linear-gradient(135deg, #2f6fed, #4c8cf5);
  color: #fff;
  box-shadow: 0 8px 18px rgba(47, 111, 237, 0.22);
}

.auth-role-icon {
  font-size: 13px;
  font-weight: 700;
  opacity: .9;
}

.auth-card :deep(.el-form-item) {
  margin-bottom: 16px;
}

.auth-card :deep(.el-input__wrapper) {
  min-height: 46px;
  border-radius: 9px;
  box-shadow: 0 0 0 1px #dfe9f6 inset;
}

.auth-card :deep(.el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #2f6fed inset;
}

.auth-options {
  display: flex;
  justify-content: flex-start;
  margin: -2px 0 16px;
}

.auth-submit {
  width: 100%;
  height: 48px;
  border: none;
  border-radius: 9px;
  font-size: 16px;
  font-weight: 700;
  letter-spacing: 5px;
  background: linear-gradient(135deg, #2f6fed, #4b8df6);
  box-shadow: 0 10px 22px rgba(47, 111, 237, 0.24);
}

@media (max-width: 1080px) {
  .auth-page {
    justify-content: center;
    padding: 6vh 6vw;
  }

  .auth-hero {
    display: none;
  }

  .auth-card {
    flex: 0 0 min(430px, 100%);
  }
}

@media (max-width: 520px) {
  .auth-card {
    padding: 28px 22px 30px;
    border-radius: 18px;
  }

  .auth-card-head h2 {
    font-size: 22px;
  }
}
</style>
