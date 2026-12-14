<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>集群管理</h2>
        <p>创建、启停和管理大数据实训集群。平台只操作带有归属标签的容器与专属网络，删除前会做二次确认。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="auth.hasRole('ADMIN', 'TEACHER')" type="primary" :icon="Plus" @click="openCreate">创建集群</el-button>
      </div>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索集群名称、编码、负责人" clearable style="width: 300px" @keyup.enter="search" @clear="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 150px" @change="search">
          <el-option v-for="(label, key) in clusterStatusLabels" :key="key" :label="label" :value="key" />
        </el-select>
        <el-button :icon="Search" @click="search">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">共 {{ total }} 个集群</el-tag>
      </div>

      <el-table :data="clusters" v-loading="loading" empty-text="暂无实训集群">
        <el-table-column label="集群" min-width="190">
          <template #default="{ row }">
            <el-button link type="primary" style="font-weight: 700; padding: 0" @click="openDetail(row)">
              {{ row.clusterName }}
            </el-button>
            <div class="muted mono" style="font-size: 12px">{{ row.clusterCode }}</div>
          </template>
        </el-table-column>
        <el-table-column label="模式" width="150">
          <template #default="{ row }">
            <el-tag size="small" :type="row.mode === 'PRACTICE' ? 'success' : 'primary'" effect="plain">
              {{ modeLabels[row.mode] || row.mode }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ clusterStatusLabels[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="节点" width="100">
          <template #default="{ row }">
            <span class="mono">{{ row.runningNodeCount ?? 0 }}/{{ row.nodeCount }}</span>
          </template>
        </el-table-column>
        <el-table-column label="资源" width="150">
          <template #default="{ row }">
            {{ row.cpuLimit ?? 0 }} 核 / {{ formatMemory(row.memoryLimitMb) }}
          </template>
        </el-table-column>
        <el-table-column label="负责人" width="120" show-overflow-tooltip>
          <template #default="{ row }">{{ row.ownerName || '-' }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="150">
          <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canManage(row) && row.status !== 'RUNNING'" link type="success" @click="action(row, 'start')">启动</el-button>
            <el-button v-if="canManage(row) && row.status === 'RUNNING'" link type="warning" @click="action(row, 'stop')">停止</el-button>
            <el-button v-if="canManage(row)" link type="primary" @click="action(row, 'restart')">重启</el-button>
            <el-button v-if="canManage(row)" link type="danger" @click="remove(row)">删除</el-button>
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

    <el-dialog
      v-model="createVisible"
      title="创建实训集群"
      width="960px"
      top="6vh"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-steps :active="step" finish-status="success" simple style="margin-bottom: 20px">
        <el-step title="基本信息" />
        <el-step title="节点配置" />
        <el-step title="确认创建" />
      </el-steps>

      <div v-if="step === 0">
        <el-form ref="basicFormRef" :model="form" :rules="basicRules" label-width="100px">
          <div class="form-grid">
            <el-form-item label="集群名称" prop="clusterName">
              <el-input v-model="form.clusterName" maxlength="64" placeholder="例如 hadoop-lab-01" />
            </el-form-item>
            <el-form-item label="创建模式" prop="mode">
              <el-radio-group v-model="form.mode" @change="onModeChange">
                <el-radio-button label="PREINSTALLED">预装大数据环境</el-radio-button>
                <el-radio-button label="PRACTICE">组件安装练习</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </div>
          <el-form-item label="描述">
            <el-input v-model="form.description" type="textarea" :rows="2" maxlength="500" show-word-limit />
          </el-form-item>
          <el-form-item label="SSH 互信">
            <el-switch v-model="form.sshTrust" />
            <span class="muted" style="margin-left: 10px; font-size: 12px">
              创建后尝试在集群内部配置 SSH 免密并写入节点 hosts；失败只记录提示，不回滚已启动集群。
            </span>
          </el-form-item>
          <el-alert
            type="info"
            :closable="false"
            show-icon
            title="预装模式：勾选镜像并配置每个节点的角色；练习模式：固定 master / slave1 / slave2 三个节点。平台不假设镜像内部组件与节点角色。"
          />
        </el-form>

        <div class="section-gap" v-if="form.mode === 'PREINSTALLED'">
          <h4 class="card-title">选择基础镜像</h4>
          <div class="stat-grid">
            <div
              v-for="image in bigdataPresets"
              :key="image.id"
              class="card card-pad"
              :style="{ cursor: image.existsStatus === 1 ? 'pointer' : 'not-allowed', opacity: image.existsStatus === 1 ? 1 : 0.55, borderColor: isSelected(image) ? '#2563eb' : undefined }"
              @click="toggleImage(image)"
            >
              <div style="display: flex; align-items: center; gap: 8px">
                <el-checkbox :model-value="isSelected(image)" :disabled="image.existsStatus !== 1" @click.stop />
                <strong>{{ image.displayName || image.repository }}</strong>
              </div>
              <div class="mono muted" style="font-size: 12px; margin-top: 8px">{{ image.reference }}</div>
              <div class="muted" style="font-size: 12px; margin-top: 6px">
                {{ image.existsStatus === 1 ? `本地存在 · ${image.sizeText}` : '本地缺失，请先拉取' }}
              </div>
              <el-tag v-if="image.startupCommand" size="small" type="warning" style="margin-top: 8px">自定义启动命令</el-tag>
            </div>
          </div>
        </div>

        <div class="info-banner section-gap" v-if="form.mode === 'PRACTICE'">
          练习模式将固定使用 master、slave1、slave2 三个镜像创建节点，自动创建专属网络、节点主机名与 DNS 解析。
          若镜像缺失，请先在镜像管理中查看缺失项。
        </div>
      </div>

      <div v-if="step === 1">
        <div class="toolbar">
          <el-alert
            type="warning"
            :closable="false"
            show-icon
            title="CPU / 内存受平台上下限约束；数据卷只支持命名卷，平台会自动添加集群前缀，绝不接受宿主机绝对路径。"
            style="flex: 1"
          />
          <el-button v-if="form.mode === 'PREINSTALLED'" :icon="Plus" @click="step = 0">返回选择镜像</el-button>
        </div>
        <div v-for="(node, index) in form.nodes" :key="node.imageRef + index">
          <NodeEditor
            :node="node"
            :fixed-name="form.mode === 'PRACTICE'"
            :removable="form.mode === 'PREINSTALLED'"
            @remove="form.nodes.splice(index, 1)"
          />
        </div>
        <el-empty v-if="form.nodes.length === 0" description="请先返回选择至少一个基础镜像" />
      </div>

      <div v-if="step === 2">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="集群名称">{{ form.clusterName }}</el-descriptions-item>
          <el-descriptions-item label="创建模式">{{ modeLabels[form.mode] }}</el-descriptions-item>
          <el-descriptions-item label="节点数量">{{ form.nodes.length }}</el-descriptions-item>
          <el-descriptions-item label="SSH 互信">{{ form.sshTrust ? '自动配置' : '不配置' }}</el-descriptions-item>
          <el-descriptions-item label="描述" :span="2">{{ form.description || '-' }}</el-descriptions-item>
        </el-descriptions>
        <el-table :data="form.nodes" style="margin-top: 16px" size="small">
          <el-table-column prop="nodeName" label="节点" width="130" />
          <el-table-column prop="role" label="角色" width="110" />
          <el-table-column prop="imageRef" label="镜像" min-width="180" />
          <el-table-column label="CPU / 内存 / 磁盘" width="210">
            <template #default="{ row }">{{ row.cpuLimit }} 核 / {{ formatMemory(row.memoryLimitMb) }} / {{ row.diskGb }} GB</template>
          </el-table-column>
          <el-table-column label="端口 / 变量 / 卷" width="150">
            <template #default="{ row }">{{ row.ports.length }} / {{ row.envList.length }} / {{ row.volumes.length }}</template>
          </el-table-column>
        </el-table>
        <el-alert
          type="success"
          :closable="false"
          show-icon
          title="创建过程会真实创建 Docker 网络、容器并启动检查；中途失败会自动清理已创建的容器和网络，并在列表中保留异常记录。"
          style="margin-top: 16px"
        />
      </div>

      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button v-if="step > 0" @click="step--">上一步</el-button>
        <el-button v-if="step === 0" type="primary" @click="nextFromBasic">下一步</el-button>
        <el-button v-if="step === 1" type="primary" @click="nextFromNodes">下一步</el-button>
        <el-button v-if="step === 2" type="primary" :loading="creating" @click="submitCreate">确认创建</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="simpleVisible" title="创建实训集群" width="780px" :close-on-click-modal="false" destroy-on-close>
      <el-form label-width="100px">
        <el-form-item label="集群名称" required>
          <el-input v-model="simpleForm.clusterName" maxlength="64" placeholder="例如 hadoop-lab-01" />
        </el-form-item>
        <el-form-item label="创建模式">
          <el-radio-group v-model="simpleForm.mode">
            <el-radio-button label="PREINSTALLED">预装大数据环境</el-radio-button>
            <el-radio-button label="PRACTICE">组件安装练习</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="simpleForm.description" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
      </el-form>

      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="CPU、内存、磁盘、角色、启动命令和网络参数均由管理员预设，教师只需选择镜像。"
        style="margin-bottom: 14px"
      />

      <div v-if="simpleForm.mode === 'PREINSTALLED'">
        <div class="muted" style="font-size: 12px; margin-bottom: 10px">选择要创建的镜像（可多选，每个镜像创建一个节点）</div>
        <div class="stat-grid">
          <div
            v-for="image in bigdataPresets"
            :key="image.id"
            class="card card-pad"
            :style="{
              cursor: image.existsStatus === 1 ? 'pointer' : 'not-allowed',
              opacity: image.existsStatus === 1 ? 1 : 0.5,
              borderColor: simpleSelected(image) ? '#2563eb' : undefined
            }"
            @click="toggleSimpleImage(image)"
          >
            <div style="display: flex; align-items: center; gap: 8px">
              <el-checkbox :model-value="simpleSelected(image)" :disabled="image.existsStatus !== 1" @click.stop />
              <strong>{{ image.displayName || image.repository }}</strong>
            </div>
            <div class="mono muted" style="font-size: 12px; margin-top: 8px">{{ image.reference }}</div>
            <div class="muted" style="font-size: 12px; margin-top: 8px">
              {{ image.defaultCpu ?? 1 }} 核 / {{ formatMemory(image.defaultMemoryMb) }} / {{ image.defaultDiskGb ?? 10 }} GB
            </div>
            <el-tag size="small" type="primary" effect="plain" style="margin-top: 8px">已部署大数据环境</el-tag>
          </div>
        </div>
        <el-empty v-if="bigdataPresets.length === 0" description="暂无预装镜像，请联系管理员配置" />
      </div>

      <div v-if="simpleForm.mode === 'PRACTICE'">
        <div class="muted" style="font-size: 12px; margin-bottom: 10px">固定创建 master / slave1 / slave2 三个节点</div>
        <div class="stat-grid">
          <div v-for="image in practicePresets" :key="image.id" class="card card-pad">
            <strong>{{ image.displayName || image.repository }}</strong>
            <div class="mono muted" style="font-size: 12px; margin-top: 8px">{{ image.reference }}</div>
            <div class="muted" style="font-size: 12px; margin-top: 8px">
              {{ image.defaultCpu ?? 1 }} 核 / {{ formatMemory(image.defaultMemoryMb) }} / {{ image.defaultDiskGb ?? 10 }} GB
            </div>
            <el-tag size="small" type="success" effect="plain" style="margin-top: 8px">组件安装练习</el-tag>
          </div>
        </div>
        <el-empty v-if="practicePresets.length === 0" description="暂无练习镜像，请联系管理员配置" />
      </div>

      <template #footer>
        <el-button @click="simpleVisible = false">取消</el-button>
        <el-button type="primary" :loading="simpleCreating" @click="submitSimpleCreate">创建集群</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import NodeEditor from '@/components/NodeEditor.vue'
import type { NodeForm } from '@/components/nodeForm'
import { createCluster, deleteCluster, pageClusters, restartCluster, startCluster, stopCluster } from '@/api/clusters'
import { listPresets } from '@/api/images'
import { useAuthStore } from '@/stores/auth'
import type { ClusterVO, ImageVO } from '@/types'
import {
  clusterStatusLabels,
  formatDate,
  formatMemory,
  modeLabels,
  statusTagType
} from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const isAdmin = computed(() => auth.hasRole('ADMIN'))
const loading = ref(false)
const clusters = ref<ClusterVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const status = ref('')

const createVisible = ref(false)
const simpleVisible = ref(false)
const simpleCreating = ref(false)
const simpleForm = reactive({
  clusterName: '',
  mode: 'PREINSTALLED',
  description: '',
  selectedImages: [] as string[]
})
const step = ref(0)
const creating = ref(false)
const basicFormRef = ref<FormInstance>()
const bigdataPresets = ref<ImageVO[]>([])
const practicePresets = ref<ImageVO[]>([])
const form = reactive({
  clusterName: '',
  mode: 'PREINSTALLED',
  description: '',
  sshTrust: true,
  nodes: [] as NodeForm[]
})
const basicRules: FormRules = {
  clusterName: [{ required: true, message: '请输入集群名称', trigger: 'blur' }],
  mode: [{ required: true, message: '请选择创建模式', trigger: 'change' }]
}

function canManage(row: ClusterVO) {
  return auth.hasRole('ADMIN') || (auth.hasRole('TEACHER') && row.ownerId === auth.user?.id)
}

async function load() {
  loading.value = true
  try {
    const result = await pageClusters({
      page: page.value,
      size: size.value,
      keyword: keyword.value || undefined,
      status: status.value || undefined
    })
    clusters.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function openDetail(row: ClusterVO) {
  router.push(`/clusters/${row.id}`)
}

async function action(row: ClusterVO, type: 'start' | 'stop' | 'restart') {
  const label = type === 'start' ? '启动' : type === 'stop' ? '停止' : '重启'
  await ElMessageBox.confirm(`确定${label}集群“${row.clusterName}”吗？`, `${label}集群`, { type: 'warning' })
  if (type === 'start') await startCluster(row.id)
  if (type === 'stop') await stopCluster(row.id)
  if (type === 'restart') await restartCluster(row.id)
  ElMessage.success(`集群已${label}`)
  await load()
}

async function remove(row: ClusterVO) {
  await ElMessageBox.confirm(
    `确定删除集群“${row.clusterName}”吗？只会删除该集群创建的容器与专属网络，命名数据卷会保留。`,
    '删除实训集群',
    { type: 'error', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  await ElMessageBox.confirm(
    '删除后不可恢复，确认继续？',
    '再次确认',
    { type: 'error', confirmButtonText: '我确认删除', cancelButtonText: '取消' }
  )
  await deleteCluster(row.id)
  ElMessage.success('集群已删除')
  await load()
}

async function loadImagePresets() {
  try {
    const [big, practice] = await Promise.all([
      listPresets('BIGDATA'),
      listPresets('PRACTICE')
    ])
    bigdataPresets.value = big
    practicePresets.value = practice
  } catch {
    bigdataPresets.value = []
    practicePresets.value = []
  }
}

async function openCreate() {
  if (!isAdmin.value) {
    simpleForm.clusterName = ''
    simpleForm.mode = 'PREINSTALLED'
    simpleForm.description = ''
    simpleForm.selectedImages = []
    simpleVisible.value = true
    await loadImagePresets()
    return
  }
  form.clusterName = ''
  form.mode = 'PREINSTALLED'
  form.description = ''
  form.sshTrust = true
  form.nodes = []
  step.value = 0
  createVisible.value = true
  await loadImagePresets()
}

function simpleSelected(image: ImageVO) {
  return simpleForm.selectedImages.includes(image.reference)
}

function toggleSimpleImage(image: ImageVO) {
  if (image.existsStatus !== 1) {
    ElMessage.warning('该镜像在本地不存在，请联系管理员')
    return
  }
  const index = simpleForm.selectedImages.indexOf(image.reference)
  if (index >= 0) {
    simpleForm.selectedImages.splice(index, 1)
  } else {
    simpleForm.selectedImages.push(image.reference)
  }
}

function simpleNodeName(_image: ImageVO, index: number) {
  return `node-${index + 1}`
}

async function submitSimpleCreate() {
  if (!simpleForm.clusterName.trim()) {
    ElMessage.warning('请输入集群名称')
    return
  }
  if (simpleForm.mode === 'PREINSTALLED' && simpleForm.selectedImages.length === 0) {
    ElMessage.warning('请选择至少一个镜像')
    return
  }
  simpleCreating.value = true
  try {
    const images = bigdataPresets.value.filter((image) => simpleForm.selectedImages.includes(image.reference))
    const nodes = simpleForm.mode === 'PREINSTALLED'
      ? images.map((image, index) => ({
          nodeName: simpleNodeName(image, index),
          imageName: image.repository,
          imageTag: image.tag
        }))
      : []
    const result = await createCluster({
      clusterName: simpleForm.clusterName.trim(),
      mode: simpleForm.mode,
      description: simpleForm.description,
      sshTrust: true,
      nodes
    })
    ElMessage.success('集群创建成功')
    simpleVisible.value = false
    router.push(`/clusters/${result.id}`)
  } finally {
    simpleCreating.value = false
  }
}

function onModeChange() {
  form.nodes = []
  if (form.mode === 'PRACTICE') {
    buildPracticeNodes()
  }
}

function buildPracticeNodes() {
  const nodes: NodeForm[] = []
  const names = ['master', 'slave1', 'slave2']
  for (const name of names) {
    const preset = practicePresets.value.find((item) => item.repository === name || item.imageName === name)
    if (!preset) {
      ElMessage.warning(`未找到练习镜像配置：${name}`)
      continue
    }
    nodes.push({
      nodeName: name,
      role: name === 'master' ? 'MASTER' : 'WORKER',
      imageName: preset.repository,
      imageTag: preset.tag,
      imageRef: preset.reference,
      cpuLimit: preset.defaultCpu ?? 1,
      memoryLimitMb: preset.defaultMemoryMb ?? 1024,
      diskGb: preset.defaultDiskGb ?? 10,
      startupCommand: preset.startupCommand || '',
      ports: name === 'master' ? [{ containerPort: 22, hostPort: null, protocol: 'tcp' }] : [],
      volumes: [],
      envList: []
    })
  }
  form.nodes = nodes
  if (nodes.length < 3) {
    ElMessage.warning('练习镜像不完整，请先在镜像管理中检查 master / slave1 / slave2 是否存在')
  }
}

function isSelected(image: ImageVO) {
  return form.nodes.some((node) => node.imageName === image.repository)
}

function toggleImage(image: ImageVO) {
  if (image.existsStatus !== 1) {
    ElMessage.warning('该镜像在本地不存在，请先拉取')
    return
  }
  const index = form.nodes.findIndex((node) => node.imageName === image.repository)
  if (index >= 0) {
    form.nodes.splice(index, 1)
    return
  }
  const baseName = image.repository.includes('bigdata') ? image.repository.replace(/_images$/, '') : image.repository
  let nodeName = baseName
  let suffix = 2
  while (form.nodes.some((node) => node.nodeName === nodeName)) {
    nodeName = `${baseName}-${suffix++}`
  }
  form.nodes.push({
    nodeName,
    role: image.nodeRole || 'NODE',
    imageName: image.repository,
    imageTag: image.tag,
    imageRef: image.reference,
    cpuLimit: image.defaultCpu ?? 1,
    memoryLimitMb: image.defaultMemoryMb ?? 1024,
    diskGb: image.defaultDiskGb ?? 10,
    startupCommand: image.startupCommand || '',
    ports: [],
    volumes: [],
    envList: []
  })
}

async function nextFromBasic() {
  if (!basicFormRef.value) return
  await basicFormRef.value.validate()
  if (form.mode === 'PRACTICE' && form.nodes.length === 0) {
    buildPracticeNodes()
  }
  if (form.nodes.length === 0) {
    ElMessage.warning('请至少选择一个基础镜像')
    return
  }
  step.value = 1
}

function nextFromNodes() {
  if (form.nodes.length === 0) {
    ElMessage.warning('至少需要一个节点')
    return
  }
  for (const node of form.nodes) {
    if (!node.nodeName.trim()) {
      ElMessage.warning('节点名称不能为空')
      return
    }
    if (!node.imageName) {
      ElMessage.warning('节点镜像不能为空')
      return
    }
  }
  step.value = 2
}

function buildEnv(node: NodeForm) {
  const env: Record<string, string> = {}
  for (const item of node.envList) {
    if (item.key.trim()) {
      env[item.key.trim()] = item.value
    }
  }
  return env
}

async function submitCreate() {
  creating.value = true
  try {
    const result = await createCluster({
      clusterName: form.clusterName.trim(),
      mode: form.mode,
      description: form.description,
      sshTrust: form.sshTrust,
      nodes: form.nodes.map((node) => ({
        nodeName: node.nodeName.trim(),
        imageName: node.imageName,
        imageTag: node.imageTag,
        role: node.role,
        cpuLimit: node.cpuLimit,
        memoryLimitMb: node.memoryLimitMb,
        diskGb: node.diskGb,
        startupCommand: node.startupCommand || undefined,
        env: buildEnv(node),
        ports: node.ports.filter((port) => port.containerPort),
        volumes: node.volumes.filter((volume) => volume.volumeName && volume.containerPath)
      }))
    })
    ElMessage.success('集群创建成功')
    createVisible.value = false
    router.push(`/clusters/${result.id}`)
  } finally {
    creating.value = false
  }
}

onMounted(load)
</script>
