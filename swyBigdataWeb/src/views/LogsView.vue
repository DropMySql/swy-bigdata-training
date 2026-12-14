<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>操作日志</h2>
        <p>记录集群创建、容器操作、任务分配、镜像删除等重要动作。教师仅能查看自己的操作记录。</p>
      </div>
      <div class="page-actions">
        <el-button :icon="Refresh" @click="load">刷新</el-button>
      </div>
    </div>

    <div class="card card-pad">
      <div class="toolbar">
        <el-input v-model="keyword" placeholder="搜索动作、描述、用户名、URI" clearable style="width: 300px" @keyup.enter="search" @clear="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
        <el-select v-model="module" placeholder="全部模块" clearable style="width: 140px" @change="search">
          <el-option v-for="item in modules" :key="item" :label="item" :value="item" />
        </el-select>
        <el-select v-model="status" placeholder="全部结果" clearable style="width: 130px" @change="search">
          <el-option label="成功" value="SUCCESS" />
          <el-option label="失败" value="FAIL" />
        </el-select>
        <el-date-picker
          v-model="range"
          type="datetimerange"
          range-separator="至"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          value-format="YYYY-MM-DD HH:mm:ss"
          style="width: 360px"
          @change="search"
        />
        <el-button :icon="Search" @click="search">查询</el-button>
      </div>

      <el-table :data="logs" v-loading="loading" empty-text="暂无操作日志">
        <el-table-column label="时间" width="160">
          <template #default="{ row }">{{ formatDate(row.createTime) }}</template>
        </el-table-column>
        <el-table-column prop="username" label="用户" width="110" />
        <el-table-column prop="module" label="模块" width="90" />
        <el-table-column prop="action" label="动作" min-width="150" show-overflow-tooltip />
        <el-table-column label="结果" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="statusTagType(row.status)">{{ row.status === 'SUCCESS' ? '成功' : '失败' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="requestMethod" label="方法" width="80" />
        <el-table-column prop="requestUri" label="请求 URI" min-width="180" show-overflow-tooltip />
        <el-table-column prop="ip" label="IP" width="130" />
        <el-table-column label="耗时" width="90">
          <template #default="{ row }">{{ row.durationMs ?? 0 }} ms</template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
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

    <el-drawer v-model="detailVisible" title="日志详情" size="620px">
      <template v-if="detail">
        <el-descriptions :column="1" border>
          <el-descriptions-item label="时间">{{ formatDate(detail.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="用户">{{ detail.username || '-' }}</el-descriptions-item>
          <el-descriptions-item label="模块 / 动作">{{ detail.module }} / {{ detail.action }}</el-descriptions-item>
          <el-descriptions-item label="描述">{{ detail.description || '-' }}</el-descriptions-item>
          <el-descriptions-item label="方法">{{ detail.method || '-' }}</el-descriptions-item>
          <el-descriptions-item label="请求">{{ detail.requestMethod }} {{ detail.requestUri }}</el-descriptions-item>
          <el-descriptions-item label="IP">{{ detail.ip || '-' }}</el-descriptions-item>
          <el-descriptions-item label="结果">
            <el-tag :type="statusTagType(detail.status)">{{ detail.status }}</el-tag>
            <span v-if="detail.errorMessage" style="color: #dc2626; margin-left: 10px">{{ detail.errorMessage }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="耗时">{{ detail.durationMs }} ms</el-descriptions-item>
        </el-descriptions>
        <h4 class="card-title section-gap">请求参数</h4>
        <pre class="log-view">{{ prettyParams }}</pre>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import { pageLogs } from '@/api/logs'
import type { OperationLog } from '@/types'
import { formatDate, statusTagType } from '@/utils/format'

const modules = ['认证', '镜像', '集群', '容器', '任务', '可视化', '用户', '设置']
const loading = ref(false)
const logs = ref<OperationLog[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const keyword = ref('')
const module = ref('')
const status = ref('')
const range = ref<[string, string] | null>(null)

const detailVisible = ref(false)
const detail = ref<OperationLog | null>(null)

const prettyParams = computed(() => {
  if (!detail.value?.requestParams) return '-'
  try {
    return JSON.stringify(JSON.parse(detail.value.requestParams), null, 2)
  } catch {
    return detail.value.requestParams
  }
})

async function load() {
  loading.value = true
  try {
    const result = await pageLogs({
      page: page.value,
      size: size.value,
      keyword: keyword.value || undefined,
      module: module.value || undefined,
      status: status.value || undefined,
      startTime: range.value?.[0],
      endTime: range.value?.[1]
    })
    logs.value = result.records
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.value = 1
  load()
}

function openDetail(row: OperationLog) {
  detail.value = row
  detailVisible.value = true
}

onMounted(load)
</script>
