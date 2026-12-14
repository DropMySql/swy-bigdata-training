import http from './request'
import type { HarborConfig, HarborPullResult, HarborTestResult } from '@/types'

export interface HarborConfigPayload {
  enabled: boolean
  url: string
  project: string
  username: string
  password?: string
}

export function getHarborConfig() {
  return http.get<any, HarborConfig>('/settings/harbor')
}

export function saveHarborConfig(data: HarborConfigPayload) {
  return http.put<any, HarborConfig>('/settings/harbor', data)
}

export function testHarborConfig() {
  return http.post<any, HarborTestResult>('/settings/harbor/test')
}

export function pullHarborImage(imageName: string, imageTag: string, project?: string) {
  return http.post<any, HarborPullResult>('/images/harbor/pull', {
    imageName,
    imageTag,
    project
  }, { timeout: 600000 })
}
