import http from './request'
import type { Id, TerminalNode, TerminalTicket } from '@/types'

export function getTerminalNodes() {
  return http.get<any, TerminalNode[]>('/terminal/nodes')
}

export function createTicket(nodeId: Id) {
  return http.post<any, TerminalTicket>('/terminal/ticket', { nodeId })
}
