import http from './request'
import type { Id, PageResult, TaskDetail, TaskFile, TaskVO, User } from '@/types'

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

export function listTaskFiles(taskId: Id) {
  return http.get<any, TaskFile[]>(`/tasks/${taskId}/files`)
}

export function uploadTaskFile(taskId: Id, file: File) {
  const form = new FormData()
  form.append('file', file)
  return http.post<any, TaskFile>(`/tasks/${taskId}/files`, form, {
    headers: { 'Content-Type': 'multipart/form-data' },
    timeout: 300000
  })
}

export function downloadTaskFile(taskId: Id, fileId: Id) {
  return http.get<any, Blob>(`/tasks/${taskId}/files/${fileId}/download`, {
    responseType: 'blob',
    timeout: 300000
  })
}

export function deleteTaskFile(taskId: Id, fileId: Id) {
  return http.delete<any, void>(`/tasks/${taskId}/files/${fileId}`)
}
