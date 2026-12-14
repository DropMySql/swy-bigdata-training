<template>
  <div class="page">
    <div v-if="!embedded" class="page-head">
      <div>
        <h2>容器管理</h2>
        <p>实训环境和可视化容器统一管理。新建时只需填写环境名称并勾选管理员预设的环境配置，CPU/内存/磁盘/端口等参数全部自动带入。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="loadAll">刷新</el-button>
        <el-button type="primary" :icon="Plus" @click="openEnvironmentCreate">新建实训环境</el-button>
      </div>
    </div>

    <div v-if="embedded" class="toolbar" style="margin-bottom: 12px">
      <span class="muted">平台创建的 Docker 容器</span>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="loadAll">刷新</el-button>
      <el-button type="primary" :icon="Plus" @click="openEnvironmentCreate">新建实训环境</el-button>
    </div>

    <div class="card card-pad section-gap" style="margin-bottom: 16px">
      <div class="toolbar" style="margin-bottom: 10px">
        <div>
          <h3 class="card-title">个人实验环境</h3>
          <span class="muted" style="font-size: 12px">每个环境由勾选的镜像组成，资源和角色由管理员预设</span>
        </div>
        <span class="spacer"></span>
        <el-tag effect="plain">共 {{ environmentTotal }} 个环境</el-tag>
      </div>
      <el-table :data="environments" v-loading="environmentLoading" empty-text="暂无实训环境">
        <el-table-column label="环境名称" min-width="180">
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.clusterName }}</div>
            <div class="mono muted" style="font-size: 11px">{{ row.clusterCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="环境配置" min-width="240">
          <template #default="{ row }">
            <el-tag v-for="alias in row.imageAliases || []" :key="alias" size="small" type="primary" effect="plain" style="margin: 2px 6px 2px 0">{{ alias }}</el-tag>
            <span v-if="!row.imageAliases || row.imageAliases.length === 0" class="muted">{{ row.nodeCount }} 个节点</span>
          </template>
        </el-table-column>
        <el-table-column label="CPU" width="90">
          <template #default="{ row }">{{ row.cpuLimit ?? '-' }} 核</template>
        </el-table-column>
        <el-table-column label="内存" width="110">
          <template #default="{ row }">{{ formatMemory(row.memoryLimitMb) }}</template>
        </el-table-column>
        <el-table-column label="磁盘" width="100">
          <template #default="{ row }">{{ row.diskTotalGb ?? '-' }} GB</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ clusterStatusLabels[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="router.push(`/clusters/${row.id}`)">进入</el-button>
            <el-button link type="danger" @click="removeEnvironment(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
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
        <el-table-column label="容器" min-width="210">
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.name }}</div>
            <div class="mono muted" style="font-size: 11px">{{ row.shortId }}</div>
          </template>
        </el-table-column>
        <el-table-column label="镜像" min-width="150" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.image }}</span></template>
        </el-table-column>
        <el-table-column label="归属" min-width="150">
          <template #default="{ row }">
            <el-tag v-if="row.clusterId" size="small" type="primary" effect="plain">集群 #{{ row.clusterId }}</el-tag>
            <el-tag v-if="row.nodeName" size="small" style="margin-left: 6px">{{ row.nodeName }}</el-tag>
            <el-tag v-if="row.serviceId" size="small" type="warning" effect="plain">可视化</el-tag>
            <span v-if="row.serviceName" class="muted" style="margin-left: 6px">{{ row.serviceName }}</span>
          </template>
        </el-table-column>
        <el-table-column label="可视化访问" width="140">
          <template #default="{ row }">
            <template v-if="row.serviceId">
              <a v-if="row.proxyUrl" :href="row.proxyUrl" target="_blank" rel="noopener">打开可视化</a>
              <a v-else-if="row.directUrl" :href="row.directUrl" target="_blank" rel="noopener">直连访问</a>
              <div class="muted" style="font-size: 12px">{{ row.serviceHealth || '健康状态未知' }}</div>
            </template>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="端口" width="100">
          <template #default="{ row }">
            <span v-if="row.ports && Object.keys(row.ports).length" class="mono" style="font-size: 12px">
              <span v-for="(host, port) in row.ports" :key="port">{{ port }} → {{ host || '随机' }}<br /></span>
            </span>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.running ? 'success' : 'info'">{{ row.state }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="280" fixed="right">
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

    <el-dialog v-model="envVisible" title="新建实训环境" width="720px" :close-on-click-modal="false">
      <el-form label-width="110px">
        <el-form-item label="环境名称" required>
          <el-input v-model="envForm.name" maxlength="64" placeholder="例如 hadoop-lab-01" />
        </el-form-item>
        <el-form-item label="环境配置" required>
          <el-select
            v-model="envForm.selected"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="请选择环境配置"
            style="width: 100%"
          >
            <el-option-group v-if="practiceOptions.length" label="平台搭建">
              <el-option
                v-for="image in practiceOptions"
                :key="image.id"
                :label="image.displayName || image.repository"
                :value="image.reference"
                :disabled="image.existsStatus !== 1"
              />
            </el-option-group>
            <el-option-group v-if="bigdataOptions.length" label="已部署好的集群">
              <el-option
                v-for="image in bigdataOptions"
                :key="image.id"
                :label="image.displayName || image.repository"
                :value="image.reference"
                :disabled="image.existsStatus !== 1"
              />
            </el-option-group>
            <el-option-group v-if="questionOptions.length" label="数据可视化">
              <el-option
                v-for="image in questionOptions"
                :key="image.id"
                :label="image.displayName || image.repository"
                :value="image.reference"
                :disabled="image.existsStatus !== 1"
              />
            </el-option-group>
          </el-select>
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="envForm.description" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-alert
          :type="selectedMixed ? 'warning' : 'info'"
          :closable="false"
          show-icon
          :title="selectionHint"
        />
      </el-form>
      <template #footer>
        <el-button @click="envVisible = false">取消</el-button>
        <el-button type="primary" :loading="envCreating" :disabled="!canCreateEnv" @click="createEnvironment">确定</el-button>
      </template>
    </el-dialog>

  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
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
import { createCluster, deleteCluster, pageClusters } from '@/api/clusters'
import type { ClusterVO, ContainerDetail, ContainerStats, ContainerVO, ImageVO } from '@/types'
import { clusterStatusLabels, formatBytes, formatMemory, statusTagType } from '@/utils/format'

defineProps<{ embedded?: boolean }>()
const router = useRouter()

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

const environments = ref<ClusterVO[]>([])
const environmentTotal = ref(0)
const environmentLoading = ref(false)
const envVisible = ref(false)
const envCreating = ref(false)
const envImages = ref<ImageVO[]>([])
const envForm = reactive({
  name: '',
  selected: [] as string[],
  description: ''
})

const practiceOptions = computed(() => envImages.value.filter((image) => image.purpose === 'PRACTICE'))
const bigdataOptions = computed(() => envImages.value.filter((image) => image.purpose === 'BIGDATA'))
const questionOptions = computed(() => envImages.value.filter((image) => image.purpose === 'QUESTION'))
const selectedEnvImages = computed(() => envImages.value.filter((image) => envForm.selected.includes(image.reference)))
const selectedQuestionOnly = computed(() => selectedEnvImages.value.length > 0
  && selectedEnvImages.value.every((image) => image.purpose === 'QUESTION'))
const selectedMixed = computed(() => selectedEnvImages.value.some((image) => image.purpose === 'QUESTION')
  && selectedEnvImages.value.some((image) => image.purpose !== 'QUESTION'))
const selectionHint = computed(() => {
  if (envForm.selected.length === 0) return '请选择环境配置'
  if (selectedMixed.value) return '可视化镜像不能与实训镜像混选'
  if (selectedQuestionOnly.value) return `将创建 ${selectedEnvImages.value.length} 个可视化容器，不关联实训集群`
  return `将创建 ${selectedEnvImages.value.length} 个节点的实训环境，资源使用管理员预设`
})
const canCreateEnv = computed(() => Boolean(envForm.name.trim() && envForm.selected.length > 0 && !selectedMixed.value))

async function loadEnvironments() {
  environmentLoading.value = true
  try {
    const result = await pageClusters({ page: 1, size: 100 })
    environments.value = result.records
    environmentTotal.value = result.total
  } finally {
    environmentLoading.value = false
  }
}

async function openEnvironmentCreate() {
  envImages.value = await listPresets()
  envForm.name = ''
  envForm.selected = []
  envForm.description = ''
  envVisible.value = true
}

async function createEnvironment() {
  if (!canCreateEnv.value) return
  envCreating.value = true
  try {
    const images = selectedEnvImages.value
    if (images.every((image) => image.purpose === 'QUESTION')) {
      for (let i = 0; i < images.length; i++) {
        const image = images[i]
        await createService({
          serviceName: images.length === 1 ? envForm.name.trim() : `${envForm.name.trim()}-${i + 1}`,
          imageName: image.repository,
          imageTag: image.tag,
          clusterIds: []
        })
      }
      ElMessage.success('可视化容器已创建')
      envVisible.value = false
      await Promise.all([loadEnvironments(), load()])
      return
    }
    const nodes = images.map((image, index) => ({
      nodeName: `node-${index + 1}`,
      imageName: image.repository,
      imageTag: image.tag
    }))
    await createCluster({
      clusterName: envForm.name.trim(),
      mode: 'PREINSTALLED',
      description: envForm.description,
      sshTrust: true,
      nodes
    })
    ElMessage.success('实训环境已创建')
    envVisible.value = false
    await Promise.all([loadEnvironments(), load()])
  } finally {
    envCreating.value = false
  }
}

async function removeEnvironment(row: ClusterVO) {
  await ElMessageBox.confirm(`确定删除实训环境“${row.clusterName}”吗？集群容器和网络会删除，命名数据卷保留。`, '删除环境', { type: 'warning' })
  await deleteCluster(row.id)
  ElMessage.success('实训环境已删除')
  await Promise.all([loadEnvironments(), load()])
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

async function loadAll() {
  await Promise.all([loadEnvironments(), load()])
}

onMounted(loadAll)
</script>
