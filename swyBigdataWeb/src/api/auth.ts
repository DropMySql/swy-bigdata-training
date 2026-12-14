import http from './request'
import type { LoginVO, User } from '@/types'

export function login(username: string, password: string) {
  return http.post<any, LoginVO>('/auth/login', { username, password })
}

export function getMe() {
  return http.get<any, User>('/auth/me')
}

export function changePassword(oldPassword: string, newPassword: string) {
  return http.post<any, void>('/auth/password', { oldPassword, newPassword })
}

export function logout() {
  return http.post<any, void>('/auth/logout')
}
