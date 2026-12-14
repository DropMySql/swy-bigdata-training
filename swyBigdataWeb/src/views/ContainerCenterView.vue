<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h2>容器管理</h2>
        <p>平台容器与 question 可视化服务统一管理。可视化服务已归入本页面，通过页签切换。</p>
      </div>
    </div>

    <el-tabs v-model="tab" class="container-center-tabs" @tab-change="onTabChange">
      <el-tab-pane v-if="canContainers" label="容器列表" name="containers">
        <ContainersView embedded />
      </el-tab-pane>
      <el-tab-pane label="可视化服务" name="services">
        <ServicesView embedded />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ContainersView from '@/views/ContainersView.vue'
import ServicesView from '@/views/ServicesView.vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const canContainers = computed(() => auth.hasRole('ADMIN', 'TEACHER'))
const tab = ref('containers')

function onTabChange(value: string) {
  router.replace({ path: '/containers', query: value === 'containers' ? {} : { tab: value } })
}

onMounted(() => {
  const requested = String(route.query.tab || '')
  if (requested === 'services' || !canContainers.value) {
    tab.value = 'services'
  } else {
    tab.value = 'containers'
  }
})
</script>

<style scoped>
.container-center-tabs :deep(.el-tabs__header) {
  margin-bottom: 16px;
}

.container-center-tabs :deep(.el-tabs__content) {
  overflow: visible;
}
</style>
