import http from './request'
import type { DockerInfo } from '@/types'

export function getSettings() {
  return http.get<any, Record<string, string>>('/settings')
}

export function updateSettings(values: Record<string, string>) {
  return http.put<any, Record<string, string>>('/settings', { values })
}

export function getSystemInfo() {
  return http.get<any, Record<string, any>>('/settings/system')
}

export function getDockerInfo() {
  return http.get<any, DockerInfo>('/monitor/docker')
}
