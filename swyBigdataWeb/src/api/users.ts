import http from './request'
import type { Id, PageResult, RoleOption, User } from '@/types'

export interface UserPayload {
  username?: string
  password?: string
  realName?: string
  email?: string
  phone?: string
  status?: number
  roles?: string[]
}

export function pageUsers(params: {
  page?: number
  size?: number
  keyword?: string
  role?: string
  status?: number
}) {
  return http.get<any, PageResult<User>>('/users', { params })
}

export function createUser(data: UserPayload) {
  return http.post<any, User>('/users', data)
}

export function updateUser(id: Id, data: UserPayload) {
  return http.put<any, User>(`/users/${id}`, data)
}

export function deleteUser(id: Id) {
  return http.delete<any, void>(`/users/${id}`)
}

export function resetPassword(id: Id, newPassword: string) {
  return http.post<any, void>(`/users/${id}/reset-password`, { newPassword })
}

export function listRoles() {
  return http.get<any, RoleOption[]>('/users/roles')
}
