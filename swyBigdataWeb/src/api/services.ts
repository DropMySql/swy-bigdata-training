import http from './request'
import type { Id, PageResult, ServiceVO, VolumeMapping } from '@/types'

export interface ServicePayload {
  serviceName: string
  imageName: string
  imageTag?: string
  internalPort?: number
  hostPort?: number | null
  healthPath?: string
  accessPath?: string
  startupCommand?: string
  clusterIds?: Id[]
  env?: Record<string, string>
  volumes?: VolumeMapping[]
}

export function pageServices(params: { page?: number; size?: number; keyword?: string; status?: string }) {
  return http.get<any, PageResult<ServiceVO>>('/services', { params })
}

export function createService(data: ServicePayload) {
  return http.post<any, ServiceVO>('/services', data, { timeout: 300000 })
}

export function getService(id: Id) {
  return http.get<any, ServiceVO>(`/services/${id}`)
}

export function updateService(id: Id, data: ServicePayload) {
  return http.put<any, ServiceVO>(`/services/${id}`, data, { timeout: 300000 })
}

export function startService(id: Id) {
  return http.post<any, ServiceVO>(`/services/${id}/start`, null, { timeout: 180000 })
}

export function stopService(id: Id) {
  return http.post<any, ServiceVO>(`/services/${id}/stop`, null, { timeout: 180000 })
}

export function restartService(id: Id) {
  return http.post<any, ServiceVO>(`/services/${id}/restart`, null, { timeout: 180000 })
}

export function checkServiceHealth(id: Id) {
  return http.post<any, ServiceVO>(`/services/${id}/health`, null, { timeout: 60000 })
}

export function getServiceLogs(id: Id, tail = 300) {
  return http.get<any, string>(`/services/${id}/logs`, { params: { tail } })
}

export function deleteService(id: Id) {
  return http.delete<any, void>(`/services/${id}`)
}
