<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>实训任务</h2>
        <p>轻量化任务管理：关联实训集群、分配学生、查看进度与结束任务。学生只能看到分配给自己的任务。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
        <el-button v-if="auth.hasRole('ADMIN', 'TEACHER')" type="primary" :icon="Plus" @click="openCreate">创建任务</el-button>
      </div>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索任务名称、类型、创建人" clearable style="width: 300px" @keyup.enter="search" @clear="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="status" placeholder="全部状态" clearable style="width: 140px" @change="search">
          <el-option v-for="(label, key) in taskStatusLabels" :key="key" :label="label" :value="key" />
        </el-select>
        <el-button :icon="Search" @click="search">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">共 {{ total }} 个任务</el-tag>
      </div>

      <el-table :data="tasks" v-loading="loading" empty-text="暂无实训任务">
        <el-table-column label="任务" min-width="200">
          <template #default="{ row }">
            <el-button link type="primary" style="padding: 0; font-weight: 700" @click="openDetail(row)">{{ row.taskName }}</el-button>
            <div class="muted" style="font-size: 12px">{{ row.taskType }} · {{ row.creatorName }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="clusterName" label="关联集群" min-width="140" show-overflow-tooltip />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ taskStatusLabels[row.status] || row.status }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" width="160">
          <template #default="{ row }">
            <el-progress :percentage="row.progress || 0" :stroke-width="7" :show-text="false" />
            <span class="muted" style="font-size: 12px">{{ row.progress || 0 }}%</span>
          </template>
        </el-table-column>
        <el-table-column label="学生" width="110">
          <template #default="{ row }">{{ row.finishedCount ?? 0 }}/{{ row.assignCount ?? 0 }}</template>
        </el-table-column>
        <el-table-column label="创建时间" width="150">
          <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button v-if="canManage(row) && row.status !== 'FINISHED'" link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button v-if="canManage(row)" link type="primary" @click="openAssign(row)">分配</el-button>
            <el-button v-if="canManage(row) && row.status === 'RUNNING'" link type="success" @click="finish(row)">结束</el-button>
            <el-button v-if="canManage(row) && row.status !== 'RUNNING'" link type="danger" @click="remove(row)">删除</el-button>
            <el-button v-if="!canManage(row) && row.status === 'RUNNING'" link type="success" @click="goCluster(row)">进入集群</el-button>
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

    <el-dialog v-model="formVisible" :title="editingId ? '编辑实训任务' : '创建实训任务'" width="620px" :close-on-click-modal="false">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="任务名称" prop="taskName">
          <el-input v-model="form.taskName" maxlength="100" placeholder="例如 Hadoop 集群搭建与验证" />
        </el-form-item>
        <el-form-item label="任务类型" prop="taskType">
          <el-select v-model="form.taskType" style="width: 100%">
            <el-option v-for="type in taskTypes" :key="type" :label="type" :value="type" />
          </el-select>
        </el-form-item>
        <el-form-item label="关联集群" prop="clusterId">
          <el-select v-model="form.clusterId" style="width: 100%" placeholder="选择你负责的实训集群">
            <el-option v-for="cluster in clusters" :key="cluster.id" :label="`${cluster.clusterName}（${modeLabels[cluster.mode] || cluster.mode}）`" :value="cluster.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="任务描述">
          <el-input v-model="form.taskDesc" type="textarea" :rows="4" maxlength="2000" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="assignVisible" title="分配学生" width="640px" :close-on-click-modal="false">
      <div class="muted" style="margin-bottom: 12px">选择需要完成该任务的学生，保存后会立即获得关联集群的终端权限。</div>
      <el-select v-model="assignUserIds" multiple filterable style="width: 100%" placeholder="搜索并选择学生">
        <el-option v-for="student in students" :key="student.id" :label="`${student.realName || student.username}（${student.username}）`" :value="student.id" />
      </el-select>
      <div class="muted" style="font-size: 12px; margin-top: 10px">已选 {{ assignUserIds.length }} 人</div>
      <template #footer>
        <el-button @click="assignVisible = false">取消</el-button>
        <el-button type="primary" :loading="assigning" @click="submitAssign">保存分配</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" :title="detail?.taskName || '任务详情'" size="680px">
      <template v-if="detail">
        <div style="display: flex; gap: 8px; margin-bottom: 16px">
          <el-tag :type="statusTagType(detail.status)">{{ taskStatusLabels[detail.status] || detail.status }}</el-tag>
          <el-tag effect="plain">{{ detail.taskType }}</el-tag>
          <el-tag effect="plain" type="info">{{ detail.clusterName }}</el-tag>
        </div>
        <el-progress :percentage="detail.progress || 0" :stroke-width="10" />
        <el-descriptions :column="2" border class="section-gap">
          <el-descriptions-item label="创建人">{{ detail.creatorName }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ formatDate(detail.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="开始时间">{{ formatDate(detail.startTime) }}</el-descriptions-item>
          <el-descriptions-item label="结束时间">{{ formatDate(detail.endTime) }}</el-descriptions-item>
          <el-descriptions-item label="学生数">{{ detail.assignCount }}</el-descriptions-item>
          <el-descriptions-item label="已完成">{{ detail.finishedCount }}</el-descriptions-item>
          <el-descriptions-item label="描述" :span="2">{{ detail.taskDesc || '-' }}</el-descriptions-item>
        </el-descriptions>

        <div class="section-gap">
          <div class="toolbar" style="margin-bottom: 8px">
            <h3 class="card-title">任务资料</h3>
            <span class="spacer"></span>
            <input ref="fileInput" type="file" style="display: none" @change="onFileSelected" />
            <el-button v-if="!isStudent" type="primary" size="small" :loading="fileUploading" @click="triggerFileUpload">上传任务资料</el-button>
          </div>
          <el-table :data="taskFiles" size="small" empty-text="暂无任务资料">
            <el-table-column prop="originalName" label="文件名" min-width="220" show-overflow-tooltip />
            <el-table-column prop="fileSizeText" label="大小" width="90" />
            <el-table-column prop="uploaderName" label="上传人" width="110" />
            <el-table-column label="操作" width="130">
              <template #default="{ row }">
                <el-button link type="primary" @click="downloadFile(row)">下载</el-button>
                <el-button v-if="!isStudent" link type="danger" @click="removeFile(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="muted" style="font-size: 12px; margin-top: 6px">支持 PDF、Office、压缩包、图片和文本，单文件不超过 50MB，学生可直接下载到 Windows。</div>
        </div>

        <div class="page-actions section-gap" v-if="detail.status === 'RUNNING'">
          <el-button type="success" :icon="Monitor" @click="goCluster(detail)">进入关联集群</el-button>
          <el-button v-if="!isStudent" :icon="DataAnalysis" @click="router.push('/containers')">可视化容器</el-button>
        </div>

        <template v-if="!isStudent">
          <h4 class="card-title section-gap">学生进度</h4>
          <el-table :data="detail.assignees" size="small">
            <el-table-column prop="userName" label="学生" min-width="120" />
            <el-table-column label="进度" min-width="160">
              <template #default="{ row }">
                <el-progress :percentage="row.progress || 0" :stroke-width="6" :show-text="false" />
              </template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === 'FINISHED' ? 'success' : 'warning'">
                  {{ row.status === 'FINISHED' ? '已完成' : '进行中' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="110">
              <template #default="{ row }">
                <el-button link type="primary" @click="openProgress(detail, row)">更新进度</el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>

        <template v-else>
          <h4 class="card-title section-gap">我的进度</h4>
          <div v-if="myAssignment" class="card card-pad">
            <el-slider v-model="studentProgress" :step="5" show-stops />
            <div style="display: flex; justify-content: space-between; align-items: center; margin-top: 12px">
              <span class="muted">当前 {{ studentProgress }}%</span>
              <el-button type="primary" :loading="progressSaving" @click="saveMyProgress">保存进度</el-button>
            </div>
          </div>
          <el-empty v-else description="该任务还没有分配给你" />
        </template>
      </template>
    </el-drawer>

    <el-dialog v-model="progressVisible" title="更新学生进度" width="480px">
      <el-form label-width="90px">
        <el-form-item label="学生">{{ progressTarget?.userName }}</el-form-item>
        <el-form-item label="进度">
          <el-slider v-model="progressValue" :step="5" show-stops />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="progressVisible = false">取消</el-button>
        <el-button type="primary" :loading="progressSaving" @click="submitProgress">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { DataAnalysis, Monitor, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  assignTask,
  createTask,
  deleteTask,
  finishTask,
  getTask,
  listStudents,
  pageTasks,
  updateTask,
  updateTaskProgress
} from '@/api/tasks'
import { pageClusters } from '@/api/clusters'
import { deleteTaskFile, downloadTaskFile, listTaskFiles, uploadTaskFile } from '@/api/tasks'
import { useAuthStore } from '@/stores/auth'
import type { ClusterVO, Id, TaskDetail, TaskFile, TaskUser, TaskVO, User } from '@/types'
import {
  formatDate,
  modeLabels,
  statusTagType,
  taskStatusLabels
} from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const isStudent = computed(() => auth.role === 'STUDENT')
const loading = ref(false)
const tasks = ref<TaskVO[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const status = ref('')
const clusters = ref<ClusterVO[]>([])

const taskTypes = ['HADOOP', 'SPARK', 'HIVE', 'LINUX', 'CUSTOM']

const formVisible = ref(false)
const editingId = ref<Id | null>(null)
const saving = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({ taskName: '', taskType: 'HADOOP', clusterId: undefined as Id | undefined, taskDesc: '' })
const rules: FormRules = {
  taskName: [{ required: true, message: '请输入任务名称', trigger: 'blur' }],
  taskType: [{ required: true, message: '请选择任务类型', trigger: 'change' }],
  clusterId: [{ required: true, message: '请选择关联集群', trigger: 'change' }]
}

const assignVisible = ref(false)
const assigning = ref(false)
const assignTaskId = ref<Id | null>(null)
const students = ref<User[]>([])
const assignUserIds = ref<Id[]>([])

const detailVisible = ref(false)
const detail = ref<TaskDetail | null>(null)
const taskFiles = ref<TaskFile[]>([])
const fileInput = ref<HTMLInputElement>()
const fileUploading = ref(false)
const studentProgress = ref(0)
const myAssignment = computed<TaskUser | undefined>(() =>
  detail.value?.assignees?.find((item) => item.userId === auth.user?.id)
)

const progressVisible = ref(false)
const progressSaving = ref(false)
const progressTarget = ref<TaskUser | null>(null)
const progressValue = ref(0)

function canManage(row: TaskVO) {
  return auth.hasRole('ADMIN') || (auth.hasRole('TEACHER') && row.creatorId === auth.user?.id)
}

async function load() {
  loading.value = true
  try {
    const result = await pageTasks({
      page: page.value,
      size: size.value,
      keyword: keyword.value || undefined,
      status: status.value || undefined
    })
    tasks.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

async function loadClusters() {
  if (isStudent.value) return
  const result = await pageClusters({ page: 1, size: 100 })
  clusters.value = result.records.filter((item) => item.status !== 'DELETED')
}

async function openCreate() {
  editingId.value = null
  form.taskName = ''
  form.taskType = 'HADOOP'
  form.clusterId = clusters.value[0]?.id
  form.taskDesc = ''
  formVisible.value = true
  await loadClusters()
}

async function openEdit(row: TaskVO) {
  editingId.value = row.id
  form.taskName = row.taskName
  form.taskType = row.taskType
  form.clusterId = row.clusterId
  form.taskDesc = row.taskDesc || ''
  formVisible.value = true
  await loadClusters()
}

async function submitForm() {
  if (!formRef.value) return
  await formRef.value.validate()
  saving.value = true
  try {
    const payload = {
      taskName: form.taskName.trim(),
      taskType: form.taskType,
      clusterId: form.clusterId!,
      taskDesc: form.taskDesc
    }
    if (editingId.value) {
      await updateTask(editingId.value, payload)
    } else {
      await createTask(payload)
    }
    ElMessage.success(editingId.value ? '任务已更新' : '任务已创建')
    formVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function openAssign(row: TaskVO) {
  assignTaskId.value = row.id
  assignVisible.value = true
  students.value = await listStudents()
  const task = await getTask(row.id)
  assignUserIds.value = task.assignees.map((item) => item.userId)
}

async function submitAssign() {
  if (!assignTaskId.value) return
  assigning.value = true
  try {
    await assignTask(assignTaskId.value, assignUserIds.value)
    ElMessage.success('任务分配已保存')
    assignVisible.value = false
    await load()
  } finally {
    assigning.value = false
  }
}

async function finish(row: TaskVO) {
  await ElMessageBox.confirm(`确定结束任务“${row.taskName}”吗？结束后学生将不能继续进入关联集群。`, '结束任务', {
    type: 'warning'
  })
  await finishTask(row.id)
  ElMessage.success('任务已结束')
  await load()
}

async function remove(row: TaskVO) {
  await ElMessageBox.confirm(`确定删除任务“${row.taskName}”吗？`, '删除任务', { type: 'error' })
  await deleteTask(row.id)
  ElMessage.success('任务已删除')
  await load()
}

async function openDetail(row: TaskVO) {
  detail.value = await getTask(row.id)
  taskFiles.value = await listTaskFiles(row.id)
  if (isStudent.value) {
    studentProgress.value = myAssignment.value?.progress || 0
  }
  detailVisible.value = true
}

function goCluster(row: TaskVO | TaskDetail) {
  router.push({ path: '/terminal', query: { clusterId: String(row.clusterId) } })
}

function triggerFileUpload() {
  fileInput.value?.click()
}

async function onFileSelected(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file || !detail.value) return
  fileUploading.value = true
  try {
    await uploadTaskFile(detail.value.id, file)
    taskFiles.value = await listTaskFiles(detail.value.id)
    ElMessage.success('任务资料已上传')
  } finally {
    fileUploading.value = false
    input.value = ''
  }
}

async function downloadFile(file: TaskFile) {
  if (!detail.value) return
  const blob = await downloadTaskFile(detail.value.id, file.id)
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = file.originalName
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}

async function removeFile(file: TaskFile) {
  if (!detail.value) return
  await ElMessageBox.confirm(`确定删除任务资料“${file.originalName}”吗？`, '删除任务资料', { type: 'warning' })
  await deleteTaskFile(detail.value.id, file.id)
  taskFiles.value = await listTaskFiles(detail.value.id)
  ElMessage.success('任务资料已删除')
}

function openProgress(task: TaskDetail, target: TaskUser) {
  progressTarget.value = target
  progressValue.value = target.progress || 0
  progressVisible.value = true
}

async function submitProgress() {
  if (!detail.value || !progressTarget.value) return
  progressSaving.value = true
  try {
    detail.value = await updateTaskProgress(detail.value.id, progressValue.value, progressTarget.value.userId)
    progressVisible.value = false
    ElMessage.success('进度已更新')
    await load()
  } finally {
    progressSaving.value = false
  }
}

async function saveMyProgress() {
  if (!detail.value) return
  progressSaving.value = true
  try {
    detail.value = await updateTaskProgress(detail.value.id, studentProgress.value)
    ElMessage.success('进度已保存')
    await load()
  } finally {
    progressSaving.value = false
  }
}

onMounted(async () => {
  await load()
  await loadClusters()
})
</script>
