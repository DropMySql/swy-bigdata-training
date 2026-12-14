<template>
  <div class="page">
    <div v-if="!embedded" class="page-head">
      <div>
        <h2>可视化中心</h2>
        <p>独立部署 question 可视化容器，端口、健康检查路径与访问前缀均按实际镜像配置，通过 Nginx 反向代理访问。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="canManage" type="primary" :icon="Plus" @click="openCreate">创建可视化服务</el-button>
      </div>
    </div>

    <div v-if="embedded" class="toolbar" style="margin-bottom: 12px">
      <span class="muted">question 可视化服务统一部署与反向代理</span>
      <span class="spacer"></span>
      <el-button :icon="Refresh" @click="load">刷新</el-button>
      <el-button v-if="canManage" type="primary" :icon="Plus" @click="openCreate">创建可视化服务</el-button>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索服务名称、镜像" clearable style="width: 300px" @keyup.enter="search" @clear="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 140px" @change="search">
          <el-option v-for="(label, key) in serviceStatusLabels" :key="key" :label="label" :value="key" />
        </el-select>
        <el-button :icon="Search" @click="search">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">共 {{ total }} 个服务</el-tag>
      </div>

      <el-table :data="services" v-loading="loading" empty-text="暂无可视化服务">
        <el-table-column label="服务" min-width="190">
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.serviceName }}</div>
            <div class="mono muted" style="font-size: 12px">{{ row.imageName }}:{{ row.imageTag }}</div>
          </template>
        </el-table-column>
        <el-table-column label="关联集群" min-width="170">
          <template #default="{ row }">
            <el-tag v-for="name in row.clusterNames || []" :key="name" size="small" effect="plain" style="margin-right: 4px">{{ name }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="端口" width="130">
          <template #default="{ row }">
            <span class="mono">{{ row.internalPort }}<span class="muted"> / {{ row.hostPort || '未发布' }}</span></span>
            <div class="muted" style="font-size: 11px">内部 / 宿主机</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ serviceStatusLabels[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="健康" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.healthStatus)">{{ healthLabels[row.healthStatus] || row.healthStatus }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="代理" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.proxyEnabled ? 'success' : 'info'">{{ row.proxyEnabled ? '已启用' : '未启用' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="访问" width="180">
          <template #default="{ row }">
            <el-button v-if="row.proxyUrl" link type="primary" @click="openUrl(row.proxyUrl)">反向代理</el-button>
            <el-button v-else-if="row.directUrl" link type="primary" @click="openUrl(row.directUrl)">直连端口</el-button>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="340" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canManage" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canManage && row.status === 'RUNNING'" link type="warning" @click="action(row, 'stop')">停止</el-button>
            <el-button v-if="canManage && row.status !== 'RUNNING'" link type="success" @click="action(row, 'start')">启动</el-button>
            <el-button v-if="canManage" link type="primary" @click="action(row, 'restart')">重启</el-button>
            <el-button link type="primary" @click="health(row)">健康检查</el-button>
            <el-button link type="primary" @click="openLogs(row)">日志</el-button>
            <el-button v-if="canManage" link type="danger" @click="remove(row)">删除</el-button>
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

    <el-dialog v-model="formVisible" :title="editingId ? '编辑可视化服务' : '创建可视化服务'" width="760px" :close-on-click-modal="false">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="question 内部端口、健康检查路径和启动命令必须按实际镜像填写；保存修改会重建容器，命名数据卷会保留。"
        style="margin-bottom: 16px"
      />
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <div class="form-grid">
          <el-form-item label="服务名称" prop="serviceName">
            <el-input v-model="form.serviceName" maxlength="64" />
          </el-form-item>
          <el-form-item label="question 镜像" prop="imageName">
            <el-select v-model="form.imageName" style="width: 100%" placeholder="选择已配置的 question 镜像">
              <el-option v-for="image in questionPresets" :key="image.id" :label="`${image.displayName || image.repository}（${image.reference}）`" :value="image.repository" />
            </el-select>
          </el-form-item>
          <el-form-item label="内部端口" prop="internalPort">
            <el-input-number v-model="form.internalPort" :min="1" :max="65535" controls-position="right" style="width: 100%" />
          </el-form-item>
          <el-form-item label="宿主机端口">
            <el-input-number v-model="form.hostPort" :min="0" :max="65535" controls-position="right" style="width: 100%" placeholder="留空由 Docker 分配" />
          </el-form-item>
          <el-form-item label="健康检查路径" prop="healthPath">
            <el-input v-model="form.healthPath" placeholder="例如 /health，必须按镜像实际接口填写" />
          </el-form-item>
          <el-form-item label="访问前缀">
            <el-input v-model="form.accessPath" placeholder="留空自动为 visual/{id}" />
          </el-form-item>
        </div>
        <el-form-item label="关联集群" prop="clusterIds">
          <el-select v-model="form.clusterIds" multiple filterable style="width: 100%" placeholder="可关联多个实训集群">
            <el-option v-for="cluster in clusters" :key="cluster.id" :label="`${cluster.clusterName}（${modeLabels[cluster.mode] || cluster.mode}）`" :value="cluster.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="启动命令">
          <el-input v-model="form.startupCommand" placeholder="留空使用镜像配置或镜像默认 Cmd" />
        </el-form-item>

        <el-collapse>
          <el-collapse-item title="环境变量与数据卷（可选）" name="advanced">
            <div class="adv-box">
              <div class="toolbar" style="margin-bottom: 8px">
                <strong style="font-size: 13px">环境变量</strong>
                <span class="spacer"></span>
                <el-button size="small" :icon="Plus" @click="form.envList.push({ key: '', value: '' })">添加变量</el-button>
              </div>
              <div v-for="(env, index) in form.envList" :key="`se-${index}`" class="inline-row">
                <el-input v-model="env.key" placeholder="KEY" class="grow" />
                <span class="muted">=</span>
                <el-input v-model="env.value" placeholder="VALUE" class="grow" />
                <el-button link type="danger" @click="form.envList.splice(index, 1)">删除</el-button>
              </div>
              <div class="toolbar" style="margin: 14px 0 8px">
                <strong style="font-size: 13px">数据卷</strong>
                <span class="spacer"></span>
                <el-button size="small" :icon="Plus" @click="form.volumes.push({ volumeName: '', containerPath: '', readOnly: false })">添加数据卷</el-button>
              </div>
              <div v-for="(volume, index) in form.volumes" :key="`sv-${index}`" class="inline-row">
                <el-input v-model="volume.volumeName" placeholder="卷名" style="width: 160px" />
                <el-input v-model="volume.containerPath" placeholder="容器内路径 /data" class="grow" />
                <el-checkbox v-model="volume.readOnly">只读</el-checkbox>
                <el-button link type="danger" @click="form.volumes.splice(index, 1)">删除</el-button>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存并部署</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="`服务详情 · ${detail?.serviceName || ''}`" size="640px">
      <template v-if="detail">
        <el-alert
          v-if="detail.errorMessage"
          type="warning"
          :closable="false"
          :title="detail.errorMessage"
          style="margin-bottom: 16px"
        />
        <el-descriptions :column="1" border>
          <el-descriptions-item label="状态">{{ serviceStatusLabels[detail.status] || detail.status }} / {{ detail.liveStatus }}</el-descriptions-item>
          <el-descriptions-item label="健康">{{ healthLabels[detail.healthStatus] || detail.healthStatus }}</el-descriptions-item>
          <el-descriptions-item label="镜像"><span class="mono">{{ detail.imageName }}:{{ detail.imageTag }}</span></el-descriptions-item>
          <el-descriptions-item label="容器"><span class="mono">{{ detail.containerName }}</span></el-descriptions-item>
          <el-descriptions-item label="内部端口">{{ detail.internalPort }}</el-descriptions-item>
          <el-descriptions-item label="宿主机端口">{{ detail.hostPort || '未发布' }}</el-descriptions-item>
          <el-descriptions-item label="健康检查路径"><span class="mono">{{ detail.healthPath }}</span></el-descriptions-item>
          <el-descriptions-item label="访问前缀"><span class="mono">/{{ detail.accessPath }}/</span></el-descriptions-item>
          <el-descriptions-item label="关联集群">{{ detail.clusterNames?.join('、') || '-' }}</el-descriptions-item>
          <el-descriptions-item label="最后检查">{{ formatDate(detail.lastHealthCheck) }}</el-descriptions-item>
        </el-descriptions>
        <div class="page-actions section-gap">
          <el-button v-if="detail.proxyUrl" type="primary" :icon="Link" @click="openUrl(detail.proxyUrl)">打开反向代理</el-button>
          <el-button v-if="detail.directUrl" :icon="Link" @click="openUrl(detail.directUrl)">打开直连地址</el-button>
          <el-button :icon="Refresh" @click="health(detail)">重新检查健康</el-button>
        </div>
        <h4 class="card-title section-gap">环境变量</h4>
        <pre class="log-view" style="max-height: 220px">{{ Object.entries(detail.env || {}).map(([k, v]) => `${k}=${v}`).join('\n') || '-' }}</pre>
      </template>
    </el-drawer>

    <el-drawer v-model="logsVisible" :title="`服务日志 · ${active?.serviceName || ''}`" size="720px">
      <div class="toolbar">
        <el-tag effect="plain">最近 {{ logTail }} 行</el-tag>
        <span class="spacer"></span>
        <el-button :icon="Refresh" @click="loadLogs">刷新</el-button>
      </div>
      <pre class="log-view">{{ logs || '暂无日志' }}</pre>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Link, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  checkServiceHealth,
  createService,
  deleteService,
  getService,
  getServiceLogs,
  pageServices,
  restartService,
  startService,
  stopService,
  updateService,
  type ServicePayload
} from '@/api/services'
import { listPresets } from '@/api/images'
import { pageClusters } from '@/api/clusters'
import { useAuthStore } from '@/stores/auth'
import type { ClusterVO, Id, ImageVO, ServiceVO } from '@/types'
import {
  formatDate,
  healthLabels,
  modeLabels,
  serviceStatusLabels,
  statusTagType
} from '@/utils/format'

defineProps<{ embedded?: boolean }>()

const auth = useAuthStore()
const canManage = computed(() => auth.hasRole('ADMIN', 'TEACHER'))
const loading = ref(false)
const services = ref<ServiceVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const status = ref('')

const questionPresets = ref<ImageVO[]>([])
const clusters = ref<ClusterVO[]>([])

const formVisible = ref(false)
const editingId = ref<Id | null>(null)
const saving = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  serviceName: '',
  imageName: '',
  imageTag: 'latest',
  internalPort: 8080,
  hostPort: null as number | null,
  healthPath: '/health',
  accessPath: '',
  startupCommand: '',
  clusterIds: [] as Id[],
  envList: [] as Array<{ key: string; value: string }>,
  volumes: [] as Array<{ volumeName: string; containerPath: string; readOnly?: boolean }>
})
const rules: FormRules = {
  serviceName: [{ required: true, message: '请输入服务名称', trigger: 'blur' }],
  imageName: [{ required: true, message: '请选择 question 镜像', trigger: 'change' }],
  internalPort: [{ required: true, message: '请输入内部端口', trigger: 'blur' }],
  healthPath: [{ required: true, message: '请输入健康检查路径', trigger: 'blur' }],
  clusterIds: [{ required: true, message: '请选择关联集群', trigger: 'change', type: 'array' }]
}

const detailVisible = ref(false)
const detail = ref<ServiceVO | null>(null)
const logsVisible = ref(false)
const logs = ref('')
const logTail = ref(300)
const active = ref<ServiceVO | null>(null)

async function load() {
  loading.value = true
  try {
    const result = await pageServices({
      page: page.value,
      size: size.value,
      keyword: keyword.value || undefined,
      status: status.value || undefined
    })
    services.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

async function loadOptions() {
  const [images, clusterPage] = await Promise.all([
    listPresets('QUESTION'),
    pageClusters({ page: 1, size: 100 })
  ])
  questionPresets.value = images
  clusters.value = clusterPage.records.filter((item) => item.status !== 'DELETED')
}

async function openCreate() {
  editingId.value = null
  form.serviceName = ''
  form.imageName = ''
  form.imageTag = 'latest'
  form.internalPort = 8080
  form.hostPort = null
  form.healthPath = '/health'
  form.accessPath = ''
  form.startupCommand = ''
  form.clusterIds = []
  form.envList = []
  form.volumes = []
  formVisible.value = true
  await loadOptions()
  if (questionPresets.value.length > 0) {
    form.imageName = questionPresets.value[0].repository
    form.imageTag = questionPresets.value[0].tag
  }
}

async function openEdit(row: ServiceVO) {
  editingId.value = row.id
  form.serviceName = row.serviceName
  form.imageName = row.imageName
  form.imageTag = row.imageTag || 'latest'
  form.internalPort = row.internalPort
  form.hostPort = row.hostPort ?? null
  form.healthPath = row.healthPath
  form.accessPath = row.accessPath || ''
  form.startupCommand = row.startupCommand || ''
  form.clusterIds = [...(row.clusterIds || [])]
  form.envList = Object.entries(row.env || {}).map(([key, value]) => ({ key, value }))
  form.volumes = (row.volumes || []).map((item) => ({ ...item }))
  formVisible.value = true
  await loadOptions()
}

function buildEnv() {
  const env: Record<string, string> = {}
  for (const item of form.envList) {
    if (item.key.trim()) env[item.key.trim()] = item.value
  }
  return env
}

async function submitForm() {
  if (!formRef.value) return
  await formRef.value.validate()
  if (questionPresets.value.length === 0) {
    ElMessage.warning('未找到 question 镜像，请先在镜像管理中识别并配置')
    return
  }
  saving.value = true
  try {
    const payload: ServicePayload = {
      serviceName: form.serviceName.trim(),
      imageName: form.imageName,
      imageTag: form.imageTag,
      internalPort: form.internalPort,
      hostPort: form.hostPort,
      healthPath: form.healthPath.trim(),
      accessPath: form.accessPath.trim() || undefined,
      startupCommand: form.startupCommand || undefined,
      clusterIds: form.clusterIds,
      env: buildEnv(),
      volumes: form.volumes.filter((item) => item.volumeName && item.containerPath)
    }
    if (editingId.value) {
      await updateService(editingId.value, payload)
      ElMessage.success('可视化服务已更新')
    } else {
      await createService(payload)
      ElMessage.success('可视化服务已部署')
    }
    formVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function openDetail(row: ServiceVO) {
  detail.value = await getService(row.id)
  detailVisible.value = true
}

async function action(row: ServiceVO, type: 'start' | 'stop' | 'restart') {
  const label = type === 'start' ? '启动' : type === 'stop' ? '停止' : '重启'
  await ElMessageBox.confirm(`确定${label}可视化服务“${row.serviceName}”吗？`, `${label}服务`, { type: 'warning' })
  let result: ServiceVO
  if (type === 'start') result = await startService(row.id)
  else if (type === 'stop') result = await stopService(row.id)
  else result = await restartService(row.id)
  if (detail.value?.id === row.id) detail.value = result
  ElMessage.success(`服务已${label}`)
  await load()
}

async function health(row: ServiceVO) {
  const result = await checkServiceHealth(row.id)
  if (detail.value?.id === row.id) detail.value = result
  ElMessage[result.healthStatus === 'HEALTHY' ? 'success' : 'warning'](
    `健康检查结果：${healthLabels[result.healthStatus] || result.healthStatus}`
  )
  await load()
}

function openLogs(row: ServiceVO) {
  active.value = row
  logsVisible.value = true
  loadLogs()
}

async function loadLogs() {
  if (!active.value) return
  logs.value = await getServiceLogs(active.value.id, logTail.value)
}

async function remove(row: ServiceVO) {
  await ElMessageBox.confirm(
    `确定删除可视化服务“${row.serviceName}”吗？容器与 Nginx 配置会删除，命名数据卷保留。`,
    '删除可视化服务',
    { type: 'error' }
  )
  await deleteService(row.id)
  ElMessage.success('服务已删除')
  await load()
}

function openUrl(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer')
}

onMounted(async () => {
  await load()
  if (canManage.value) await loadOptions()
})
</script>
