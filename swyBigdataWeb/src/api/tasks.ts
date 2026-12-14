import http from './request'
import type { Id, PageResult, TaskDetail, TaskVO, User } from '@/types'

export interface TaskPayload {
  taskName: string
  taskDesc?: string
  taskType: string
  clusterId: Id
}

export function pageTasks(params: { page?: number; size?: number; keyword?: string; status?: string }) {
  return http.get<any, PageResult<TaskVO>>('/tasks', { params })
}

export function createTask(data: TaskPayload) {
  return http.post<any, TaskDetail>('/tasks', data)
}

export function getTask(id: Id) {
  return http.get<any, TaskDetail>(`/tasks/${id}`)
}

export function updateTask(id: Id, data: TaskPayload) {
  return http.put<any, TaskDetail>(`/tasks/${id}`, data)
}

export function deleteTask(id: Id) {
  return http.delete<any, void>(`/tasks/${id}`)
}

export function assignTask(id: Id, userIds: Id[]) {
  return http.post<any, TaskDetail>(`/tasks/${id}/assign`, { userIds })
}

export function finishTask(id: Id) {
  return http.post<any, TaskDetail>(`/tasks/${id}/finish`)
}

export function updateTaskProgress(id: Id, progress: number, userId?: Id) {
  return http.put<any, TaskDetail>(`/tasks/${id}/progress`, { progress, userId })
}

export function listStudents(keyword?: string) {
  return http.get<any, User[]>('/users/students', { params: { keyword } })
}
