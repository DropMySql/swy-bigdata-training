import http from './request'
import type { DashboardVO } from '@/types'

export function getDashboard() {
  return http.get<any, DashboardVO>('/dashboard')
}
