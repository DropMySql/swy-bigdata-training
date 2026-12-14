<template>
  <div class="node-card">
    <div class="node-card-head">
      <el-tag size="small" effect="dark">{{ node.role || 'NODE' }}</el-tag>
      <strong>{{ node.nodeName || '未命名节点' }}</strong>
      <span class="muted mono" style="font-size: 12px">{{ node.imageRef || node.imageName }}</span>
      <span class="spacer" style="flex: 1"></span>
      <el-button v-if="removable" link type="danger" @click="$emit('remove')">移除节点</el-button>
    </div>
    <div class="form-grid-3">
      <el-form-item label="节点名称" :required="true">
        <el-input v-model="node.nodeName" :disabled="fixedName" maxlength="32" placeholder="例如 master" />
      </el-form-item>
      <el-form-item label="节点角色">
        <el-input v-model="node.role" maxlength="32" placeholder="例如 MASTER / WORKER" />
      </el-form-item>
      <el-form-item label="镜像">
        <el-input v-model="node.imageRef" disabled />
      </el-form-item>
      <el-form-item label="CPU 限制">
        <el-input-number v-model="node.cpuLimit" :min="0.1" :max="8" :step="0.1" :precision="1" style="width: 100%" />
      </el-form-item>
      <el-form-item label="内存 (MB)">
        <el-input-number v-model="node.memoryLimitMb" :min="128" :max="16384" :step="128" style="width: 100%" />
      </el-form-item>
      <el-form-item label="磁盘 (GB)">
        <el-input-number v-model="node.diskGb" :min="1" :max="500" :step="1" style="width: 100%" />
      </el-form-item>
      <el-form-item label="启动命令">
        <el-input v-model="node.startupCommand" placeholder="留空使用镜像配置" />
      </el-form-item>
    </div>
    <div class="muted" style="font-size: 12px; margin: -4px 0 10px">
      磁盘容量为预设值，是否强制生效取决于 Docker 存储驱动；集群详情会显示实际配额状态。
    </div>

    <el-collapse>
      <el-collapse-item title="端口、环境变量与数据卷（可选）" name="advanced">
        <div class="adv-box">
          <div class="toolbar" style="margin-bottom: 8px">
            <strong style="font-size: 13px">端口映射</strong>
            <span class="muted" style="font-size: 12px">宿主机端口留空表示不发布；容器端口必填。</span>
            <span class="spacer"></span>
            <el-button size="small" :icon="Plus" @click="addPort">添加端口</el-button>
          </div>
          <div v-for="(port, index) in node.ports" :key="`p-${index}`" class="inline-row">
            <el-input-number v-model="port.containerPort" :min="1" :max="65535" controls-position="right" placeholder="容器端口" />
            <span class="muted">→</span>
            <el-input-number v-model="port.hostPort" :min="0" :max="65535" controls-position="right" placeholder="宿主机端口" />
            <el-select v-model="port.protocol" style="width: 100px">
              <el-option label="TCP" value="tcp" />
              <el-option label="UDP" value="udp" />
            </el-select>
            <el-button link type="danger" @click="node.ports.splice(index, 1)">删除</el-button>
          </div>

          <div class="toolbar" style="margin: 14px 0 8px">
            <strong style="font-size: 13px">环境变量</strong>
            <span class="muted" style="font-size: 12px">仅支持 KEY=VALUE，不能包含换行。</span>
            <span class="spacer"></span>
            <el-button size="small" :icon="Plus" @click="addEnv">添加变量</el-button>
          </div>
          <div v-for="(env, index) in node.envList" :key="`e-${index}`" class="inline-row">
            <el-input v-model="env.key" placeholder="KEY" class="grow" />
            <span class="muted">=</span>
            <el-input v-model="env.value" placeholder="VALUE" class="grow" />
            <el-button link type="danger" @click="node.envList.splice(index, 1)">删除</el-button>
          </div>

          <div class="toolbar" style="margin: 14px 0 8px">
            <strong style="font-size: 13px">数据卷</strong>
            <span class="muted" style="font-size: 12px">仅支持 Docker 命名卷，平台自动加集群前缀，禁止宿主机绝对路径。</span>
            <span class="spacer"></span>
            <el-button size="small" :icon="Plus" @click="addVolume">添加数据卷</el-button>
          </div>
          <div v-for="(volume, index) in node.volumes" :key="`v-${index}`" class="inline-row">
            <el-input v-model="volume.volumeName" placeholder="卷名称，例如 data" style="width: 170px" />
            <el-input v-model="volume.containerPath" placeholder="容器内路径，例如 /data" class="grow" />
            <el-checkbox v-model="volume.readOnly">只读</el-checkbox>
            <el-button link type="danger" @click="node.volumes.splice(index, 1)">删除</el-button>
          </div>
        </div>
      </el-collapse-item>
    </el-collapse>
  </div>
</template>

<script setup lang="ts">
import { Plus } from '@element-plus/icons-vue'
import type { NodeForm } from './nodeForm'

const props = defineProps<{
  node: NodeForm
  removable?: boolean
  fixedName?: boolean
}>()

defineEmits<{ (e: 'remove'): void }>()

function addPort() {
  props.node.ports.push({ containerPort: 22, hostPort: null, protocol: 'tcp' })
}

function addEnv() {
  props.node.envList.push({ key: '', value: '' })
}

function addVolume() {
  props.node.volumes.push({ volumeName: '', containerPath: '', readOnly: false })
}
</script>

<script lang="ts">
export default {
  name: 'NodeEditor'
}
</script>
