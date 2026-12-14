import http from './request'
import type { PublicInfo } from '@/types'

export function getPublicInfo() {
  return http.get<any, PublicInfo>('/public/info')
}
