import http from './request'
import type { ImageVO } from '@/types'

export interface EnvironmentPresetPayload {
  defaultCpu: number
  defaultMemoryMb: number
  defaultDiskGb: number
}

export function getEnvironmentPresets() {
  return http.get<any, ImageVO[]>('/environment/presets')
}

export function updateEnvironmentPreset(imageId: string, data: EnvironmentPresetPayload) {
  return http.put<any, ImageVO>(`/environment/presets/${imageId}`, data)
}
