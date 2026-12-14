import http from './request'
import type { OperationLog, PageResult } from '@/types'

export function pageLogs(params: {
  page?: number
  size?: number
  module?: string
  keyword?: string
  status?: string
  startTime?: string
  endTime?: string
}) {
  return http.get<any, PageResult<OperationLog>>('/logs', { params })
}
