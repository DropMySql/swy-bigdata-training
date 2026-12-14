# REST API 与 WebSocket 协议

- Base URL：`http://<host>/api`
- 认证：除登录、健康检查、公共信息外，均需 `Authorization: Bearer <token>`
- 数据格式：`application/json; charset=utf-8`
- ID：所有 `id` / `xxxId` 返回字符串（雪花 ID 精度保护）；请求可以传字符串，Jackson 会转换为 Long。
- 统一响应：

```json
{
  "code": 200,
  "message": "操作成功",
  "data": {}
}
```

错误响应使用对应 HTTP 状态码，并保持同样结构，例如：

```json
{
  "code": 403,
  "message": "无权访问该实训集群",
  "data": null
}
```

分页响应：

```json
{
  "records": [],
  "total": 0,
  "page": 1,
  "size": 10
}
```

## 1. 认证

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| POST | `/auth/login` | 登录，返回 JWT | 公开 |
| GET | `/auth/me` | 当前用户 | 登录 |
| POST | `/auth/password` | 修改自己的密码 | 登录 |
| POST | `/auth/logout` | 前端丢弃 Token（无状态） | 登录 |

登录请求：

```json
{ "username": "admin", "password": "admin123" }
```

登录响应：

```json
{
  "token": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 28800,
  "user": {
    "id": "1",
    "username": "admin",
    "realName": "系统管理员",
    "roles": ["ADMIN"],
    "primaryRole": "ADMIN"
  }
}
```

## 2. 工作台与监控

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/dashboard` | 工作台统计 | 全部登录角色 |
| GET | `/monitor/docker` | Docker 信息 | 管理员/教师 |

`/dashboard` 返回：

```json
{
  "dockerConnected": true,
  "dockerVersion": "26.1.4",
  "imageCount": 12,
  "containerTotal": 12,
  "containerRunning": 9,
  "clusterCount": 2,
  "clusterRunning": 2,
  "taskCount": 1,
  "taskRunning": 1,
  "cpuUsage": 12.3,
  "memoryUsage": 45.6,
  "memoryUsedMb": 7000,
  "memoryTotalMb": 16000,
  "diskUsage": 34.2,
  "diskUsedGb": 120,
  "diskTotalGb": 350,
  "hostOs": "Linux 5.10",
  "sampledAt": "2026-12-14 10:00:00"
}
```

## 3. 镜像

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/images?keyword=&purpose=` | 本地镜像 + 预置配置 | 管理员/教师 |
| GET | `/images/presets?purpose=` | 预置镜像列表 | 管理员/教师 |
| GET | `/images/{id}` | 镜像配置与 Docker 详情 | 管理员/教师 |
| POST | `/images/detect` | 识别本地镜像 | 管理员 |
| PUT | `/images/{id}` | 修改用途/角色/启动命令 | 管理员 |
| POST | `/images/pull` | 拉取镜像 | 管理员 |
| DELETE | `/images/{id}?force=` | 删除镜像（检查引用） | 管理员 |
| DELETE | `/images/local?imageId=&force=` | 删除未纳管本地镜像 | 管理员 |
| POST | `/images/harbor/pull` | 从内网 Harbor 项目拉取 | 管理员 |
| POST | `/images` | 纳管任意本地镜像并设置别名 | 管理员 |

配置请求：

```json
{
  "displayName": "大数据环境镜像 1",
  "imageName": "bigdata1",
  "imageTag": "latest",
  "purpose": "BIGDATA",
  "nodeRole": "MASTER",
  "startupCommand": "/usr/sbin/sshd -D",
  "serviceInternalPort": null,
  "serviceHealthPath": null,
  "description": "按实际镜像配置"
}
```

### 纳管本地镜像

管理员上传/拉取任意本地镜像后，可将其纳管为平台镜像：

```json
{
  "imageName": "gs_province_bigdata12026",
  "imageTag": "latest",
  "displayName": "已部署集群 Master",
  "purpose": "BIGDATA",
  "nodeRole": "MASTER",
  "startupCommand": "/usr/sbin/sshd -D",
  "description": "已部署组件的预装镜像"
}
```

`displayName` 即教师端展示的镜像别名；`purpose`：

- `BIGDATA`：已部署大数据组件，教师创建预装集群时可选
- `PRACTICE`：组件安装练习镜像
- `QUESTION`：可视化镜像，需要同时设置 `serviceInternalPort` 和 `serviceHealthPath`

### Harbor 拉取

请求：

```json
{
  "imageName": "hadoop/base",
  "imageTag": "v1.0",
  "project": "bigdata"
}
```

`imageName` 是项目内相对路径，不要包含 Harbor 地址和项目前缀；`project` 可省略，默认使用系统设置中的项目。

响应：

```json
{
  "reference": "harbor.example.com/bigdata/hadoop/base:v1.0",
  "message": "Harbor 镜像已拉取到本地，请按实际用途在镜像管理中配置"
}
```

Harbor 默认关闭；未开启时接口返回 400。拉取使用 Harbor 配置中的用户名/密码，密码只在后端解密使用，不会返回前端。

## 4. 环境配置

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/environment/presets` | 镜像环境预设列表 | 管理员/教师 |
| PUT | `/environment/presets/{imageId}` | 修改 CPU/内存/磁盘预设 | 管理员 |

请求：

```json
{ "defaultCpu": 2, "defaultMemoryMb": 2048, "defaultDiskGb": 20, "defaultHostname": "master" }
```

范围：CPU 0.1-8、内存 128-16384 MB、磁盘 1-500 GB；`defaultHostname` 可选，最长 63，创建环境时作为容器 hostname。

## 5. 集群

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/clusters?page=&size=&keyword=&status=` | 集群分页 | 全部登录角色（按归属过滤） |
| POST | `/clusters` | 创建集群 | 管理员/教师 |
| GET | `/clusters/{id}` | 详情（含节点、服务） | 有权限用户 |
| PUT | `/clusters/{id}` | 修改名称/描述 | 管理员/负责人 |
| POST | `/clusters/{id}/start` | 启动 | 管理员/负责人 |
| POST | `/clusters/{id}/stop` | 停止 | 管理员/负责人 |
| POST | `/clusters/{id}/restart` | 重启 | 管理员/负责人 |
| POST | `/clusters/{id}/refresh` | 刷新状态 | 有权限用户 |
| DELETE | `/clusters/{id}` | 删除 | 管理员/负责人 |
| GET | `/clusters/{id}/nodes` | 节点列表 | 有权限用户 |
| GET | `/clusters/{id}/nodes/{nodeId}/logs?tail=` | 容器日志 | 有权限用户 |
| GET | `/clusters/{id}/nodes/{nodeId}/stats` | 资源统计 | 有权限用户 |
| GET | `/clusters/{id}/nodes/{nodeId}/network` | 网络信息 | 有权限用户 |
| GET | `/clusters/{id}/environment-check` | 全节点环境检查 | 有权限用户 |
| GET | `/clusters/{id}/nodes/{nodeId}/environment-check` | 单节点环境检查 | 有权限用户 |

创建请求（预装模式）：

```json
{
  "clusterName": "bigdata-lab-01",
  "mode": "PREINSTALLED",
  "description": "预装环境实训",
  "sshTrust": true,
  "nodes": [
    {
      "nodeName": "bigdata1",
      "imageName": "bigdata1",
      "imageTag": "latest",
      "role": "MASTER",
      "cpuLimit": 1,
      "memoryLimitMb": 1024,
      "diskGb": 10,
      "startupCommand": "/usr/sbin/sshd -D",
      "env": { "TZ": "Asia/Shanghai" },
      "ports": [{ "containerPort": 22, "hostPort": 2201, "protocol": "tcp" }],
      "volumes": [{ "volumeName": "data", "containerPath": "/data", "readOnly": false }]
    }
  ]
}
```

练习模式：

```json
{
  "clusterName": "hadoop-practice-01",
  "mode": "PRACTICE",
  "sshTrust": true,
  "nodes": [
    { "nodeName": "master", "cpuLimit": 1, "memoryLimitMb": 1024 },
    { "nodeName": "slave1", "cpuLimit": 1, "memoryLimitMb": 1024 },
    { "nodeName": "slave2", "cpuLimit": 1, "memoryLimitMb": 1024 }
  ]
}
```

练习模式后端固定使用镜像管理中 `purpose=PRACTICE` 且名称为 `master` / `slave1` / `slave2` 的配置；节点名固定。若请求里省略节点，后端自动生成三个节点。

创建失败时接口返回非 2xx，同时数据库保留 `status=ERROR` 的集群记录，节点与网络已按补偿逻辑清理。

环境检查响应示例：

```json
{
  "clusterId": "123",
  "clusterName": "hadoop-practice-01",
  "nodes": [
    {
      "nodeId": "456",
      "nodeName": "master",
      "running": true,
      "os": "CentOS Linux release 7.9.2009 (Core)",
      "hostname": "master",
      "tools": {
        "java": "",
        "hadoop": "",
        "spark-submit": "",
        "ssh": "/usr/bin/ssh",
        "sshd": "/usr/sbin/sshd",
        "sshd:listen": "yes"
      }
    }
  ]
}
```

`tools` 中空字符串表示该命令不存在；`sshd:listen` 为 `yes/no`。

## 6. 容器

仅列出带平台归属标签的容器。

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/containers?page=&size=&keyword=&state=` | 分页 | 管理员/教师（按集群归属过滤） |
| GET | `/containers/{id}` | 详情 | 有权限用户 |
| GET | `/containers/{id}/logs?tail=` | 日志 | 有权限用户 |
| GET | `/containers/{id}/stats` | 资源 | 有权限用户 |
| POST | `/containers/{id}/start` | 启动 | 管理员/负责人 |
| POST | `/containers/{id}/stop` | 停止 | 管理员/负责人 |
| POST | `/containers/{id}/restart` | 重启 | 管理员/负责人 |
| DELETE | `/containers/{id}` | 删除（仅无集群/服务归属的容器） | 管理员/负责人 |

集群节点容器与 question 容器不建议从容器页删除；接口会返回 409，提示通过集群/可视化中心操作。

## 7. 终端

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/terminal/nodes` | 可访问终端节点 | 登录角色，按归属过滤 |
| POST | `/terminal/ticket` | 换取一次性票据 | 登录角色，校验节点权限 |

票据请求：

```json
{ "nodeId": "456" }
```

响应：

```json
{
  "ticket": "1424c263a410464984fe1f0576db2451",
  "expiresIn": 60,
  "wsPath": "/ws/terminal",
  "nodeName": "master",
  "clusterName": "hadoop-practice-01"
}
```

### WebSocket 协议

连接：

```text
ws://<host>/ws/terminal?ticket=<ticket>
```

票据 60 秒有效、一次性消费。服务端还会再次校验用户、集群、节点、容器运行状态。

服务端 -> 客户端（JSON 文本帧）：

```json
{ "type": "ready", "sessionId": "...", "shell": "/bin/bash", "node": "master", "cluster": "hadoop-practice-01" }
{ "type": "output", "data": "..." }
{ "type": "exit", "message": "远程 shell 已退出" }
{ "type": "error", "message": "..." }
{ "type": "timeout", "message": "终端会话已超时" }
{ "type": "pong", "time": 1797215955766 }
```

客户端 -> 服务端：

```json
{ "type": "input", "data": "hostname\n" }
{ "type": "resize", "cols": 120, "rows": 32 }
{ "type": "ping" }
```

限制：

- 单次输入 ≤ 128 KB
- 单用户并发会话默认 5
- 平台总会话默认 50
- 空闲默认 30 分钟
- 最大时长默认 240 分钟

## 8. 实训任务

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/tasks?page=&size=&keyword=&status=` | 任务分页 | 全部登录角色（学生只看分配） |
| POST | `/tasks` | 创建 | 管理员/教师 |
| GET | `/tasks/{id}` | 详情 | 管理员/创建教师/被分配学生 |
| PUT | `/tasks/{id}` | 编辑 | 管理员/创建教师 |
| DELETE | `/tasks/{id}` | 删除（非进行中） | 管理员/创建教师 |
| POST | `/tasks/{id}/assign` | 分配学生 | 管理员/创建教师 |
| POST | `/tasks/{id}/finish` | 结束任务 | 管理员/创建教师 |
| PUT | `/tasks/{id}/progress` | 更新进度 | 学生本人 / 管理员/创建教师 |
| GET | `/tasks/{id}/files` | 任务资料列表 | 任务可见用户 |
| POST | `/tasks/{id}/files` | 上传任务资料，multipart 字段名 `file` | 管理员/创建教师 |
| GET | `/tasks/{id}/files/{fileId}/download` | 下载任务资料 | 任务可见用户 |
| DELETE | `/tasks/{id}/files/{fileId}` | 删除任务资料 | 管理员/创建教师 |

创建：

```json
{
  "taskName": "Hadoop 组件安装与 HDFS 验证",
  "taskDesc": "完成 JDK、Hadoop 安装和 SSH 互信，格式化并启动 HDFS。",
  "taskType": "HADOOP",
  "clusterId": "123"
}
```

分配：

```json
{ "userIds": ["3", "4"] }
```

进度：

```json
{ "progress": 60, "userId": "3" }
```

学生调用时 `userId` 可省略，只能更新自己；教师/管理员省略 `userId` 时更新全部已分配学生。

## 9. 可视化容器

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/services?page=&size=&keyword=&status=` | 分页 | 全部登录角色（按集群归属过滤） |
| POST | `/services` | 创建并部署 | 管理员/教师 |
| GET | `/services/{id}` | 详情 | 有权限用户 |
| PUT | `/services/{id}` | 修改并重建容器 | 管理员/负责人 |
| POST | `/services/{id}/start` | 启动 | 管理员/负责人 |
| POST | `/services/{id}/stop` | 停止 | 管理员/负责人 |
| POST | `/services/{id}/restart` | 重启 | 管理员/负责人 |
| POST | `/services/{id}/health` | 立即健康检查 | 有权限用户 |
| GET | `/services/{id}/logs?tail=` | 日志 | 有权限用户 |
| DELETE | `/services/{id}` | 删除服务 | 管理员/负责人 |

创建：

```json
{
  "serviceName": "question 可视化",
  "imageName": "question",
  "imageTag": "latest",
  "internalPort": 8080,
  "hostPort": 18080,
  "healthPath": "/health",
  "accessPath": "visual/demo",
  "clusterIds": ["123"],
  "env": { "DEMO_MODE": "1" },
  "volumes": []
}
```

`clusterIds` 可以省略或传空数组：创建不绑定集群的可视化容器，创建人写入 `owner_id`。`internalPort` 和 `healthPath` 可以省略，后端使用镜像配置中的 `serviceInternalPort` / `serviceHealthPath`；未配置时返回 400。`hostPort` 可为空，Docker 自动分配。`accessPath` 为空时自动使用 `visual/{id}`。

平台注入容器的集群环境变量：

```text
BIGDATA_CLUSTER_IDS=1,2
BIGDATA_CLUSTER_NAMES=cluster-a,cluster-b
BIGDATA_CLUSTER_NETWORKS=bd-net-1,bd-net-2
BIGDATA_CLUSTERS_JSON=[{"id":1,"name":"cluster-a","mode":"PRACTICE","network":"bd-net-1","nodes":[...]}]
```

## 10. 用户

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/users?page=&size=&keyword=&role=&status=` | 用户分页 | 管理员 |
| POST | `/users` | 创建用户 | 管理员 |
| GET | `/users/{id}` | 用户详情 | 管理员 |
| PUT | `/users/{id}` | 修改用户 | 管理员 |
| DELETE | `/users/{id}` | 删除用户 | 管理员 |
| POST | `/users/{id}/reset-password` | 重置密码 | 管理员 |
| GET | `/users/students?keyword=` | 学生列表（任务分配用） | 管理员/教师 |
| GET | `/users/roles` | 角色选项 | 管理员/教师 |

创建：

```json
{
  "username": "student01",
  "password": "student123",
  "realName": "张三",
  "email": "student01@example.com",
  "phone": "13800000000",
  "status": 1,
  "roles": ["STUDENT"]
}
```

## 11. 操作日志

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/logs?page=&size=&module=&keyword=&status=&startTime=&endTime=` | 日志分页 | 管理员（全部）/教师（本人） |

时间格式：`yyyy-MM-dd HH:mm:ss`。

## 12. 系统设置

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/settings` | 读取设置 | 管理员 |
| PUT | `/settings` | 保存设置 | 管理员 |
| GET | `/settings/system` | JVM/系统信息 | 管理员 |
| GET | `/settings/harbor` | Harbor 配置（不含密码） | 管理员 |
| PUT | `/settings/harbor` | 保存 Harbor 配置 | 管理员 |
| POST | `/settings/harbor/test` | 测试 Harbor 连接 | 管理员 |

保存：

```json
{
  "values": {
    "platform.name": "轻量化大数据实训管理系统",
    "terminal.idleMinutes": "30",
    "terminal.maxSessionsPerUser": "5",
    "task.defaultType": "HADOOP"
  }
}
```

## 13. 公共接口

| 方法 | 路径 | 说明 | 权限 |
| --- | --- | --- | --- |
| GET | `/health` | 数据库/Docker 健康状态 | 公开 |
| GET | `/public/info` | 平台名称、版本、Docker 状态 | 公开 |

Harbor 配置响应：

```json
{
  "enabled": false,
  "url": "https://harbor.example.com",
  "project": "bigdata",
  "username": "robot$bigdata",
  "passwordConfigured": true,
  "registryHost": "harbor.example.com"
}
```

保存时 `password` 留空表示保持原密码不变；密码使用 AES-GCM 加密存储。

`/health` 示例：

```json
{
  "status": "UP",
  "database": true,
  "docker": true,
  "time": "2026-12-14T10:52:38.778"
}
```
