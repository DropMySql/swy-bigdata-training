import { ElMessage } from 'element-plus'

export const roleLabels: Record<string, string> = {
  ADMIN: '管理员',
  TEACHER: '教师',
  STUDENT: '学生'
}

export const modeLabels: Record<string, string> = {
  PREINSTALLED: '预装大数据环境',
  PRACTICE: '组件安装练习'
}

export const purposeLabels: Record<string, string> = {
  BIGDATA: '预装大数据',
  PRACTICE: '练习镜像',
  QUESTION: '可视化服务'
}

export const clusterStatusLabels: Record<string, string> = {
  CREATING: '创建中',
  RUNNING: '运行中',
  STOPPED: '已停止',
  PARTIAL: '部分运行',
  ERROR: '异常',
  DELETED: '已删除'
}

export const taskStatusLabels: Record<string, string> = {
  DRAFT: '草稿',
  RUNNING: '进行中',
  FINISHED: '已结束'
}

export const serviceStatusLabels: Record<string, string> = {
  CREATING: '创建中',
  RUNNING: '运行中',
  STOPPED: '已停止',
  ERROR: '异常'
}

export const healthLabels: Record<string, string> = {
  HEALTHY: '健康',
  UNHEALTHY: '异常',
  UNKNOWN: '未检查'
}

export const nodeStatusLabels: Record<string, string> = {
  CREATING: '创建中',
  CREATED: '已创建',
  RUNNING: '运行中',
  STOPPED: '已停止',
  MISSING: '容器丢失',
  ERROR: '异常'
}

export function statusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  switch (status) {
    case 'RUNNING':
    case 'HEALTHY':
    case 'FINISHED':
    case 'SUCCESS':
      return 'success'
    case 'CREATING':
    case 'PARTIAL':
    case 'DRAFT':
    case 'ASSIGNED':
      return 'warning'
    case 'ERROR':
    case 'MISSING':
    case 'UNHEALTHY':
    case 'FAIL':
      return 'danger'
    case 'STOPPED':
    case 'UNKNOWN':
      return 'info'
    default:
      return 'info'
  }
}

export function roleLabel(role?: string): string {
  return role ? roleLabels[role] || role : '-'
}

export function formatBytes(bytes?: number): string {
  if (!bytes || bytes <= 0) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let value = bytes
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index++
  }
  return `${value.toFixed(2)} ${units[index]}`
}

export function formatDate(value?: string): string {
  if (!value) return '-'
  return value.replace('T', ' ').slice(0, 19)
}

export function formatShortDate(value?: string): string {
  if (!value) return '-'
  return value.replace('T', ' ').slice(5, 16)
}

export function formatMemory(mb?: number): string {
  if (!mb) return '0 MB'
  return mb >= 1024 ? `${(mb / 1024).toFixed(1)} GB` : `${mb} MB`
}

export function buildWsUrl(path: string, ticket: string): string {
  const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
  return `${protocol}://${window.location.host}${path}?ticket=${encodeURIComponent(ticket)}`
}
