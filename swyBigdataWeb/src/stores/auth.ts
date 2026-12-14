import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import type { User } from '@/types'
import * as authApi from '@/api/auth'
import { TOKEN_KEY } from '@/api/request'

const USER_KEY = 'swy_bigdata_user'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string>(localStorage.getItem(TOKEN_KEY) || '')
  const user = ref<User | null>(readUser())

  const isLoggedIn = computed(() => Boolean(token.value))
  const role = computed(() => user.value?.primaryRole || '')
  const displayName = computed(() => user.value?.realName || user.value?.username || '')

  function readUser(): User | null {
    try {
      const raw = localStorage.getItem(USER_KEY)
      return raw ? (JSON.parse(raw) as User) : null
    } catch {
      return null
    }
  }

  function setSession(newToken: string, newUser: User) {
    token.value = newToken
    user.value = newUser
    localStorage.setItem(TOKEN_KEY, newToken)
    localStorage.setItem(USER_KEY, JSON.stringify(newUser))
  }

  function setUser(newUser: User) {
    user.value = newUser
    localStorage.setItem(USER_KEY, JSON.stringify(newUser))
  }

  async function loginAction(username: string, password: string) {
    const result = await authApi.login(username, password)
    setSession(result.token, result.user)
    return result
  }

  async function fetchMe() {
    const result = await authApi.getMe()
    setUser(result)
    return result
  }

  function hasRole(...roles: string[]) {
    return Boolean(user.value && roles.some((item) => user.value?.roles.includes(item)))
  }

  async function logoutAction() {
    try {
      await authApi.logout()
    } catch {
      // 忽略退出接口异常
    }
    token.value = ''
    user.value = null
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  return {
    token,
    user,
    isLoggedIn,
    role,
    displayName,
    loginAction,
    fetchMe,
    setUser,
    hasRole,
    logoutAction
  }
})
