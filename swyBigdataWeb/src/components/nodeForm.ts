import type { EnvItem, PortMapping, VolumeMapping } from '@/types'

export interface NodeForm {
  nodeName: string
  role: string
  imageName: string
  imageTag: string
  imageRef: string
  cpuLimit: number
  memoryLimitMb: number
  diskGb: number
  startupCommand: string
  ports: PortMapping[]
  volumes: VolumeMapping[]
  envList: EnvItem[]
}
