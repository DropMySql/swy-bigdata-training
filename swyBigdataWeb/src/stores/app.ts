import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getPublicInfo } from '@/api/public'

export const useAppStore = defineStore('app', () => {
  const collapsed = ref(false)
  const platformName = ref('轻量化大数据实训管理系统')
  const version = ref('1.0.0')
  const dockerConnected = ref(false)

  function toggleSidebar() {
    collapsed.value = !collapsed.value
  }

  async function loadPublicInfo() {
    try {
      const info = await getPublicInfo()
      platformName.value = info.platformName || platformName.value
      version.value = info.version || version.value
      dockerConnected.value = info.dockerConnected
    } catch {
      // 公共信息失败不影响登录
    }
  }

  return { collapsed, platformName, version, dockerConnected, toggleSidebar, loadPublicInfo }
})
