import http from './request'
import type { ContainerDetail, ContainerStats, ContainerVO, PageResult } from '@/types'

export function pageContainers(params: { page?: number; size?: number; keyword?: string; state?: string }) {
  return http.get<any, PageResult<ContainerVO>>('/containers', { params })
}

export function getContainer(id: string) {
  return http.get<any, ContainerDetail>(`/containers/${id}`)
}

export function getContainerLogs(id: string, tail = 300) {
  return http.get<any, string>(`/containers/${id}/logs`, { params: { tail } })
}

export function getContainerStats(id: string) {
  return http.get<any, ContainerStats>(`/containers/${id}/stats`)
}

export function startContainer(id: string) {
  return http.post<any, void>(`/containers/${id}/start`)
}

export function stopContainer(id: string) {
  return http.post<any, void>(`/containers/${id}/stop`)
}

export function restartContainer(id: string) {
  return http.post<any, void>(`/containers/${id}/restart`)
}

export function deleteContainer(id: string) {
  return http.delete<any, void>(`/containers/${id}`)
}
