import http from './request'
import type {
  ClusterDetail,
  ClusterEnvironment,
  ClusterNode,
  ClusterNodeSpec,
  ClusterVO,
  ContainerStats,
  NetworkInfo,
  Id,
  PageResult
} from '@/types'

export interface ClusterCreatePayload {
  clusterName: string
  mode: string
  description?: string
  sshTrust?: boolean
  nodes: ClusterNodeSpec[]
}

export function pageClusters(params: { page?: number; size?: number; keyword?: string; status?: string }) {
  return http.get<any, PageResult<ClusterVO>>('/clusters', { params })
}

export function createCluster(data: ClusterCreatePayload) {
  return http.post<any, ClusterDetail>('/clusters', data, { timeout: 600000 })
}

export function getCluster(id: Id) {
  return http.get<any, ClusterDetail>(`/clusters/${id}`)
}

export function updateCluster(id: Id, data: { clusterName: string; description?: string }) {
  return http.put<any, ClusterDetail>(`/clusters/${id}`, data)
}

export function startCluster(id: Id) {
  return http.post<any, ClusterDetail>(`/clusters/${id}/start`, null, { timeout: 300000 })
}

export function stopCluster(id: Id) {
  return http.post<any, ClusterDetail>(`/clusters/${id}/stop`, null, { timeout: 300000 })
}

export function restartCluster(id: Id) {
  return http.post<any, ClusterDetail>(`/clusters/${id}/restart`, null, { timeout: 300000 })
}

export function refreshCluster(id: Id) {
  return http.post<any, ClusterDetail>(`/clusters/${id}/refresh`)
}

export function deleteCluster(id: Id) {
  return http.delete<any, void>(`/clusters/${id}`, { timeout: 300000 })
}

export function getClusterNodes(id: Id) {
  return http.get<any, ClusterNode[]>(`/clusters/${id}/nodes`)
}

export function getNodeLogs(clusterId: Id, nodeId: Id, tail = 300) {
  return http.get<any, string>(`/clusters/${clusterId}/nodes/${nodeId}/logs`, { params: { tail } })
}

export function getNodeStats(clusterId: Id, nodeId: Id) {
  return http.get<any, ContainerStats>(`/clusters/${clusterId}/nodes/${nodeId}/stats`)
}

export function getNodeNetwork(clusterId: Id, nodeId: Id) {
  return http.get<any, NetworkInfo>(`/clusters/${clusterId}/nodes/${nodeId}/network`)
}

export function getClusterEnvironment(id: Id) {
  return http.get<any, ClusterEnvironment>(`/clusters/${id}/environment-check`, { timeout: 120000 })
}
