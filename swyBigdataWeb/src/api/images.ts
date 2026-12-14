import http from './request'
import type { Id, ImageDetail, ImageVO } from '@/types'

export function listImages(params?: { keyword?: string; purpose?: string }) {
  return http.get<any, ImageVO[]>('/images', { params })
}

export function listPresets(purpose?: string) {
  return http.get<any, ImageVO[]>('/images/presets', { params: { purpose } })
}

export function getImageDetail(id: Id) {
  return http.get<any, ImageDetail>(`/images/${id}`)
}

export function detectImages() {
  return http.post<any, ImageVO[]>('/images/detect')
}

export function registerImage(data: Partial<ImageVO>) {
  return http.post<any, ImageVO>('/images', data)
}

export function updateImage(id: Id, data: Partial<ImageVO>) {
  return http.put<any, ImageVO>(`/images/${id}`, data)
}

export function pullImage(imageName: string, imageTag: string) {
  return http.post<any, void>('/images/pull', { imageName, imageTag }, { timeout: 600000 })
}

export function deleteImage(id: Id, force = false) {
  return http.delete<any, void>(`/images/${id}`, { params: { force } })
}

export function deleteLocalImage(imageId: string, force = false) {
  return http.delete<any, void>('/images/local', { params: { imageId, force } })
}
