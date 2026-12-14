<template>
  <div class="page" v-loading="loading">
    <div class="page-head">
      <div>
        <h2>工作台</h2>
        <p>{{ greeting }}，这里是平台真实运行状态与实训资源概览。</p>
      </div>
      <div class="page-actions">
        <el-tag :type="data?.dockerConnected ? 'success' : 'danger'" effect="dark" round>
          Docker {{ data?.dockerConnected ? '已连接' : '不可用' }}
        </el-tag>
        <el-button :icon="Refresh" @click="load">刷新</el-button>
      </div>
    </div>

    <el-alert
      v-if="data && !data.dockerConnected"
      type="error"
      show-icon
      :closable="false"
      title="Docker 服务不可用"
      :description="data.dockerMessage || '请检查后端 DOCKER_HOST、Docker Socket 权限或 Docker 服务状态。'"
      class="section-gap"
      style="margin-bottom: 16px"
    />

    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label"><el-icon><Cpu /></el-icon>CPU 使用率</div>
        <div class="stat-value">{{ data?.cpuUsage?.toFixed(1) ?? '0.0' }}%</div>
        <div class="stat-extra">{{ data?.hostOs || '宿主机' }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Coin /></el-icon>内存使用</div>
        <div class="stat-value">{{ data?.memoryUsage?.toFixed(1) ?? '0.0' }}%</div>
        <div class="stat-extra">{{ data?.memoryUsedMb ?? 0 }} / {{ data?.memoryTotalMb ?? 0 }} MB</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><FolderOpened /></el-icon>磁盘使用</div>
        <div class="stat-value">{{ data?.diskUsage?.toFixed(1) ?? '0.0' }}%</div>
        <div class="stat-extra">{{ data?.diskUsedGb ?? 0 }} / {{ data?.diskTotalGb ?? 0 }} GB</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Picture /></el-icon>本地镜像</div>
        <div class="stat-value">{{ data?.imageCount ?? 0 }}</div>
        <div class="stat-extra">Docker Engine {{ data?.dockerVersion || '-' }}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Box /></el-icon>容器</div>
        <div class="stat-value">{{ data?.containerRunning ?? 0 }}<span style="font-size: 15px; color: #64748b"> / {{ data?.containerTotal ?? 0 }}</span></div>
        <div class="stat-extra">运行中 / 全部</div>
      </div>
      <div class="stat-card">
        <div class="stat-label"><el-icon><Grid /></el-icon>实训集群</div>
        <div class="stat-value">{{ data?.clusterCount ?? 0 }}</div>
        <div class="stat-extra">运行中 {{ data?.clusterRunning ?? 0 }} 个</div>
      </div>
      <div v-if="!auth.hasRole('ADMIN')" class="stat-card">
        <div class="stat-label"><el-icon><List /></el-icon>实训任务</div>
        <div class="stat-value">{{ data?.taskCount ?? 0 }}</div>
        <div class="stat-extra">进行中 {{ data?.taskRunning ?? 0 }} 个</div>
      </div>
    </div>

    <div class="resource-grid section-gap" style="margin-top: 16px">
      <div class="card resource-card">
        <div class="resource-head">
          <strong>CPU</strong>
          <span class="muted">{{ data?.cpuUsage?.toFixed(1) ?? 0 }}%</span>
        </div>
        <el-progress :percentage="clamp(data?.cpuUsage)" :stroke-width="10" :show-text="false" color="#2563eb" />
        <div class="stat-extra" style="margin-top: 10px">宿主机 CPU 使用率</div>
      </div>
      <div class="card resource-card">
        <div class="resource-head">
          <strong>内存</strong>
          <span class="muted">{{ data?.memoryUsedMb ?? 0 }} MB / {{ data?.memoryTotalMb ?? 0 }} MB</span>
        </div>
        <el-progress :percentage="clamp(data?.memoryUsage)" :stroke-width="10" :show-text="false" color="#0ea5e9" />
        <div class="stat-extra" style="margin-top: 10px">物理内存使用率</div>
      </div>
      <div class="card resource-card">
        <div class="resource-head">
          <strong>磁盘</strong>
          <span class="muted">{{ data?.diskUsedGb ?? 0 }} GB / {{ data?.diskTotalGb ?? 0 }} GB</span>
        </div>
        <el-progress :percentage="clamp(data?.diskUsage)" :stroke-width="10" :show-text="false" color="#f59e0b" />
        <div class="stat-extra" style="margin-top: 10px">数据盘可用空间</div>
      </div>
    </div>

    <div class="section-gap" style="display: grid; grid-template-columns: 1.15fr 1fr; gap: 16px; margin-top: 16px" v-if="auth.role !== 'STUDENT'">
      <div class="card card-pad">
        <h3 class="card-title">最近集群 <span class="sub">按创建时间</span></h3>
        <el-table :data="recentClusters" size="small" empty-text="暂无集群">
          <el-table-column prop="clusterName" label="集群" min-width="130" show-overflow-tooltip />
          <el-table-column prop="mode" label="模式" width="120">
            <template #default="{ row }">{{ modeLabels[row.mode] || row.mode }}</template>
          </el-table-column>
          <el-table-column prop="status" label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(row.status)">{{ clusterStatusLabels[row.status] || row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="节点" width="80">
            <template #default="{ row }">{{ row.runningNodeCount ?? 0 }}/{{ row.nodeCount }}</template>
          </el-table-column>
          <el-table-column label="操作" width="80">
            <template #default="{ row }">
              <el-button link type="primary" @click="router.push(`/clusters/${row.id}`)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
      <div v-if="!auth.hasRole('ADMIN')" class="card card-pad">
        <h3 class="card-title">最近任务 <span class="sub">按创建时间</span></h3>
        <el-table :data="recentTasks" size="small" empty-text="暂无任务">
          <el-table-column prop="taskName" label="任务" min-width="130" show-overflow-tooltip />
          <el-table-column prop="clusterName" label="集群" min-width="110" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="90">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(row.status)">{{ taskStatusLabels[row.status] || row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="进度" width="100">
            <template #default="{ row }">
              <el-progress :percentage="row.progress || 0" :show-text="false" :stroke-width="6" />
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <div class="card card-pad section-gap" style="margin-top: 16px">
      <h3 class="card-title">快捷操作</h3>
      <div class="page-actions">
        <el-button v-if="auth.hasRole('ADMIN', 'TEACHER')" type="primary" :icon="Plus" @click="router.push('/clusters')">
          创建实训集群
        </el-button>
        <el-button v-if="auth.hasRole('TEACHER')" :icon="List" @click="router.push('/tasks')">创建实训任务</el-button>
        <el-button :icon="Monitor" @click="router.push('/terminal')">打开在线终端</el-button>
        <el-button v-if="auth.hasRole('ADMIN', 'TEACHER')" :icon="DataAnalysis" @click="router.push('/containers')">可视化容器</el-button>
        <el-button v-if="auth.hasRole('ADMIN')" :icon="Setting" @click="router.push('/settings')">系统设置</el-button>
      </div>
    </div>

    <div class="muted" style="margin-top: 14px; font-size: 12px">
      数据采样时间：{{ formatDate(data?.sampledAt) }}，所有指标来自真实后端与 Docker API。
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { DataAnalysis, List, Monitor, Plus, Refresh, Setting } from '@element-plus/icons-vue'
import { getDashboard } from '@/api/dashboard'
import { pageClusters } from '@/api/clusters'
import { pageTasks } from '@/api/tasks'
import { useAuthStore } from '@/stores/auth'
import type { ClusterVO, DashboardVO, TaskVO } from '@/types'
import {
  clusterStatusLabels,
  formatDate,
  modeLabels,
  statusTagType,
  taskStatusLabels
} from '@/utils/format'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(false)
const data = ref<DashboardVO | null>(null)
const recentClusters = ref<ClusterVO[]>([])
const recentTasks = ref<TaskVO[]>([])

const greeting = computed(() => {
  const hour = new Date().getHours()
  if (hour < 6) return '夜深了'
  if (hour < 12) return '上午好'
  if (hour < 18) return '下午好'
  return '晚上好'
})

function clamp(value?: number) {
  return Math.max(0, Math.min(100, Number(value || 0)))
}

async function load() {
  loading.value = true
  try {
    data.value = await getDashboard()
    if (auth.role !== 'STUDENT') {
      const clusters = await pageClusters({ page: 1, size: 5 })
      recentClusters.value = clusters.records
      const tasks = await pageTasks({ page: 1, size: 5 })
      recentTasks.value = tasks.records
    }
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>
