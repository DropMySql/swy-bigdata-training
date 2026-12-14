<template>
  <div class="page" v-loading="loading">
    <div class="page-head">
      <div>
        <h2>系统设置</h2>
        <p>管理平台展示名称、终端超时策略和任务默认值。Docker 地址、JWT 密钥等敏感配置只能通过环境变量修改。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
      </div>
    </div>

    <div style="display: grid; grid-template-columns: 1.3fr 1fr; gap: 16px">
      <div class="card card-pad">
        <h3 class="card-title">平台参数</h3>
        <el-form label-width="150px">
          <el-form-item label="平台名称">
            <el-input v-model="form.platformName" maxlength="100" />
          </el-form-item>
          <el-form-item label="终端空闲超时">
            <el-input-number v-model="form.idleMinutes" :min="5" :max="240" :step="5" />
            <span class="muted" style="margin-left: 10px">分钟</span>
          </el-form-item>
          <el-form-item label="单用户终端上限">
            <el-input-number v-model="form.maxSessions" :min="1" :max="20" />
            <span class="muted" style="margin-left: 10px">个并发会话</span>
          </el-form-item>
          <el-form-item label="默认任务类型">
            <el-select v-model="form.defaultTaskType" style="width: 220px">
              <el-option v-for="type in ['HADOOP', 'SPARK', 'HIVE', 'LINUX', 'CUSTOM']" :key="type" :label="type" :value="type" />
            </el-select>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="save">保存设置</el-button>
          </el-form-item>
        </el-form>

        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="以下配置只允许通过后端环境变量设置：DOCKER_HOST、JWT_SECRET、DB_URL、DB_PASSWORD、NGINX_CONTAINER、PUBLIC_HOST。"
        />
      </div>

      <div class="card card-pad">
        <h3 class="card-title">Docker 信息</h3>
        <el-descriptions v-if="docker" :column="1" border>
          <el-descriptions-item label="连接状态">
            <el-tag :type="docker.connected ? 'success' : 'danger'">{{ docker.connected ? '已连接' : '不可用' }}</el-tag>
            <span v-if="docker.error" style="color: #dc2626; margin-left: 8px">{{ docker.error }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="Engine 版本">{{ docker.dockerVersion || '-' }}</el-descriptions-item>
          <el-descriptions-item label="API 版本">{{ docker.apiVersion || '-' }}</el-descriptions-item>
          <el-descriptions-item label="操作系统">{{ docker.os || '-' }} / {{ docker.arch || '-' }}</el-descriptions-item>
          <el-descriptions-item label="内核">{{ docker.kernelVersion || '-' }}</el-descriptions-item>
          <el-descriptions-item label="CPU / 内存">{{ docker.cpus ?? 0 }} 核 / {{ docker.memoryTotalMb ?? 0 }} MB</el-descriptions-item>
          <el-descriptions-item label="镜像 / 容器">{{ docker.images ?? 0 }} / {{ docker.containers ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="存储驱动">{{ docker.storageDriver || '-' }}</el-descriptions-item>
          <el-descriptions-item label="Docker Root"><span class="mono" style="font-size: 12px">{{ docker.dockerRootDir || '-' }}</span></el-descriptions-item>
        </el-descriptions>
        <el-empty v-else description="暂无 Docker 信息" :image-size="70" />
      </div>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <h3 class="card-title">内网 Harbor</h3>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="默认关闭。开启后必须填写 Harbor 地址、项目、用户名和密码，镜像拉取会使用这些凭据。密码使用 AES-GCM 加密存储，不会返回前端。"
        style="margin-bottom: 16px"
      />
      <el-form label-width="130px" style="max-width: 760px">
        <el-form-item label="启用 Harbor">
          <el-switch v-model="harborForm.enabled" active-text="开启" inactive-text="关闭" />
          <span v-if="harbor" class="muted" style="margin-left: 12px; font-size: 12px">
            {{ harbor.registryHost ? 'Registry: ' + harbor.registryHost : '尚未配置 Registry 地址' }}
          </span>
        </el-form-item>
        <el-form-item label="Harbor 地址">
          <el-input v-model="harborForm.url" placeholder="例如 https://harbor.example.com" />
        </el-form-item>
        <el-form-item label="项目">
          <el-input v-model="harborForm.project" placeholder="例如 bigdata" />
        </el-form-item>
        <el-form-item label="用户名">
          <el-input v-model="harborForm.username" autocomplete="off" />
        </el-form-item>
        <el-form-item label="密码">
          <el-input
            v-model="harborForm.password"
            type="password"
            show-password
            autocomplete="new-password"
            :placeholder="harbor?.passwordConfigured ? '已配置，留空表示保持不变' : '请输入 Harbor 密码'"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="harborSaving" @click="saveHarbor">保存 Harbor 配置</el-button>
          <el-button :loading="harborTesting" @click="testHarbor">测试连接</el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <h3 class="card-title">后端运行环境</h3>
      <el-descriptions v-if="system" :column="3" border>
        <el-descriptions-item label="Java">{{ system.javaVersion }} / {{ system.javaVendor }}</el-descriptions-item>
        <el-descriptions-item label="宿主机">{{ system.osName }}</el-descriptions-item>
        <el-descriptions-item label="CPU 核数">{{ system.processors }}</el-descriptions-item>
        <el-descriptions-item label="JVM 最大内存">{{ system.jvmMaxMemoryMb }} MB</el-descriptions-item>
        <el-descriptions-item label="启动时间">{{ formatTimestamp(system.startTime) }}</el-descriptions-item>
        <el-descriptions-item label="运行时长">{{ Math.floor((system.uptimeMs || 0) / 60000) }} 分钟</el-descriptions-item>
      </el-descriptions>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import { getDockerInfo, getSettings, getSystemInfo, updateSettings } from '@/api/settings'
import { getHarborConfig, saveHarborConfig, testHarborConfig } from '@/api/harbor'
import type { HarborConfig } from '@/types'
import type { DockerInfo } from '@/types'
import { formatDate } from '@/utils/format'

const loading = ref(false)
const saving = ref(false)
const docker = ref<DockerInfo | null>(null)
const system = ref<Record<string, any> | null>(null)
const harbor = ref<HarborConfig | null>(null)
const harborSaving = ref(false)
const harborTesting = ref(false)
const harborForm = reactive({
  enabled: false,
  url: '',
  project: '',
  username: '',
  password: ''
})
const form = reactive({
  platformName: '',
  idleMinutes: 30,
  maxSessions: 5,
  defaultTaskType: 'HADOOP'
})

async function load() {
  loading.value = true
  try {
    const [settings, dockerInfo, systemInfo, harborConfig] = await Promise.all([
      getSettings(),
      getDockerInfo(),
      getSystemInfo(),
      getHarborConfig()
    ])
    form.platformName = settings['platform.name'] || '轻量化大数据实训管理系统'
    form.idleMinutes = Number(settings['terminal.idleMinutes'] || 30)
    form.maxSessions = Number(settings['terminal.maxSessionsPerUser'] || 5)
    form.defaultTaskType = settings['task.defaultType'] || 'HADOOP'
    docker.value = dockerInfo
    system.value = systemInfo
    harbor.value = harborConfig
    harborForm.enabled = harborConfig.enabled
    harborForm.url = harborConfig.url || ''
    harborForm.project = harborConfig.project || ''
    harborForm.username = harborConfig.username || ''
    harborForm.password = ''
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    await updateSettings({
      'platform.name': form.platformName,
      'terminal.idleMinutes': String(form.idleMinutes),
      'terminal.maxSessionsPerUser': String(form.maxSessions),
      'task.defaultType': form.defaultTaskType
    })
    ElMessage.success('系统设置已保存')
  } finally {
    saving.value = false
  }
}

function formatTimestamp(value?: number) {
  if (!value) return '-'
  return formatDate(new Date(value).toISOString())
}


async function saveHarbor() {
  harborSaving.value = true
  try {
    harbor.value = await saveHarborConfig({
      enabled: harborForm.enabled,
      url: harborForm.url.trim(),
      project: harborForm.project.trim(),
      username: harborForm.username.trim(),
      password: harborForm.password || undefined
    })
    harborForm.password = ''
    ElMessage.success('Harbor 配置已保存')
  } finally {
    harborSaving.value = false
  }
}

async function testHarbor() {
  harborTesting.value = true
  try {
    const result = await testHarborConfig()
    if (result.success) {
      ElMessage.success(result.message)
    } else {
      ElMessage.warning(result.message)
    }
  } finally {
    harborTesting.value = false
  }
}

onMounted(load)
</script>
