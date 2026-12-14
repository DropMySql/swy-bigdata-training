<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>镜像管理</h2>
        <p>自动识别本地 Docker 镜像与七个预置镜像，配置镜像用途、节点角色与启动命令；删除前会检查容器与平台引用。</p>
      </div>
      <div class="page-actions">
        <el-button v-if="isAdmin" :icon="Refresh" :loading="detecting" @click="detect">识别本地镜像</el-button>
        <el-button v-if="isAdmin" type="primary" :icon="Download" @click="pullVisible = true">拉取镜像</el-button>
        <el-tooltip v-if="isAdmin" :disabled="Boolean(harbor?.enabled)" content="请先在系统设置中开启 Harbor 并填写地址、项目、账号">
          <span>
            <el-button :icon="Connection" :disabled="!harbor?.enabled" @click="openHarborPull">从 Harbor 拉取</el-button>
          </span>
        </el-tooltip>
      </div>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索镜像名称、用途、描述" clearable style="width: 300px" @keyup.enter="load" @clear="load">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="purpose" placeholder="全部用途" clearable style="width: 160px" @change="load">
          <el-option label="预装大数据" value="BIGDATA" />
          <el-option label="组件安装练习" value="PRACTICE" />
          <el-option label="可视化服务" value="QUESTION" />
        </el-select>
        <el-button :icon="Search" @click="load">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">本地共 {{ images.length }} 个镜像条目</el-tag>
      </div>

      <el-table :data="images" v-loading="loading" row-key="reference" empty-text="暂无镜像，请先拉取或识别本地镜像">
        <el-table-column label="预置" width="70" align="center">
          <template #default="{ row }">
            <el-tag v-if="row.preset === 1" size="small" type="warning" effect="dark">预置</el-tag>
            <span v-else class="muted">-</span>
          </template>
        </el-table-column>
        <el-table-column label="镜像引用" min-width="220">
          <template #default="{ row }">
            <div class="mono" style="font-weight: 600">{{ row.reference }}</div>
            <div class="muted" style="font-size: 12px">
              {{ row.displayName || '未命名' }}
              <span v-if="row.resolvedName && row.resolvedName !== row.reference"> · 实际 {{ row.resolvedName }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="用途" width="130">
          <template #default="{ row }">
            <el-tag v-if="row.purpose" size="small" :type="purposeType(row.purpose)">
              {{ purposeLabels[row.purpose] || row.purpose }}
            </el-tag>
            <span v-else class="muted">未纳管</span>
          </template>
        </el-table-column>
        <el-table-column label="节点角色" width="110">
          <template #default="{ row }">{{ row.nodeRole || '-' }}</template>
        </el-table-column>
        <el-table-column label="存在" width="90" align="center">
          <template #default="{ row }">
            <el-tag size="small" :type="row.existsStatus === 1 ? 'success' : 'danger'">
              {{ row.existsStatus === 1 ? '存在' : '缺失' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="大小" width="110">
          <template #default="{ row }">{{ row.sizeText || formatBytes(row.size) }}</template>
        </el-table-column>
        <el-table-column label="启动命令" min-width="170" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="mono muted">{{ row.startupCommand || '镜像默认 Cmd' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.id" link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="row.id && isAdmin" link type="primary" @click="openConfig(row)">配置</el-button>
            <el-button v-if="!row.id && isAdmin" link type="primary" @click="openRegister(row)">纳管</el-button>
            <el-button v-if="isAdmin" link type="danger" @click="remove(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="configVisible" :title="configForm.id ? '镜像配置' : '纳管本地镜像'" width="620px" :close-on-click-modal="false">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="镜像内部角色、组件与启动方式必须按实际检查结果配置，平台不假设镜像内容。"
        style="margin-bottom: 16px"
      />
      <el-form ref="configFormRef" :model="configForm" :rules="configRules" label-width="100px">
        <el-form-item label="镜像别名" prop="displayName">
          <el-input v-model="configForm.displayName" maxlength="100" placeholder="例如 已部署集群 Master；教师端只显示别名" />
        </el-form-item>
        <el-form-item label="镜像名称" prop="imageName">
          <el-input v-model="configForm.imageName" placeholder="例如 bigdata1 或 bigdata1_images" />
        </el-form-item>
        <el-form-item label="Tag" prop="imageTag">
          <el-input v-model="configForm.imageTag" placeholder="latest" />
        </el-form-item>
        <el-form-item label="用途" prop="purpose">
          <el-select v-model="configForm.purpose" style="width: 100%">
            <el-option label="预装大数据环境" value="BIGDATA" />
            <el-option label="组件安装练习" value="PRACTICE" />
            <el-option label="question 可视化服务" value="QUESTION" />
          </el-select>
        </el-form-item>
        <el-form-item label="默认节点角色">
          <el-input v-model="configForm.nodeRole" placeholder="例如 MASTER / WORKER，可留空由创建集群时配置" maxlength="32" />
        </el-form-item>
        <el-form-item label="启动命令">
          <el-input
            v-model="configForm.startupCommand"
            type="textarea"
            :rows="2"
            placeholder="留空使用镜像默认 Cmd；例如 /usr/sbin/sshd -D。平台不会通过 shell 执行该命令。"
          />
        </el-form-item>
        <el-form-item v-if="configForm.purpose === 'QUESTION'" label="可视化内部端口">
          <el-input-number v-model="configForm.serviceInternalPort" :min="1" :max="65535" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="configForm.purpose === 'QUESTION'" label="健康检查路径">
          <el-input v-model="configForm.serviceHealthPath" maxlength="255" placeholder="/health" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="configForm.description" type="textarea" :rows="3" maxlength="500" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="configVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveConfig">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pullVisible" title="拉取镜像" width="480px" :close-on-click-modal="false">
      <el-form ref="pullFormRef" :model="pullForm" :rules="pullRules" label-width="90px">
        <el-form-item label="镜像名称" prop="imageName">
          <el-input v-model="pullForm.imageName" placeholder="例如 bigdata1 或 registry/repo" />
        </el-form-item>
        <el-form-item label="Tag" prop="imageTag">
          <el-input v-model="pullForm.imageTag" placeholder="latest" />
        </el-form-item>
      </el-form>
      <div class="muted" style="font-size: 12px">拉取可能需要较长时间，请保持页面打开。</div>
      <template #footer>
        <el-button @click="pullVisible = false">取消</el-button>
        <el-button type="primary" :loading="pulling" @click="doPull">开始拉取</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="harborPullVisible" title="从内网 Harbor 拉取镜像" width="520px" :close-on-click-modal="false">
      <el-alert
        v-if="harbor"
        type="info"
        :closable="false"
        show-icon
        :title="`Registry：${harbor.registryHost || '-'} · 项目：${harborForm.project || harbor.project || '-'}`"
        style="margin-bottom: 16px"
      />
      <el-form ref="harborFormRef" :model="harborForm" :rules="harborRules" label-width="100px">
        <el-form-item label="项目">
          <el-input v-model="harborForm.project" placeholder="默认使用系统设置中的项目" />
        </el-form-item>
        <el-form-item label="镜像名称" prop="imageName">
          <el-input v-model="harborForm.imageName" placeholder="项目内路径，例如 hadoop/base" />
        </el-form-item>
        <el-form-item label="Tag" prop="imageTag">
          <el-input v-model="harborForm.imageTag" placeholder="latest" />
        </el-form-item>
      </el-form>
      <div class="muted" style="font-size: 12px">
        后端会使用系统设置中的 Harbor 用户名/密码完成认证拉取。拉取完成后镜像会出现在本地列表中，可再配置用途。
      </div>
      <template #footer>
        <el-button @click="harborPullVisible = false">取消</el-button>
        <el-button type="primary" :loading="pullingHarbor" @click="doHarborPull">开始拉取</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="镜像详情" size="560px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="镜像引用"><span class="mono">{{ detail.reference }}</span></el-descriptions-item>
          <el-descriptions-item label="实际识别"><span class="mono">{{ detail.resolvedName || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="Image ID"><span class="mono">{{ detail.imageId || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="用途">{{ detail.purpose ? purposeLabels[detail.purpose] || detail.purpose : '未纳管' }}</el-descriptions-item>
          <el-descriptions-item label="节点角色">{{ detail.nodeRole || '-' }}</el-descriptions-item>
          <el-descriptions-item label="启动命令"><span class="mono">{{ detail.startupCommand || detail.cmd || '镜像默认' }}</span></el-descriptions-item>
          <el-descriptions-item label="环境信息">{{ detail.inspectSummary || '-' }}</el-descriptions-item>
          <el-descriptions-item label="使用容器">
            <span v-if="detail.usedByContainers?.length">{{ detail.usedByContainers.join('、') }}</span>
            <span v-else class="muted">无</span>
          </el-descriptions-item>
          <el-descriptions-item label="描述">{{ detail.description || '-' }}</el-descriptions-item>
        </el-descriptions>
        <h4 class="card-title section-gap">镜像默认配置</h4>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="Entrypoint"><span class="mono">{{ detail.entrypoint || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="Cmd"><span class="mono">{{ detail.cmd || '-' }}</span></el-descriptions-item>
          <el-descriptions-item label="暴露端口">
            {{ detail.exposedPorts?.length ? detail.exposedPorts.join(', ') : '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="环境变量">
            <span class="prewrap mono" style="font-size: 12px">{{ detail.env?.length ? detail.env.join('\n') : '-' }}</span>
          </el-descriptions-item>
        </el-descriptions>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Connection, Download, Refresh, Search } from '@element-plus/icons-vue'
import {
  deleteImage,
  deleteLocalImage,
  detectImages,
  getImageDetail,
  listImages,
  pullImage,
  registerImage,
  updateImage
} from '@/api/images'
import { useAuthStore } from '@/stores/auth'
import { getHarborConfig, pullHarborImage } from '@/api/harbor'
import type { HarborConfig } from '@/types'
import type { Id, ImageDetail, ImageVO } from '@/types'
import { formatBytes, formatDate, purposeLabels } from '@/utils/format'

const auth = useAuthStore()
const isAdmin = computed(() => auth.hasRole('ADMIN'))
const loading = ref(false)
const detecting = ref(false)
const images = ref<ImageVO[]>([])
const keyword = ref('')
const purpose = ref('')

const configVisible = ref(false)
const saving = ref(false)
const configFormRef = ref<FormInstance>()
const configForm = reactive({
  id: '' as Id,
  displayName: '',
  imageName: '',
  imageTag: 'latest',
  purpose: 'BIGDATA',
  nodeRole: '',
  startupCommand: '',
  serviceInternalPort: undefined as number | undefined,
  serviceHealthPath: '',
  description: ''
})
const configRules: FormRules = {
  imageName: [{ required: true, message: '请输入镜像名称', trigger: 'blur' }],
  imageTag: [{ required: true, message: '请输入 Tag', trigger: 'blur' }],
  purpose: [{ required: true, message: '请选择用途', trigger: 'change' }]
}

const pullVisible = ref(false)
const pulling = ref(false)
const harbor = ref<HarborConfig | null>(null)
const harborPullVisible = ref(false)
const pullingHarbor = ref(false)
const harborFormRef = ref<FormInstance>()
const harborForm = reactive({ project: '', imageName: '', imageTag: 'latest' })
const harborRules: FormRules = {
  imageName: [{ required: true, message: '请输入项目内镜像名称', trigger: 'blur' }],
  imageTag: [{ required: true, message: '请输入 Tag', trigger: 'blur' }]
}
const pullFormRef = ref<FormInstance>()
const pullForm = reactive({ imageName: '', imageTag: 'latest' })
const pullRules: FormRules = {
  imageName: [{ required: true, message: '请输入镜像名称', trigger: 'blur' }],
  imageTag: [{ required: true, message: '请输入 Tag', trigger: 'blur' }]
}

const detailVisible = ref(false)
const detail = ref<ImageDetail | null>(null)

function purposeType(value: string) {
  if (value === 'BIGDATA') return 'primary'
  if (value === 'PRACTICE') return 'success'
  return 'warning'
}


async function loadHarbor() {
  if (!isAdmin.value) return
  harbor.value = await getHarborConfig()
}

function openHarborPull() {
  if (!harbor.value?.enabled) {
    ElMessage.warning('Harbor 功能未开启，请先在系统设置中开启并填写配置')
    return
  }
  harborForm.project = harbor.value.project || ''
  harborForm.imageName = ''
  harborForm.imageTag = 'latest'
  harborPullVisible.value = true
}

async function doHarborPull() {
  if (!harborFormRef.value) return
  await harborFormRef.value.validate()
  pullingHarbor.value = true
  try {
    const result = await pullHarborImage(harborForm.imageName.trim(), harborForm.imageTag.trim(), harborForm.project.trim() || undefined)
    ElMessage.success(`已拉取 ${result.reference}`)
    harborPullVisible.value = false
    await load()
  } finally {
    pullingHarbor.value = false
  }
}

async function load() {
  loading.value = true
  try {
    images.value = await listImages({ keyword: keyword.value || undefined, purpose: purpose.value || undefined })
  } finally {
    loading.value = false
  }
}

async function detect() {
  detecting.value = true
  try {
    await detectImages()
    ElMessage.success('镜像识别完成')
    await load()
  } finally {
    detecting.value = false
  }
}

function openConfig(row: ImageVO) {
  if (!row.id) return
  configForm.id = row.id
  configForm.displayName = row.displayName || ''
  configForm.imageName = row.repository
  configForm.imageTag = row.tag
  configForm.purpose = row.purpose || 'BIGDATA'
  configForm.nodeRole = row.nodeRole || ''
  configForm.startupCommand = row.startupCommand || ''
  configForm.serviceInternalPort = row.serviceInternalPort ?? undefined
  configForm.serviceHealthPath = row.serviceHealthPath || ''
  configForm.description = row.description || ''
  configVisible.value = true
}

function openRegister(row: ImageVO) {
  configForm.id = ''
  configForm.displayName = row.displayName || row.repository
  configForm.imageName = row.repository
  configForm.imageTag = row.tag
  configForm.purpose = row.purpose || 'BIGDATA'
  configForm.nodeRole = row.nodeRole || ''
  configForm.startupCommand = row.startupCommand || ''
  configForm.serviceInternalPort = row.serviceInternalPort ?? undefined
  configForm.serviceHealthPath = row.serviceHealthPath || ''
  configForm.description = row.description || '从本地镜像纳管'
  configVisible.value = true
}

async function saveConfig() {
  if (!configFormRef.value) return
  await configFormRef.value.validate()
  saving.value = true
  try {
    const payload = {
      displayName: configForm.displayName,
      imageName: configForm.imageName,
      imageTag: configForm.imageTag,
      purpose: configForm.purpose,
      nodeRole: configForm.nodeRole,
      startupCommand: configForm.startupCommand,
      serviceInternalPort: configForm.serviceInternalPort,
      serviceHealthPath: configForm.serviceHealthPath,
      description: configForm.description
    }
    if (configForm.id) {
      await updateImage(configForm.id, payload)
      ElMessage.success('镜像配置已保存')
    } else {
      await registerImage(payload)
      ElMessage.success('镜像已纳管')
    }
    configVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function doPull() {
  if (!pullFormRef.value) return
  await pullFormRef.value.validate()
  pulling.value = true
  try {
    await pullImage(pullForm.imageName.trim(), pullForm.imageTag.trim())
    ElMessage.success('镜像拉取完成')
    pullVisible.value = false
    await load()
  } finally {
    pulling.value = false
  }
}

async function openDetail(row: ImageVO) {
  if (!row.id) {
    detail.value = { ...row, inspectSummary: '未纳管的本地镜像，可点击“纳管”设置别名、用途和启动命令。' }
    detailVisible.value = true
    return
  }
  detail.value = await getImageDetail(row.id)
  detailVisible.value = true
}

async function remove(row: ImageVO) {
  await ElMessageBox.confirm(
    `确定删除镜像“${row.reference}”吗？平台会先检查关联容器与集群/可视化服务记录。`,
    '删除镜像',
    { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' }
  )
  if (row.id) {
    await deleteImage(row.id, false)
  } else if (row.imageId) {
    await deleteLocalImage(row.imageId, false)
  }
  ElMessage.success('镜像已删除')
  await load()
}

load()
loadHarbor()
</script>
