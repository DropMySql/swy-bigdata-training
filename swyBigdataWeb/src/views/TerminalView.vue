<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>在线终端</h2>
        <p>通过 WebSocket + Docker Exec 进入授权节点。终端票据一次性有效，会话受空闲超时与最大并发限制。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="loadNodes">刷新节点</el-button>
      </div>
    </div>

    <div class="terminal-shell">
      <div class="terminal-side">
        <div class="terminal-side-head">
          可访问节点
          <span class="muted" style="font-size: 12px; font-weight: 400">（{{ nodes.length }}）</span>
        </div>
        <div class="terminal-node-list">
          <div v-for="group in groups" :key="group.clusterId" class="terminal-cluster">
            <div class="terminal-cluster-name">
              <span>{{ group.clusterName }}</span>
              <span class="mono">{{ group.clusterMode }}</span>
            </div>
            <div
              v-for="node in group.nodes"
              :key="node.nodeId"
              class="terminal-node"
              :class="{ disabled: !node.terminalAllowed }"
              @click="openNode(node)"
            >
              <span class="dot" :class="node.terminalAllowed ? 'ok' : 'bad'"></span>
              <span style="flex: 1">{{ node.nodeName }}</span>
              <el-tag v-if="node.role" size="small" effect="plain">{{ node.role }}</el-tag>
              <el-icon><Monitor /></el-icon>
            </div>
          </div>
          <el-empty v-if="nodes.length === 0" description="暂无可用节点。请联系教师分配实训任务并启动集群。" :image-size="80" />
        </div>
      </div>

      <div class="terminal-main">
        <div class="terminal-tabs" v-if="tabs.length > 0">
          <el-tabs v-model="activeKey" type="card" @tab-remove="closeTab">
            <el-tab-pane v-for="tab in tabs" :key="tab.key" :name="tab.key" :closable="true">
              <template #label>
                <span style="display: inline-flex; align-items: center; gap: 6px">
                  <span class="dot" :class="tab.node.terminalAllowed ? 'ok' : 'bad'"></span>
                  {{ tab.node.nodeName }}
                  <small style="opacity: 0.55">{{ tab.node.clusterName }}</small>
                </span>
              </template>
            </el-tab-pane>
          </el-tabs>
        </div>
        <div class="terminal-pane-wrap" v-if="tabs.length > 0">
          <div v-for="tab in tabs" :key="tab.key" v-show="tab.key === activeKey" style="position: absolute; inset: 0">
            <XtermPane :node="tab.node" :active="tab.key === activeKey" />
          </div>
        </div>
        <div class="terminal-placeholder" v-else>
          <el-icon style="font-size: 42px"><Monitor /></el-icon>
          <div>从左侧选择一个节点，打开浏览器终端</div>
          <div style="font-size: 12px; color: #475569">支持多标签、窗口自适应与断线重连</div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Monitor, Refresh } from '@element-plus/icons-vue'
import XtermPane from '@/components/XtermPane.vue'
import { getTerminalNodes } from '@/api/terminal'
import type { Id, TerminalNode } from '@/types'

const route = useRoute()
const nodes = ref<TerminalNode[]>([])
const tabs = ref<Array<{ key: string; node: TerminalNode }>>([])
const activeKey = ref('')

const groups = computed(() => {
  const map = new Map<string, { clusterId: Id; clusterName: string; clusterMode: string; nodes: TerminalNode[] }>()
  for (const node of nodes.value) {
    if (!map.has(node.clusterId)) {
      map.set(node.clusterId, {
        clusterId: node.clusterId,
        clusterName: node.clusterName,
        clusterMode: node.clusterMode,
        nodes: []
      })
    }
    map.get(node.clusterId)!.nodes.push(node)
  }
  return Array.from(map.values())
})

async function loadNodes() {
  nodes.value = await getTerminalNodes()
  const nodeId = route.query.nodeId ? String(route.query.nodeId) : ''
  const clusterId = route.query.clusterId ? String(route.query.clusterId) : ''
  if (nodeId) {
    const target = nodes.value.find((node) => node.nodeId === nodeId)
    if (target) openNode(target)
    return
  }
  if (clusterId) {
    const target = nodes.value.find((node) => node.clusterId === clusterId && node.terminalAllowed)
    if (target) openNode(target)
  }
}

function openNode(node: TerminalNode) {
  if (!node.terminalAllowed) {
    ElMessage.warning('该节点容器未运行，请先在集群管理中启动集群')
    return
  }
  const key = `node-${node.nodeId}`
  if (!tabs.value.some((tab) => tab.key === key)) {
    tabs.value.push({ key, node })
  }
  activeKey.value = key
}

function closeTab(key: string) {
  const index = tabs.value.findIndex((tab) => tab.key === key)
  if (index < 0) return
  tabs.value.splice(index, 1)
  if (activeKey.value === key) {
    activeKey.value = tabs.value.length ? tabs.value[Math.max(0, index - 1)].key : ''
  }
}

onMounted(loadNodes)

watch(
  () => route.query,
  () => {
    if (nodes.value.length > 0) {
      loadNodes()
    }
  }
)
</script>
