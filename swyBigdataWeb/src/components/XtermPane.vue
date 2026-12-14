<template>
  <div class="xterm-host">
    <div ref="hostRef" class="xterm-mount"></div>
    <div v-if="status !== 'connected'" class="terminal-overlay">
      <div class="overlay-card">
        <el-tag :type="status === 'connecting' ? 'warning' : status === 'error' ? 'danger' : 'info'" effect="dark">
          {{ statusText }}
        </el-tag>
        <div class="overlay-message">{{ message }}</div>
        <el-button v-if="status !== 'connecting'" type="primary" size="small" @click="connect">重新连接</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'
import { createTicket } from '@/api/terminal'
import type { TerminalNode } from '@/types'
import { buildWsUrl } from '@/utils/format'

const props = defineProps<{ node: TerminalNode; active: boolean }>()

const hostRef = ref<HTMLDivElement>()
let term: Terminal | null = null
let fitAddon: FitAddon | null = null
let socket: WebSocket | null = null
let resizeObserver: ResizeObserver | null = null
let manualClose = false
let reconnectAttempts = 0

const status = ref<'idle' | 'connecting' | 'connected' | 'closed' | 'error'>('idle')
const message = ref('准备连接终端')

const statusText = computed(() => {
  if (status.value === 'connecting') return '正在连接'
  if (status.value === 'connected') return '已连接'
  if (status.value === 'error') return '连接异常'
  return '连接已关闭'
})

function initTerminal() {
  if (!hostRef.value) return
  term = new Terminal({
    cursorBlink: true,
    convertEol: false,
    fontFamily: "'Cascadia Code', 'JetBrains Mono', Consolas, monospace",
    fontSize: 13,
    lineHeight: 1.25,
    scrollback: 5000,
    theme: {
      background: '#0b1220',
      foreground: '#d7e3f4',
      cursor: '#38bdf8',
      selectionBackground: '#1e3a5f',
      black: '#0b1220',
      red: '#f87171',
      green: '#34d399',
      yellow: '#fbbf24',
      blue: '#60a5fa',
      magenta: '#c084fc',
      cyan: '#22d3ee',
      white: '#e2e8f0'
    }
  })
  fitAddon = new FitAddon()
  term.loadAddon(fitAddon)
  term.open(hostRef.value)
  fitAddon.fit()
  term.onData((data) => {
    if (socket && socket.readyState === WebSocket.OPEN) {
      socket.send(JSON.stringify({ type: 'input', data }))
    }
  })
  term.onResize(({ cols, rows }) => {
    if (socket && socket.readyState === WebSocket.OPEN) {
      socket.send(JSON.stringify({ type: 'resize', cols, rows }))
    }
  })
  resizeObserver = new ResizeObserver(() => {
    if (props.active) {
      requestAnimationFrame(() => fitTerminal())
    }
  })
  resizeObserver.observe(hostRef.value)
}

function fitTerminal() {
  if (!fitAddon || !term) return
  try {
    fitAddon.fit()
  } catch {
    // 隐藏状态下 fit 可能失败
  }
}

async function connect() {
  if (!term) return
  manualClose = false
  status.value = 'connecting'
  message.value = '正在申请终端凭据…'
  try {
    const ticket = await createTicket(props.node.nodeId)
    message.value = `正在连接 ${ticket.clusterName} / ${ticket.nodeName}…`
    const url = buildWsUrl(ticket.wsPath, ticket.ticket)
    if (socket) {
      try {
        socket.close()
      } catch {
        // ignore
      }
    }
    socket = new WebSocket(url)
    socket.onopen = () => {
      status.value = 'connected'
      message.value = ''
      reconnectAttempts = 0
      nextTick(() => {
        fitTerminal()
        sendResize()
      })
    }
    socket.onmessage = (event) => handleMessage(event.data)
    socket.onerror = () => {
      status.value = 'error'
      message.value = 'WebSocket 连接失败'
    }
    socket.onclose = () => {
      if (manualClose) return
      status.value = status.value === 'error' ? 'error' : 'closed'
      message.value = '终端连接已关闭'
      writeLine('\r\n\x1b[33m● 终端连接已关闭，可点击“重新连接”\x1b[0m', true)
      if (reconnectAttempts < 2 && status.value !== 'error') {
        reconnectAttempts++
        setTimeout(() => {
          if (!manualClose && status.value === 'closed') {
            connect()
          }
        }, 1200)
      }
    }
  } catch (error: any) {
    status.value = 'error'
    message.value = error?.message || '终端连接失败'
    writeLine(`\r\n\x1b[31m● ${message.value}\x1b[0m`, true)
  }
}

function handleMessage(raw: string) {
  let data: any
  try {
    data = JSON.parse(raw)
  } catch {
    term?.write(raw)
    return
  }
  if (data.type === 'ready') {
    status.value = 'connected'
    message.value = ''
    term?.write(`\x1b[36m${data.cluster} / ${data.node} · ${data.shell}\x1b[0m\r\n`)
    sendResize()
  } else if (data.type === 'output') {
    term?.write(data.data || '')
  } else if (data.type === 'exit') {
    status.value = 'closed'
    message.value = data.message || '远程 shell 已退出'
    writeLine(`\r\n\x1b[33m● ${message.value}\x1b[0m`, true)
  } else if (data.type === 'error') {
    status.value = 'error'
    message.value = data.message || '终端错误'
    writeLine(`\r\n\x1b[31m● ${message.value}\x1b[0m`, true)
  } else if (data.type === 'timeout') {
    status.value = 'closed'
    message.value = data.message || '终端会话超时'
    writeLine(`\r\n\x1b[33m● ${message.value}\x1b[0m`, true)
  }
}

function sendResize() {
  if (socket && socket.readyState === WebSocket.OPEN && term) {
    socket.send(JSON.stringify({ type: 'resize', cols: term.cols, rows: term.rows }))
  }
}

function writeLine(text: string, clear = false) {
  if (!term) return
  if (clear) term.clear()
  term.write(text)
}

function disconnect() {
  manualClose = true
  if (socket) {
    try {
      socket.close()
    } catch {
      // ignore
    }
    socket = null
  }
}

watch(
  () => props.active,
  (active) => {
    if (active) {
      nextTick(() => {
        fitTerminal()
        sendResize()
        term?.focus()
      })
    }
  }
)

onMounted(() => {
  initTerminal()
  connect()
})

onBeforeUnmount(() => {
  disconnect()
  resizeObserver?.disconnect()
  term?.dispose()
  term = null
})

defineExpose({ connect, disconnect, focus: () => term?.focus() })
</script>

<style scoped>
.xterm-mount {
  width: 100%;
  height: 100%;
}

.terminal-overlay {
  position: absolute;
  inset: 0;
  background: rgba(7, 13, 24, 0.78);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 5;
}

.overlay-card {
  background: #111c2e;
  border: 1px solid #24344f;
  border-radius: 12px;
  padding: 20px 24px;
  max-width: 420px;
  text-align: center;
  color: #cbd5e1;
  box-shadow: 0 20px 60px rgba(0, 0, 0, 0.45);
}

.overlay-message {
  margin: 12px 0 14px;
  font-size: 13px;
  line-height: 1.6;
  color: #94a3b8;
}
</style>
