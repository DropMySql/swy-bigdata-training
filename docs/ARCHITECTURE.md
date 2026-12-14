# 架构设计

## 1. 设计目标

- 单体应用、模块化设计，不引入 Kubernetes / 消息队列 / 微服务。
- 所有管理动作连接真实 Docker 与真实数据库。
- Docker SDK 只出现在后端 Docker 模块中。
- 集群创建失败必须能清理 Docker 资源，而不是只回滚数据库。
- 学生只能操作被授权的容器。
- 镜像内部环境不假设，启动方式和组件能力可配置、可检查。

## 2. 逻辑分层

```text
Controller
  ├─ 只做参数校验、权限注解、调用 Service、返回统一 Result
  ├─ 不直接调用 DockerClient
  ▼
Service
  ├─ 业务规则、资源归属校验
  ├─ 集群编排、补偿回滚、任务分配、健康检查
  ├─ 统一调用 DockerService
  ▼
Mapper (MyBatis-Plus)
  ├─ 单表 CRUD
  ├─ 少量自定义 SQL（学生任务分页、任务分配 upsert）
  ▼
MySQL 5.7
```

横切模块：

- `security`：JWT 过滤器、Spring Security 配置、登录用户。
- `log`：`@OpLog` 注解 + AOP + 异步写入。
- `common`：统一响应、异常、校验、JSON、配置。
- `docker`：唯一 Docker SDK 封装。
- `monitor`：宿主机与 Docker 指标。
- `terminal`：票据、WebSocket、Docker Exec。
- `question`：question 容器 + Nginx 动态配置。

## 3. 后端模块职责

| 包 | 职责 |
| --- | --- |
| `common` | `Result`、`PageResult`、`BusinessException`、`GlobalExceptionHandler`、`AppProperties`、`ValidationUtils`、`SecurityUtils` |
| `config` | MyBatis-Plus 分页、Jackson（ID 字符串化）、异步线程池、WebSocket、元数据填充 |
| `security` | `SecurityConfig`、`JwtTokenProvider`、`JwtAuthenticationFilter`、`LoginUser`、401/403 JSON |
| `docker` | `DockerClientProvider`、`DockerService`、`ContainerSpec`、`CommandUtils`、`ExecResult` |
| `image` | 镜像识别、别名解析、用途/角色/启动命令配置、使用检查 |
| `cluster` | 双模式节点准备、网络/容器编排、hosts、SSH 互信、启停、删除、环境检查、补偿回滚 |
| `terminal` | 一次性票据、可访问节点、WebSocket 握手、Docker Exec 交互、会话限制 |
| `task` | 任务 CRUD、分配、进度、结束、学生权限 |
| `question` | question 容器编排、多集群网络、健康检查、Nginx 配置写入/热加载 |
| `environment` | 镜像预设 CPU/内存/磁盘，供集群创建带入 |
| `system.HarborService` | 内网 Harbor 配置、连接测试、带认证的镜像拉取 |
| `container` | 平台容器列表、详情、日志、统计、启停、删除保护 |
| `monitor` | 工作台统计、宿主机 CPU/内存/磁盘、Docker 信息 |
| `log` | 操作日志 AOP、分页、脱敏 |
| `system` | 用户、角色、系统配置、登录服务 |
| `controller` | 所有 REST 入口 |

## 4. 集群创建：Saga + 补偿

数据库事务无法覆盖 Docker 资源，因此集群创建采用"先记录、再编排、失败补偿"的 Saga 思路。

### 4.1 预装模式

```text
1. 校验用户、模式、名称、节点数、资源上下限
2. 根据请求的镜像名/Tag 找到 BIGDATA 镜像配置
3. 解析本地实际镜像（支持 bigdata1 -> bigdata1_images 别名）
4. 预生成 clusterId、nodeId
5. 写入 cluster(status=CREATING) 与 node(status=CREATING)
6. 创建 Docker 网络 bd-net-{clusterId}
7. 逐节点：
   - 创建命名卷
   - 创建容器（hostname、network alias、labels、CPU/内存、端口、卷）
   - 启动
   - 轮询 inspect，确认 running
   - 写入容器 ID / IP
8. 写入 /etc/hosts 节点解析
9. 可选 SSH 互信：
   - master 执行 ssh-keygen
   - 读取公钥/私钥
   - 分发到所有节点
   - master 逐个测试 ssh
10. 更新 cluster=RUNNING
```

### 4.2 练习模式

- 固定 `master` / `slave1` / `slave2` 三个节点。
- 镜像来自 `purpose=PRACTICE` 的配置。
- 节点角色默认 MASTER / WORKER。
- 其余编排与预装模式一致。

### 4.3 失败补偿

任一步失败：

1. 逆序检查已创建的节点容器。
2. 通过 Docker Label `com.bigdata.training.clusterId` 校验归属。
3. `removeContainer(force=true)` 强制删除（包括 Created 状态）。
4. 通过 Label 校验并删除专属网络。
5. 清空节点 `container_id`、集群 `network_id`。
6. 集群标记 `ERROR`，保留错误原因供诊断。
7. 命名数据卷保留，避免误删用户数据。

> 这里不使用 `stopContainer` 作为删除前置步骤，因为 Docker 对已停止容器返回 304；直接强制删除更可靠。

## 5. 删除集群

顺序：

```text
1. 校验管理员/教师负责人
2. 检查是否存在关联 question 服务（primary + join 表）
3. 检查是否存在未结束任务
4. 逐节点 inspect：
   - 校验容器 label clusterId 与当前集群一致
   - 不匹配则跳过并记录日志
   - 匹配则强制删除容器
5. 校验网络 label clusterId 后删除网络
6. 逻辑删除节点记录
7. 逻辑删除集群记录（status=DELETED）
```

只删除本集群创建的资源；其他业务容器不会被误删。命名卷保留。

## 6. 终端架构

### 6.1 票据

```text
JWT 登录
  -> GET /api/terminal/nodes（按角色过滤）
  -> POST /api/terminal/ticket
       - 校验节点、集群、容器运行
       - 生成 60 秒一次性随机 ticket
  -> WebSocket /ws/terminal?ticket=...
       - HandshakeInterceptor 消费 ticket
       - Handler 再次校验用户/集群/节点/容器
       - Docker Exec 创建 TTY
```

票据解决两个问题：

1. 浏览器 WebSocket 不能方便地设置 Authorization Header。
2. 避免把长期 JWT 放在 URL 中，被代理日志记录。

### 6.2 数据流

```text
浏览器 xterm.onData
  -> JSON {type:input,data}
  -> WebSocket
  -> PipedOutputStream
  -> Docker Exec stdin

Docker Exec stdout/stderr Frame
  -> WebSocket JSON {type:output,data}
  -> xterm.write
```

- resize：浏览器 `fit()` 后发送 cols/rows，后端调用 `resizeExecCmd.withSize`。
- 会话管理：`TerminalSessionManager` 维护用户会话数、空闲时间、最大时长。
- 断线：前端提示并允许重连；重连重新申请 ticket。
- 退出：远程 shell 退出或用户关闭标签时关闭 stdin/WebSocket。

### 6.3 并发限制

- 单用户默认 5 个会话（可在系统设置中修改）。
- 平台总默认 50 个。
- 空闲默认 30 分钟。
- 最大时长默认 240 分钟。
- 每次输入最大 128 KB。

## 7. question 与 Nginx

```text
QuestionService
  ├─ 校验 question 镜像（purpose=QUESTION）
  ├─ 校验 clusterIds：管理员可任意，教师只能自己负责的集群
  ├─ 创建容器：
  │    - 接入 bigdata-platform（Nginx 可达）
  │    - 接入每个关联集群的 bd-net-{id}（数据可达）
  │    - 注入 BIGDATA_CLUSTER_* 环境变量
  │    - 暴露 internalPort，可选 hostPort
  ├─ 健康检查：HTTP GET
  ├─ NginxProxyManager：
  │    - 生成 location 配置
  │    - 打包 tar
  │    - Docker copyArchiveToContainerCmd 写入 Nginx 容器
  │    - nginx -t
  │    - nginx -s reload
  └─ 更新 proxyEnabled / healthStatus / errorMessage
```

平台不假设 question 的内部 Web 端口、健康路径、API 协议。所有字段由管理员按真实镜像配置。

多集群关联：

- `bigdata_service.cluster_id` 保存主集群。
- `bigdata_service_cluster` 保存全部关联集群。
- 容器运行时通过 Docker API 连接到每个集群网络。
- 访问权限：用户对任意一个关联集群有权限，即可访问该服务。

## 8. 权限模型

| 资源 | 管理员 | 教师 | 学生 |
| --- | --- | --- | --- |
| 用户管理 | 全部 | 只读学生列表（任务分配） | 无 |
| 镜像管理 | 全部 | 查看 | 无 |
| 集群 | 全部 | 自己创建/负责的 | 任务分配且任务 RUNNING |
| 容器 | 全部平台容器 | 自己集群/服务的容器 | 无 |
| 终端 | 全部节点 | 自己集群节点 | 分配任务关联集群节点 |
| 任务 | 全部 | 自己创建的 | 分配给自己的 |
| question | 全部 | 关联自己集群的服务 | 分配任务关联集群的服务 |
| 日志 | 全部 | 自己的 | 无 |
| 设置 | 全部 | 无 | 无 |

资源校验集中在 `ClusterAccessService`、`TaskService`、`QuestionService`、`ContainerService`，不依赖前端隐藏按钮。

## 9. ID 精度

雪花 ID 是 64 位 Long，超过 JavaScript `Number.MAX_SAFE_INTEGER`。解决方案：

- 数据库仍用 `BIGINT`。
- Jackson `BeanSerializerModifier` 把所有 `id` / `xxxId` 类型的 Long 字段序列化为字符串。
- `ServiceVO.clusterIds` 列表显式 `@JsonSerialize(contentUsing = ToStringSerializer.class)`。
- 前端 TypeScript `Id = string`。
- 请求体中的字符串 ID 由 Jackson 自动转回 Long。

这避免了前端路由、删除、终端票据等场景的 ID 精度丢失。

## 10. Harbor 镜像拉取

```text
管理员在系统设置开启 Harbor
  -> 保存 URL / 项目 / 用户名 / 密码（AES-GCM 加密）
  -> 测试连接：GET {url}/api/v2.0/projects/{project} + Basic Auth
  -> 镜像管理选择“从 Harbor 拉取”
  -> 后端构造 {registryHost}/{project}/{imageName}:{tag}
  -> Docker PullImageCmd.withAuthConfig(AuthConfig)
  -> 拉取完成后重新识别本地镜像
  -> 管理员在镜像管理中绑定用途/角色/启动命令
```

默认关闭；密码不返回前端，JWT_SECRET 变化后需要重新填写。

## 11. 环境配置与磁盘容量

- `bigdata_image` 保存每个镜像的 CPU/内存/磁盘预设。
- 创建集群时 `ClusterService.prepareNode` 使用镜像预设作为默认值，请求中的节点配置可覆盖。
- 节点记录 `disk_gb` 和 `disk_quota_applied`。
- 创建容器时尝试 `HostConfig.withStorageOpt({"size": "NG"})`。
- 如果 Docker 返回 "storage-opt is supported only for overlay over xfs with 'pquota'" 等错误：
  - 自动重试创建，不强制磁盘配额；
  - `disk_quota_applied=0`；
  - 集群 `errorMessage` 记录"磁盘配额未强制"；
  - 不会把未生效的配额标记为成功。
- 支持 `storage-opt size` 的环境（overlay2 + xfs pquota）会记录 `disk_quota_applied=1`。

## 12. 教师端简化与镜像别名

- 集群管理与容器管理合并为一个“容器管理”菜单。
- 管理员/教师使用同一个“新建实训环境”弹窗：填写环境名称，多选环境配置，不再选择模式或逐节点配置。
- 管理员通过镜像配置设置 `displayName`（教师端别名）、用途、节点角色、启动命令、可视化内部端口/健康路径。
- 管理员可以把任意本地镜像纳管为平台镜像。
- 勾选多个普通镜像时，每个镜像生成一个节点；勾选可视化镜像时创建可视化容器；不允许混选。
- 教师提交的 CPU/内存/磁盘/启动命令/端口/环境变量/数据卷在后端被强制忽略，使用管理员预设。

## 13. 可视化容器

- 可视化容器不再单独建页面/页签，统一在“容器管理”中创建。
- 创建时只选择 QUESTION 用途的镜像，内部端口和健康路径由镜像配置预设。
- 支持不关联实训集群：`bigdata_service.cluster_id` 为空，`clusterIds` 为空。
- 创建人写入 `owner_id/owner_name`，无集群时教师按创建人管理。
- 容器列表通过 Docker 标签 `serviceId` 关联服务记录，补充服务名称、健康状态、代理/直连地址。
- 删除容器时同步删除服务记录和 Nginx 配置。
- 旧的可视化服务页面和页签已移除，`/services` 重定向到 `/containers`。

## 14. 任务资料与环境预设

- 任务资料通过 `bigdata_task_file` 记录元数据，文件正文存放在 `UPLOAD_DIR`（Compose 为 `/app/uploads` 命名卷）。
- 上传/删除要求创建教师或管理员；列表/下载要求任务可见权限。
- 文件重命名为 UUID，原始文件名仅用于展示和下载响应头，避免路径穿越。
- 环境配置增加 `default_hostname`，创建节点时替换默认的 node-1 hostname；不设置时仍使用节点名。

## 15. 前端模块合并

- “容器管理”页面同时包含个人实验环境表和平台容器表。
- “新建实训环境”支持多选镜像：普通镜像创建集群，QUESTION 镜像创建不关联集群的可视化容器。
- 容器列表补充可视化服务名称、健康状态、代理/直连地址；删除容器同步删除服务记录和 Nginx 配置。
- `/clusters` 旧路由重定向到 `/containers`；集群详情仍保留 `/clusters/:id`。
- `/services` 旧路由重定向到 `/containers`。

## 16. 镜像识别

```text
遍历 bigdata_image 配置
  -> 先精确匹配 image_name:image_tag
  -> BIGDATA 用途再尝试别名：
       bigdata1_images
       bigdata1_image
       bigdata1images
  -> 写入 resolved_name / image_id / size / exists_status
```

同一个镜像可能被多个 Tag 引用（如 `centos7:ssh` 同时打为 `master/slave1/slave2`）；`referenceForConfig` 会优先使用配置声明的 Tag，避免界面显示成其他仓库名。

## 17. 事务边界

- 用户/角色、任务/分配、服务记录等数据库操作使用 `@Transactional`。
- 集群创建/删除涉及长时间 Docker 操作，不把整个流程包在一个数据库事务里：
  - 每条状态更新独立提交，便于失败后看到进度与错误。
  - 使用补偿逻辑清理 Docker 资源。
- 删除集群的数据库删除在 Docker 清理之后执行；Docker 清理异常会记录日志，不阻塞数据库逻辑删除（但可能留下网络/容器，需要管理员排查）。

## 18. 可扩展点

- 增加新的集群模式：扩展 `ClusterService.prepareNodes`。
- 增加新的实训类型：任务 `taskType` 是字符串，无需改表。
- 增加资源配额：在 `AppProperties.Cluster` 中扩展上下限。
- 接入真实 question：只需在镜像配置/服务配置中填写真实端口和健康路径，无需改后端。
- 多宿主机 Docker：可将 `DOCKER_HOST` 指向远程 Docker API，但需要额外处理网络与存储；当前设计面向单 Docker 宿主机。
