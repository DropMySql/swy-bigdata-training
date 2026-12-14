<template>
  <div class="page" v-loading="loading">
    <div class="page-head">
      <div>
        <div style="display: flex; align-items: center; gap: 10px; flex-wrap: wrap">
          <el-button :icon="ArrowLeft" circle @click="router.push('/clusters')" />
          <h2 style="margin: 0">{{ cluster?.clusterName || '集群详情' }}</h2>
          <el-tag v-if="cluster" :type="statusTagType(cluster.status)" effect="dark">{{ clusterStatusLabels[cluster.status] || cluster.status }}</el-tag>
          <el-tag v-if="cluster" effect="plain" :type="cluster.mode === 'PRACTICE' ? 'success' : 'primary'">
            {{ modeLabels[cluster.mode] || cluster.mode }}
          </el-tag>
        </div>
        <p style="margin-left: 48px">{{ cluster?.description || '查看节点、网络、日志、资源与环境检查。' }}</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="canManage && cluster" type="success" :loading="acting" @click="act('start')">启动</el-button>
        <el-button v-if="canManage && cluster" type="warning" :loading="acting" @click="act('stop')">停止</el-button>
        <el-button v-if="canManage && cluster" :loading="acting" @click="act('restart')">重启</el-button>
        <el-button v-if="canManage && cluster" type="danger" :loading="acting" @click="remove">删除集群</el-button>
      </div>
    </div>

    <el-alert
      v-if="cluster?.errorMessage"
      :type="cluster.status === 'ERROR' ? 'error' : 'warning'"
      show-icon
      :closable="false"
      :title="cluster.status === 'ERROR' ? '集群异常' : '集群运行提示'"
      :description="cluster.errorMessage"
      style="margin-bottom: 16px"
    />
    <el-alert
      v-if="cluster && !cluster.dockerConnected"
      type="error"
      show-icon
      :closable="false"
      title="Docker 当前不可用"
      :description="cluster.dockerMessage"
      style="margin-bottom: 16px"
    />

    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label">节点</div>
        <div class="stat-value">{{ cluster?.runningNodeCount ?? 0 }}<span style="font-size: 15px; color: #64748b"> / {{ cluster?.nodeCount ?? 0 }}</span></div>
        <div class="stat-extra">运行中 / 全部</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">CPU 总额</div>
        <div class="stat-value">{{ cluster?.cpuLimit ?? 0 }}</div>
        <div class="stat-extra">核</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">内存总额</div>
        <div class="stat-value">{{ formatMemory(cluster?.memoryLimitMb) }}</div>
        <div class="stat-extra">Container 限额</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">SSH 互信</div>
        <div class="stat-value">{{ cluster?.sshTrust ? '已请求' : '未启用' }}</div>
        <div class="stat-extra">创建时自动尝试配置</div>
      </div>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <h3 class="card-title">集群信息</h3>
      <el-descriptions :column="3" border>
        <el-descriptions-item label="集群编码"><span class="mono">{{ cluster?.clusterCode }}</span></el-descriptions-item>
        <el-descriptions-item label="负责人">{{ cluster?.ownerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="创建时间">{{ formatDate(cluster?.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="Docker 网络"><span class="mono">{{ cluster?.networkName || '-' }}</span></el-descriptions-item>
        <el-descriptions-item label="网络 ID"><span class="mono" style="font-size: 12px">{{ cluster?.networkId || '-' }}</span></el-descriptions-item>
        <el-descriptions-item label="最近启动">{{ formatDate(cluster?.startTime) }}</el-descriptions-item>
      </el-descriptions>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <div class="toolbar">
        <h3 class="card-title" style="margin: 0">节点列表</h3>
        <span class="spacer"></span>
        <el-button :icon="FirstAidKit" @click="openEnvironment">环境检查</el-button>
      </div>
      <el-table :data="cluster?.nodes || []" empty-text="暂无节点">
        <el-table-column label="节点" width="130">
          <template #default="{ row }">
            <strong>{{ row.nodeName }}</strong>
            <div class="muted" style="font-size: 12px">{{ row.hostname }}</div>
          </template>
        </el-table-column>
        <el-table-column label="角色" width="90">
          <template #default="{ row }">{{ row.role || '-' }}</template>
        </el-table-column>
        <el-table-column label="镜像" width="140" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.imageName }}:{{ row.imageTag }}</span></template>
        </el-table-column>
        <el-table-column label="IP" width="140">
          <template #default="{ row }"><span class="mono">{{ row.ipAddress || '-' }}</span></template>
        </el-table-column>
        <el-table-column label="端口" width="90">
          <template #default="{ row }">
            <span v-if="row.ports?.length" class="mono">
              <span v-for="(p, i) in row.ports" :key="i">{{ p.containerPort }}→{{ p.hostPort || '随机' }}{{ i < row.ports.length - 1 ? ', ' : '' }}</span>
            </span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="CPU / 内存 / 磁盘" width="170">
          <template #default="{ row }">
            <div>{{ row.cpuLimit }} 核 / {{ formatMemory(row.memoryLimitMb) }} / {{ row.diskGb || 0 }} GB</div>
            <el-tag v-if="row.diskGb && row.diskQuotaApplied === 0" size="small" type="warning" effect="plain">磁盘配额未强制</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.liveStatus || row.status)">
              {{ nodeStatusLabels[row.liveStatus || row.status] || row.liveStatus || row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :disabled="(row.liveStatus || row.status) !== 'RUNNING'" @click="goTerminal(row)">终端</el-button>
            <el-button link type="primary" @click="openLogs(row)">日志</el-button>
            <el-button link type="primary" @click="openStats(row)">资源/网络</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <h3 class="card-title">关联可视化服务</h3>
      <el-table :data="cluster?.services || []" empty-text="暂无关联的可视化服务">
        <el-table-column prop="serviceName" label="服务" min-width="180" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ serviceStatusLabels[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="healthStatus" label="健康" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.healthStatus)">{{ healthLabels[row.healthStatus] || row.healthStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="内部端口" width="100">
          <template #default="{ row }">{{ row.internalPort }}</template>
        </el-table-column>
        <el-table-column label="访问" width="160">
          <template #default="{ row }">
            <el-button v-if="row.proxyUrl" link type="primary" @click="openUrl(row.proxyUrl)">反向代理</el-button>
            <el-button v-else-if="row.hostPort" link type="primary" @click="openUrl(`http://${locationHost}:${row.hostPort}/`)">直连端口</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push('/containers?tab=services')">管理</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="logsVisible" :title="`节点日志 · ${activeNode?.nodeName || ''}`" size="720px">
      <div class="toolbar">
        <el-tag effect="plain">最近 {{ logTail }} 行</el-tag>
        <span class="spacer"></span>
        <el-button :icon="Refresh" @click="loadLogs">刷新</el-button>
      </div>
      <pre class="log-view">{{ logs || '暂无日志' }}</pre>
    </el-drawer>

    <el-drawer v-model="statsVisible" :title="`节点资源 · ${activeNode?.nodeName || ''}`" size="480px">
      <template v-if="stats">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="容器">{{ stats.name }}</el-descriptions-item>
          <el-descriptions-item label="CPU">{{ stats.cpuPercent }}%</el-descriptions-item>
          <el-descriptions-item label="内存">{{ formatBytes(stats.memoryUsage) }} / {{ formatBytes(stats.memoryLimit) }}</el-descriptions-item>
          <el-descriptions-item label="进程数">{{ stats.pids }}</el-descriptions-item>
          <el-descriptions-item label="采样时间">{{ stats.readAt }}</el-descriptions-item>
        </el-descriptions>
        <h4 class="card-title section-gap">网络信息</h4>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="网络">{{ network?.networkName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="IP"><span class="mono">{{ network?.ipAddress || activeNode?.ipAddress || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="网关"><span class="mono">{{ network?.gateway || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="同集群节点">
            <span v-if="network?.peers?.length">{{ network.peers.map((p) => p.nodeName + '(' + (p.ipAddress || '-') + ')').join('、') }}</span>
            <span v-else class="muted">-</span>
          </el-descriptions-item>
        </el-descriptions>
        <div class="section-gap">
          <div class="muted" style="margin-bottom: 6px">CPU 使用率</div>
          <el-progress :percentage="Math.min(100, stats.cpuPercent)" :stroke-width="10" />
          <div class="muted" style="margin: 12px 0 6px">内存使用率</div>
          <el-progress :percentage="Math.min(100, stats.memoryPercent)" :stroke-width="10" color="#0ea5e9" />
        </div>
      </template>
      <el-button class="section-gap" :icon="Refresh" @click="loadStats">刷新</el-button>
    </el-drawer>

    <el-drawer v-model="networkVisible" :title="`节点网络 · ${activeNode?.nodeName || ''}`" size="520px">
      <template v-if="network">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="网络">{{ network.networkName }}</el-descriptions-item>
          <el-descriptions-item label="IP"><span class="mono">{{ network.ipAddress || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="网关"><span class="mono">{{ network.gateway || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="MAC"><span class="mono">{{ network.macAddress || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="别名">{{ network.aliases?.join(', ') || '-' }}</el-descriptions-item>
        </el-descriptions>
        <h4 class="card-title section-gap">同集群节点</h4>
        <el-table :data="network.peers" size="small">
          <el-table-column prop="nodeName" label="节点" />
          <el-table-column prop="ipAddress" label="IP" />
          <el-table-column prop="hostname" label="主机名" />
        </el-table>
      </template>
    </el-drawer>

    <el-drawer v-model="envVisible" title="环境检查" size="820px">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="以下结果来自在容器内实际执行 command -v 与 sshd 监听检查，不依赖镜像说明。"
        style="margin-bottom: 16px"
      />
      <div v-for="node in environment?.nodes || []" :key="node.nodeId" class="node-card" style="margin-bottom: 12px">
        <div class="node-card-head">
          <strong>{{ node.nodeName }}</strong>
          <el-tag size="small" :type="node.running ? 'success' : 'danger'">{{ node.running ? '运行中' : '未运行' }}</el-tag>
          <span class="muted" style="font-size: 12px">{{ node.os || '' }}</span>
        </div>
        <el-alert v-if="node.error" type="warning" :closable="false" :title="node.error" style="margin-bottom: 10px" />
        <div class="page-actions" style="gap: 8px">
          <el-tag
            v-for="(path, tool) in node.tools"
            :key="tool"
            size="small"
            :type="toolValueOk(String(tool), String(path)) ? 'success' : 'info'"
            effect="plain"
          >
            {{ tool }}: {{ toolValueLabel(String(tool), String(path)) }}
          </el-tag>
        </div>
      </div>
      <el-empty v-if="!environment" description="点击“环境检查”获取真实结果" />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowLeft, FirstAidKit, Refresh } from '@element-plus/icons-vue'
import {
  deleteCluster,
  getCluster,
  getClusterEnvironment,
  getNodeLogs,
  getNodeNetwork,
  getNodeStats,
  restartCluster,
  startCluster,
  stopCluster
} from '@/api/clusters'
import { useAuthStore } from '@/stores/auth'
import type {
  ClusterDetail,
  ClusterEnvironment,
  ClusterNode,
  ContainerStats,
  NetworkInfo
} from '@/types'
import {
  clusterStatusLabels,
  formatBytes,
  formatDate,
  formatMemory,
  healthLabels,
  modeLabels,
  nodeStatusLabels,
  serviceStatusLabels,
  statusTagType
} from '@/utils/format'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const id = String(route.params.id)
const loading = ref(false)
const acting = ref(false)
const cluster = ref<ClusterDetail | null>(null)
const locationHost = window.location.hostname

const logsVisible = ref(false)
const logs = ref('')
const logTail = ref(300)
const statsVisible = ref(false)
const stats = ref<ContainerStats | null>(null)
const networkVisible = ref(false)
const network = ref<NetworkInfo | null>(null)
const envVisible = ref(false)
const environment = ref<ClusterEnvironment | null>(null)
const activeNode = ref<ClusterNode | null>(null)

const canManage = computed(() => {
  if (!cluster.value) return false
  return auth.hasRole('ADMIN') || (auth.hasRole('TEACHER') && cluster.value.ownerId === auth.user?.id)
})

async function load() {
  loading.value = true
  try {
    cluster.value = await getCluster(id)
  } finally {
    loading.value = false
  }
}

async function act(type: 'start' | 'stop' | 'restart') {
  if (!cluster.value) return
  const label = type === 'start' ? '启动' : type === 'stop' ? '停止' : '重启'
  await ElMessageBox.confirm(`确定${label}集群“${cluster.value.clusterName}”吗？`, `${label}集群`, { type: 'warning' })
  acting.value = true
  try {
    if (type === 'start') cluster.value = await startCluster(id)
    if (type === 'stop') cluster.value = await stopCluster(id)
    if (type === 'restart') cluster.value = await restartCluster(id)
    ElMessage.success(`集群已${label}`)
  } finally {
    acting.value = false
  }
}

async function remove() {
  if (!cluster.value) return
  await ElMessageBox.confirm(
    `确定删除集群“${cluster.value.clusterName}”吗？只会删除该集群创建的容器与专属网络，命名数据卷会保留。`,
    '删除实训集群',
    { type: 'error', confirmButtonText: '确认删除' }
  )
  await ElMessageBox.confirm('删除后不可恢复，确认继续？', '再次确认', {
    type: 'error',
    confirmButtonText: '我确认删除'
  })
  acting.value = true
  try {
    await deleteCluster(id)
    ElMessage.success('集群已删除')
    router.push('/clusters')
  } finally {
    acting.value = false
  }
}

function goTerminal(node: ClusterNode) {
  router.push({ path: '/terminal', query: { nodeId: String(node.id), clusterId: String(id) } })
}

function openLogs(node: ClusterNode) {
  activeNode.value = node
  logsVisible.value = true
  loadLogs()
}

async function loadLogs() {
  if (!activeNode.value) return
  logs.value = await getNodeLogs(id, activeNode.value.id, logTail.value)
}

function openStats(node: ClusterNode) {
  activeNode.value = node
  statsVisible.value = true
  loadStats()
  getNodeNetwork(id, node.id).then((result) => {
    network.value = result
  })
}

async function loadStats() {
  if (!activeNode.value) return
  stats.value = await getNodeStats(id, activeNode.value.id)
}

function openNetwork(node: ClusterNode) {
  activeNode.value = node
  networkVisible.value = true
  getNodeNetwork(id, node.id).then((result) => {
    network.value = result
  })
}

async function openEnvironment() {
  envVisible.value = true
  environment.value = await getClusterEnvironment(id)
}

function openUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer')
}

function toolValueOk(tool: string, value: string) {
  if (tool === 'sshd:listen') return value === 'yes'
  return Boolean(value)
}

function toolValueLabel(tool: string, value: string) {
  if (tool === 'sshd:listen') return value === 'yes' ? '监听 22' : '未监听'
  return value || '未安装'
}

onMounted(load)
</script>
