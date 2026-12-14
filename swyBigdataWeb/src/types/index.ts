export type Id = string

export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export interface User {
  id: Id
  username: string
  realName?: string
  email?: string
  phone?: string
  status: number
  roles: string[]
  primaryRole: string
  lastLoginTime?: string
  createTime?: string
}

export interface LoginVO {
  token: string
  tokenType: string
  expiresIn: number
  user: User
}

export interface ImageVO {
  id?: Id
  imageId?: string
  imageName?: string
  imageTag?: string
  repository: string
  tag: string
  reference: string
  resolvedName?: string
  displayName?: string
  purpose?: string
  nodeRole?: string
  clusterMode?: string
  preset?: number
  description?: string
  startupCommand?: string
  defaultHostname?: string | null
  serviceInternalPort?: number | null
  serviceHealthPath?: string | null
  defaultCpu?: number
  defaultMemoryMb?: number
  defaultDiskGb?: number
  size?: number
  sizeText?: string
  imageCreatedAt?: string
  existsStatus?: number
  lastCheckTime?: string
  configured: boolean
  usedByContainers?: string[]
}

export interface ImageDetail extends ImageVO {
  cmd?: string
  entrypoint?: string
  env?: string[]
  labels?: Record<string, string>
  exposedPorts?: string[]
  usedContainerIds?: string[]
  inspectSummary?: string
}

export interface PortMapping {
  containerPort: number
  hostPort?: number | null
  protocol?: string
}

export interface VolumeMapping {
  volumeName: string
  containerPath: string
  readOnly?: boolean
}

export interface EnvItem {
  key: string
  value: string
}

export interface ClusterNodeSpec {
  nodeName: string
  imageName?: string
  imageTag?: string
  role?: string
  cpuLimit?: number
  memoryLimitMb?: number
  startupCommand?: string
  env?: Record<string, string>
  ports?: PortMapping[]
  volumes?: VolumeMapping[]
}

export interface ClusterVO {
  id: Id
  clusterName: string
  clusterCode: string
  mode: string
  status: string
  description?: string
  ownerId: Id
  ownerName?: string
  networkId?: string
  networkName?: string
  nodeCount: number
  runningNodeCount?: number
  cpuLimit?: number
  memoryLimitMb?: number
  diskTotalGb?: number
  imageAliases?: string[]
  sshTrust?: number
  errorMessage?: string
  startTime?: string
  stopTime?: string
  createTime?: string
  updateTime?: string
}

export interface ClusterNode {
  id: Id
  clusterId: Id
  nodeName: string
  hostname?: string
  containerId?: string
  containerName?: string
  imageName: string
  imageTag?: string
  role?: string
  ipAddress?: string
  sshPort?: number
  ports?: PortMapping[]
  env?: Record<string, string>
  volumes?: VolumeMapping[]
  startupCommand?: string
  cpuLimit?: number
  memoryLimitMb?: number
  diskGb?: number
  diskQuotaApplied?: number
  status: string
  liveStatus?: string
  errorMessage?: string
  createTime?: string
  updateTime?: string
}

export interface ServiceBrief {
  id: Id
  serviceName: string
  status: string
  healthStatus: string
  internalPort: number
  hostPort?: number
  proxyUrl?: string
  directUrl?: string
  proxyEnabled: boolean
}

export interface ClusterDetail extends ClusterVO {
  nodes: ClusterNode[]
  services: ServiceBrief[]
  dockerConnected: boolean
  dockerMessage?: string
}

export interface TaskFile {
  id: Id
  taskId: Id
  originalName: string
  contentType?: string
  fileSize: number
  fileSizeText: string
  uploaderName?: string
  createTime?: string
}

export interface TaskVO {
  id: Id
  taskName: string
  taskDesc?: string
  taskType: string
  clusterId: Id
  clusterName?: string
  clusterMode?: string
  creatorId?: Id
  creatorName?: string
  status: string
  progress: number
  assignCount: number
  finishedCount?: number
  startTime?: string
  endTime?: string
  createTime?: string
  updateTime?: string
}

export interface TaskUser {
  id: Id
  userId: Id
  userName: string
  progress: number
  status: string
  assignTime?: string
  finishTime?: string
}

export interface TaskDetail extends TaskVO {
  assignees: TaskUser[]
}

export interface ServiceVO {
  id: Id
  serviceName: string
  imageName: string
  imageTag?: string
  containerId?: string
  containerName?: string
  clusterId?: Id
  clusterIds?: Id[]
  clusterNames?: string[]
  internalPort: number
  hostPort?: number
  accessPath?: string
  healthPath: string
  healthStatus: string
  status: string
  liveStatus?: string
  proxyEnabled: boolean
  proxyUrl?: string
  directUrl?: string
  errorMessage?: string
  env?: Record<string, string>
  volumes?: VolumeMapping[]
  startupCommand?: string
  lastHealthCheck?: string
  createTime?: string
  updateTime?: string
}

export interface ContainerVO {
  id: string
  shortId?: string
  name: string
  image: string
  imageId?: string
  state: string
  status: string
  created?: string
  clusterId?: Id
  nodeId?: Id
  serviceId?: Id
  serviceName?: string | null
  serviceStatus?: string | null
  serviceHealth?: string | null
  proxyUrl?: string | null
  directUrl?: string | null
  nodeName?: string
  managed: boolean
  labels?: Record<string, string>
  ports?: Record<string, string>
  running: boolean
}

export interface ContainerDetail {
  id: string
  name: string
  image: string
  imageId?: string
  state?: string
  status?: string
  created?: string
  startedAt?: string
  finishedAt?: string
  exitCode?: number
  hostname?: string
  networkMode?: string
  ipAddresses?: Record<string, string>
  ports?: Record<string, string>
  env?: string[]
  command?: string[]
  entrypoint?: string[]
  mounts?: Array<Record<string, string>>
  labels?: Record<string, string>
  memoryLimit?: number
  nanoCpus?: number
}

export interface ContainerStats {
  containerId: string
  name: string
  cpuPercent: number
  memoryUsage: number
  memoryLimit: number
  memoryPercent: number
  networkRx: number
  networkTx: number
  blockRead: number
  blockWrite: number
  pids: number
  readAt: string
}

export interface DashboardVO {
  dockerConnected: boolean
  dockerMessage?: string
  dockerVersion?: string
  imageCount: number
  containerTotal: number
  containerRunning: number
  clusterCount: number
  clusterRunning: number
  taskCount: number
  taskRunning: number
  cpuUsage: number
  memoryUsage: number
  memoryUsedMb: number
  memoryTotalMb: number
  diskUsage: number
  diskUsedGb: number
  diskTotalGb: number
  hostOs?: string
  sampledAt: string
}

export interface TerminalNode {
  nodeId: Id
  clusterId: Id
  nodeName: string
  clusterName: string
  clusterMode: string
  role?: string
  status: string
  liveStatus?: string
  containerId?: string
  image?: string
  terminalAllowed: boolean
}

export interface TerminalTicket {
  ticket: string
  expiresIn: number
  wsPath: string
  nodeName: string
  clusterName: string
}

export interface OperationLog {
  id: Id
  userId?: Id
  username?: string
  module?: string
  action?: string
  description?: string
  method?: string
  requestUri?: string
  requestMethod?: string
  requestParams?: string
  ip?: string
  status?: string
  errorMessage?: string
  durationMs?: number
  createTime?: string
}

export interface DockerInfo {
  connected: boolean
  error?: string
  dockerVersion?: string
  apiVersion?: string
  os?: string
  arch?: string
  kernelVersion?: string
  cpus?: number
  memoryTotalMb?: number
  images?: number
  containers?: number
  containersRunning?: number
  containersStopped?: number
  serverVersion?: string
  storageDriver?: string
  dockerRootDir?: string
}

export interface RoleOption {
  code: string
  name: string
  description?: string
}

export interface EnvironmentTool {
  [key: string]: string
}

export interface EnvironmentCheck {
  nodeId: Id
  nodeName: string
  containerId?: string
  running: boolean
  os?: string
  hostname?: string
  error?: string
  tools: EnvironmentTool
  checkedAt: string
}

export interface ClusterEnvironment {
  clusterId: number
  clusterName: string
  checkedAt: string
  nodes: EnvironmentCheck[]
}

export interface NetworkInfo {
  nodeId: Id
  nodeName: string
  containerId?: string
  networkName?: string
  networkId?: string
  ipAddress?: string
  gateway?: string
  macAddress?: string
  aliases?: string[]
  peers: Array<{ nodeId: Id; nodeName: string; ipAddress?: string; hostname?: string }>
}

export interface HarborConfig {
  enabled: boolean
  url?: string
  project?: string
  username?: string
  passwordConfigured: boolean
  registryHost?: string
}

export interface HarborTestResult {
  success: boolean
  message: string
}

export interface HarborPullResult {
  reference: string
  message: string
}

export interface PublicInfo {
  platformName: string
  version: string
  dockerConnected: boolean
}

