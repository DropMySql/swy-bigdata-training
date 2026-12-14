<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>环境配置中心</h2>
        <p>为每个镜像预设创建实训环境时使用的 CPU 核心数、内存、磁盘容量和主机名。新建环境时自动带入，教师不能覆盖。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
      </div>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      title="磁盘容量说明"
      description="Docker 的磁盘配额依赖存储驱动。overlay2 + xfs pquota 可以强制 size；不支持时平台会降级创建，并在集群详情中标记“磁盘配额未强制”，不会伪装成已生效。"
      style="margin-bottom: 16px"
    />

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索镜像名称" clearable style="width: 300px" @keyup.enter="load" @clear="load">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="purpose" placeholder="全部用途" clearable style="width: 160px" @change="load">
          <el-option label="预装大数据" value="BIGDATA" />
          <el-option label="组件安装练习" value="PRACTICE" />
          <el-option label="可视化服务" value="QUESTION" />
        </el-select>
        <el-button :icon="Search" @click="load">查询</el-button>
        <span class="spacer"></span>
        <el-tag effect="plain">CPU 0.1-8 核 · 内存 128-16384 MB · 磁盘 1-500 GB</el-tag>
      </div>

      <el-table :data="filtered" v-loading="loading" empty-text="暂无镜像配置">
        <el-table-column label="镜像" min-width="210">
          <template #default="{ row }">
            <div style="font-weight: 600">{{ row.displayName || row.repository }}</div>
            <div class="mono muted" style="font-size: 12px">{{ row.reference }}</div>
          </template>
        </el-table-column>
        <el-table-column label="用途" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.purpose === 'BIGDATA' ? 'primary' : row.purpose === 'PRACTICE' ? 'success' : 'warning'">
              {{ purposeLabels[row.purpose] || row.purpose }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="预设主机名" width="150">
          <template #default="{ row }">
            <el-input v-model="row.defaultHostname" maxlength="63" placeholder="如 master" />
          </template>
        </el-table-column>
        <el-table-column label="CPU 预设（核）" width="160">
          <template #default="{ row }">
            <el-input-number v-model="row.defaultCpu" :min="0.1" :max="8" :step="0.1" :precision="1" controls-position="right" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="内存预设（MB）" width="160">
          <template #default="{ row }">
            <el-input-number v-model="row.defaultMemoryMb" :min="128" :max="16384" :step="128" controls-position="right" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="磁盘预设（GB）" width="160">
          <template #default="{ row }">
            <el-input-number v-model="row.defaultDiskGb" :min="1" :max="500" controls-position="right" style="width: 100%" />
          </template>
        </el-table-column>
        <el-table-column label="本地镜像" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="row.existsStatus === 1 ? 'success' : 'danger'">
              {{ row.existsStatus === 1 ? '存在' : '缺失' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" :loading="savingId === row.id" @click="save(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, Search } from '@element-plus/icons-vue'
import { getEnvironmentPresets, updateEnvironmentPreset } from '@/api/environment'
import type { ImageVO } from '@/types'
import { purposeLabels } from '@/utils/format'

const loading = ref(false)
const images = ref<ImageVO[]>([])
const keyword = ref('')
const purpose = ref('')
const savingId = ref<string | null>(null)

const filtered = computed(() =>
  images.value.filter((item) => {
    if (purpose.value && item.purpose !== purpose.value) return false
    if (keyword.value) {
      const key = keyword.value.toLowerCase()
      return (item.displayName || '').toLowerCase().includes(key)
        || item.reference.toLowerCase().includes(key)
        || item.repository.toLowerCase().includes(key)
    }
    return true
  })
)

async function load() {
  loading.value = true
  try {
    images.value = await getEnvironmentPresets()
  } finally {
    loading.value = false
  }
}

async function save(row: ImageVO) {
  if (!row.id) return
  savingId.value = row.id
  try {
    await updateEnvironmentPreset(row.id, {
      defaultCpu: Number(row.defaultCpu ?? 1),
      defaultMemoryMb: Number(row.defaultMemoryMb ?? 1024),
      defaultDiskGb: Number(row.defaultDiskGb ?? 10),
      defaultHostname: row.defaultHostname || ''
    })
    ElMessage.success(`已保存 ${row.displayName || row.reference} 的环境预设`)
  } finally {
    savingId.value = null
  }
}

onMounted(load)
</script>
