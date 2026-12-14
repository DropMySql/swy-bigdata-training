<template>
  <div class="page">
    <div v-if="!embedded" class="page-head">
      <div>
        <h2>容器管理</h2>
        <p>统一查看集群节点容器和可视化容器。可视化容器直接选择镜像创建，CPU/内存/端口/健康检查等参数由管理员在镜像配置中预设。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openVisualCreate">创建可视化容器</el-button>
      </div>
    </div>

    <div v-if="embedded" class="toolbar" style="margin-bottom: 12px">
      <span class="muted">平台创建的 Docker 容器</span>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
      <el-button type="primary" :icon="Plus" @click="openVisualCreate">创建可视化容器</el-button>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索容器名、镜像、节点名" clearable style="width: 300px" @keyup.enter="search" @clear="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="state" placeholder="全部状态" clearable style="width: 140px" @change="search">
          <el-option label="运行中" value="running" />
          <el-option label="已停止" value="exited" />
          <el-option label="已创建" value="created" />
        </el-select>
        <el-button :icon="Search" @click="search">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">共 {{ total }} 个平台容器</el-tag>
      </div>

      <el-table :data="containers" v-loading="loading" empty-text="暂无平台容器">
        <el-table-column label="容器" min-width="230">
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.name }}</div>
            <div class="mono muted" style="font-size: 11px">{{ row.shortId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="镜像" min-width="190" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.image }}</span></template>
        </el-table-column>
        <el-table-column label="归属" min-width="180">
          <template #default="{ row }">
            <el-tag v-if="row.clusterId" size="small" type="primary" effect="plain">集群 #{{ row.clusterId }}</el-tag>
            <el-tag v-if="row.nodeName" size="small" style="margin-left: 6px">{{ row.nodeName }}</el-tag>
            <el-tag v-if="row.serviceId" size="small" type="warning" effect="plain">可视化</el-tag>
            <span v-if="row.serviceName" class="muted" style="margin-left: 6px">{{ row.serviceName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="可视化访问" width="170">
          <template #default="{ row }">
            <template v-if="row.serviceId">
              <a v-if="row.proxyUrl" :href="row.proxyUrl" target="_blank" rel="noopener">打开可视化</a>
              <a v-else-if="row.directUrl" :href="row.directUrl" target="_blank" rel="noopener">直连访问</a>
              <div class="muted" style="font-size: 12px">{{ row.serviceHealth || '健康状态未知' }}</div>
            </template>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="端口" min-width="150">
          <template #default="{ row }">
            <span v-if="row.ports && Object.keys(row.ports).length" class="mono" style="font-size: 12px">
              <span v-for="(host, port) in row.ports" :key="port">{{ port }} → {{ host || '随机' }}<br /></span>
            </span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.running ? 'success' : 'info'">{{ row.state }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="150">
          <template #default="{ row }">{{ formatDate(row.created) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button link type="primary" @click="openLogs(row)">日志</el-button>
            <el-button link type="primary" @click="openStats(row)">资源</el-button>
            <el-button v-if="row.running" link type="warning" @click="action(row, 'stop')">停止</el-button>
            <el-button v-else link type="success" @click="action(row, 'start')">启动</el-button>
            <el-button link type="primary" @click="action(row, 'restart')">重启</el-button>
            <el-tooltip :disabled="!row.clusterId" content="请通过集群管理删除集群节点容器">
              <span>
                <el-button link type="danger" :disabled="Boolean(row.clusterId)" @click="remove(row)">删除</el-button>
              </span>
            </el-tooltip>
          </template>
        </el-table-column>
      </el-table>

      <div style="display: flex; justify-content: flex-end; margin-top: 14px">
        <el-pagination
          v-model:current-page="page"
          v-model:page-size="size"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="search"
        />
      </div>
    </div>

    <el-drawer v-model="detailVisible" :title="`容器详情 · ${detail?.name || ''}`" size="620px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="容器 ID"><span class="mono" style="font-size: 12px">{{ detail.id }}</span></el-descriptions-item>
          <el-descriptions-item label="镜像"><span class="mono">{{ detail.image }}</span></el-descriptions-item>
          <el-descriptions-item label="状态">{{ detail.state }} / {{ detail.status }}</el-descriptions-item>
          <el-descriptions-item label="启动时间">{{ detail.startedAt || '-' }}</el-descriptions-item>
          <el-descriptions-item label="退出码">{{ detail.exitCode ?? '-' }}</el-descriptions-item>
          <el-descriptions-item label="Hostname">{{ detail.hostname || '-' }}</el-descriptions-item>
          <el-descriptions-item label="网络模式">{{ detail.networkMode || '-' }}</el-descriptions-item>
          <el-descriptions-item label="IP">
            <span v-for="(ip, net) in detail.ipAddresses" :key="net" class="mono">{{ net }}: {{ ip }}<br /></span>
          </el-descriptions-item>
          <el-descriptions-item label="内存限制">{{ formatBytes(detail.memoryLimit) }}</el-descriptions-item>
          <el-descriptions-item label="命令"><span class="mono">{{ (detail.command || []).join(' ') || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="挂载">
            <span v-if="detail.mounts?.length">
              <span v-for="(mount, index) in detail.mounts" :key="index" class="mono" style="font-size: 12px">
                {{ mount.source }} → {{ mount.destination }}（{{ mount.mode || 'rw' }}）<br />
              </span>
            </span>
            <span v-else class="muted">-</span>
          </el-descriptions-item>
        </el-descriptions>
        <h4 class="card-title section-gap">环境变量</h4>
        <pre class="log-view" style="max-height: 240px">{{ (detail.env || []).join('\n') || '-' }}</pre>
      </template>
    </el-drawer>

    <el-drawer v-model="logsVisible" :title="`容器日志 · ${active?.name || ''}`" size="720px">
      <div class="toolbar">
        <el-tag effect="plain">最近 {{ logTail }} 行</el-tag>
        <span class="spacer"></span>
        <el-button :icon="Refresh" @click="loadLogs">刷新</el-button>
      </div>
      <pre class="log-view">{{ logs || '暂无日志' }}</pre>
    </el-drawer>

    <el-drawer v-model="statsVisible" :title="`容器资源 · ${active?.name || ''}`" size="460px">
      <template v-if="stats">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="CPU">{{ stats.cpuPercent }}%</el-descriptions-item>
          <el-descriptions-item label="内存">{{ formatBytes(stats.memoryUsage) }} / {{ formatBytes(stats.memoryLimit) }}</el-descriptions-item>
          <el-descriptions-item label="进程数">{{ stats.pids }}</el-descriptions-item>
          <el-descriptions-item label="采样时间">{{ stats.readAt }}</el-descriptions-item>
        </el-descriptions>
        <div class="section-gap">
          <el-progress :percentage="Math.min(100, stats.cpuPercent)" :stroke-width="10" />
          <div class="muted" style="margin: 12px 0 6px">内存使用率</div>
          <el-progress :percentage="Math.min(100, stats.memoryPercent)" :stroke-width="10" color="#0ea5e9" />
        </div>
      </template>
      <el-button class="section-gap" :icon="Refresh" @click="loadStats">刷新</el-button>
    </el-drawer>

    <el-dialog v-model="visualVisible" title="创建可视化容器" width="620px" :close-on-click-modal="false">
      <el-form label-width="110px">
        <el-form-item label="可视化镜像" required>
          <el-select v-model="visualForm.imageId" placeholder="选择管理员预设的可视化镜像" style="width: 100%" @change="onVisualImageChange">
            <el-option
              v-for="image in visualImages"
              :key="image.id"
              :label="`${image.displayName || image.repository} · ${image.reference}`"
              :value="image.id"
              :disabled="image.existsStatus !== 1"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="容器名称" required>
          <el-input v-model="visualForm.serviceName" maxlength="64" placeholder="例如 question-demo" />
        </el-form-item>
        <el-form-item label="宿主机端口">
          <el-input-number v-model="visualForm.hostPort" :min="1" :max="65535" controls-position="right" style="width: 100%" placeholder="留空自动分配" />
        </el-form-item>
        <el-form-item v-if="selectedVisualImage" label="预设参数">
          <div class="muted">
            内部端口：{{ selectedVisualImage.serviceInternalPort || '未配置' }}，
            健康检查路径：{{ selectedVisualImage.serviceHealthPath || '未配置' }}
          </div>
        </el-form-item>
      </el-form>
      <el-alert
        v-if="selectedVisualImage && (!selectedVisualImage.serviceInternalPort || !selectedVisualImage.serviceHealthPath)"
        type="warning"
        :closable="false"
        show-icon
        title="该镜像缺少内部端口或健康检查路径，请管理员先在镜像配置中预设。"
        style="margin-bottom: 12px"
      />
      <el-alert
        v-else
        type="info"
        :closable="false"
        show-icon
        title="创建后直接出现在容器列表中，可打开访问地址；不需要单独关联实训集群。"
      />
      <template #footer>
        <el-button @click="visualVisible = false">取消</el-button>
        <el-button type="primary" :loading="creatingVisual" :disabled="!canCreateVisual" @click="createVisual">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  deleteContainer,
  getContainer,
  getContainerLogs,
  getContainerStats,
  pageContainers,
  restartContainer,
  startContainer,
  stopContainer
} from '@/api/containers'
import { listPresets } from '@/api/images'
import { createService } from '@/api/services'
import type { ContainerDetail, ContainerStats, ContainerVO, Id, ImageVO } from '@/types'
import { formatBytes, formatDate } from '@/utils/format'

defineProps<{ embedded?: boolean }>()

const loading = ref(false)
const containers = ref<ContainerVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const state = ref('')

const detailVisible = ref(false)
const detail = ref<ContainerDetail | null>(null)
const active = ref<ContainerVO | null>(null)
const logsVisible = ref(false)
const logs = ref('')
const logTail = ref(300)
const statsVisible = ref(false)
const stats = ref<ContainerStats | null>(null)

const visualVisible = ref(false)
const creatingVisual = ref(false)
const visualImages = ref<ImageVO[]>([])
const visualForm = reactive({
  imageId: '' as Id,
  serviceName: '',
  hostPort: undefined as number | undefined
})

const selectedVisualImage = computed(() => visualImages.value.find((image) => image.id === visualForm.imageId))
const canCreateVisual = computed(() => Boolean(selectedVisualImage.value
  && selectedVisualImage.value.serviceInternalPort
  && selectedVisualImage.value.serviceHealthPath
  && visualForm.serviceName.trim()))

function onVisualImageChange() {
  const image = selectedVisualImage.value
  if (image && !visualForm.serviceName.trim()) {
    visualForm.serviceName = image.displayName || image.repository
  }
}

async function openVisualCreate() {
  visualImages.value = await listPresets('QUESTION')
  if (visualImages.value.length === 0) {
    ElMessage.warning('暂无可视化镜像，请联系管理员配置')
    return
  }
  visualForm.imageId = ''
  visualForm.serviceName = ''
  visualForm.hostPort = undefined
  visualVisible.value = true
}

async function createVisual() {
  const image = selectedVisualImage.value
  if (!image || !canCreateVisual.value) return
  creatingVisual.value = true
  try {
    await createService({
      serviceName: visualForm.serviceName.trim(),
      imageName: image.repository,
      imageTag: image.tag,
      hostPort: visualForm.hostPort,
      clusterIds: []
    })
    ElMessage.success('可视化容器已创建')
    visualVisible.value = false
    await load()
  } finally {
    creatingVisual.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const result = await pageContainers({
      page: page.value,
      size: size.value,
      keyword: keyword.value || undefined,
      state: state.value || undefined
    })
    containers.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

async function openDetail(row: ContainerVO) {
  detail.value = await getContainer(row.id)
  detailVisible.value = true
}

function openLogs(row: ContainerVO) {
  active.value = row
  logsVisible.value = true
  loadLogs()
}

async function loadLogs() {
  if (!active.value) return
  logs.value = await getContainerLogs(active.value.id, logTail.value)
}

function openStats(row: ContainerVO) {
  active.value = row
  statsVisible.value = true
  loadStats()
}

async function loadStats() {
  if (!active.value) return
  stats.value = await getContainerStats(active.value.id)
}

async function action(row: ContainerVO, type: 'start' | 'stop' | 'restart') {
  const label = type === 'start' ? '启动' : type === 'stop' ? '停止' : '重启'
  await ElMessageBox.confirm(`确定${label}容器“${row.name}”吗？`, `${label}容器`, { type: 'warning' })
  if (type === 'start') await startContainer(row.id)
  if (type === 'stop') await stopContainer(row.id)
  if (type === 'restart') await restartContainer(row.id)
  ElMessage.success(`容器已${label}`)
  await load()
}

async function remove(row: ContainerVO) {
  await ElMessageBox.confirm(`确定删除容器“${row.name}”吗？该操作不可恢复。`, '删除容器', { type: 'error' })
  await deleteContainer(row.id)
  ElMessage.success('容器已删除')
  await load()
}

onMounted(load)
</script>
