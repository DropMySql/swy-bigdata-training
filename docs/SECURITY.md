# 安全设计说明

## 1. 安全边界

```text
浏览器（不可信）
  │  JWT / 一次性终端票据
  ▼
Nginx（静态资源、反向代理）
  │  仅暴露 80，转发布后端 8080 与 WebSocket
  ▼
Spring Boot 后端（需要访问 Docker Socket）
  │  角色 + 资源归属校验
  ▼
Docker Engine（宿主机高权限）
```

- **浏览器永远不能直接访问 Docker Socket**。
- Docker 操作只允许在后端 `DockerService` 中发生。
- Controller 不包含 Docker SDK 调用。
- 后端容器挂载 `/var/run/docker.sock`，这是平台能够管理集群的必要条件，也意味着后端容器本身具有宿主机级能力。生产环境必须严格控制后端镜像、部署账号与网络访问。

## 2. 认证与授权

### JWT

- 登录成功后签发 HS256 JWT。
- `JWT_SECRET` 至少 32 字节，生产必须替换默认值。
- Token 默认 8 小时有效。
- 请求头：`Authorization: Bearer <token>`。
- 过滤器每次请求加载用户，检查账号是否被禁用。
- 无状态会话，不创建 HttpSession。
- 401 / 403 返回统一 JSON，不跳转 HTML。

### 角色

- `ADMIN`：全部资源。
- `TEACHER`：仅自己创建的集群、任务、服务。
- `STUDENT`：仅被分配且状态为 `RUNNING` 的任务所关联的资源。

### 资源归属

- 集群：`owner_id`。
- 节点：`cluster_id` 必须匹配。
- 任务：创建人或被分配学生。
- question：`bigdata_service_cluster` 中任一关联集群可访问。
- 容器：Docker Label `com.bigdata.training.clusterId` / `serviceId` 与数据库双重校验。
- 终端：票据 + 用户 + 集群 + 节点 + 容器运行状态五重校验。

前端隐藏菜单只是体验优化，**不能替代后端校验**。

## 3. 终端安全

- 终端连接不使用 URL 中的长期 JWT，而是先通过 JWT 接口换取 60 秒一次性票据。
- 票据消费后立即删除，重放无效。
- WebSocket 握手消费者票据，Handler 再校验权限。
- 单用户和平台总会话数受限，防止资源耗尽。
- 空闲超时和最大时长强制关闭。
- 单次输入 128 KB 限制。
- 后端通过 Docker Exec 创建 TTY，不暴露 Docker API 给浏览器。
- 直接 jar 部署时使用 `NGINX_MODE=host`，后端进程需要写 Nginx 配置并 reload，建议以最小授权账号运行并限制服务器登录。
- 容器内默认 `no-new-privileges`，不挂载宿主机目录，不使用 `--privileged`。

需要注意：学生在容器内是 root，这是大数据安装练习所必需的；平台防止的是"浏览器越权访问 Docker/其他学生容器"，不是把容器内 root 变成普通用户。

## 4. 容器隔离

### 资源限制

- 每个节点必须设置 CPU 与内存。
- CPU 使用 `NanoCPUs`。
- 内存使用 `Memory`（MB -> 字节）。
- 平台设置 CPU/内存上下限和集群总内存上限。

### 权限限制

- 不启用 `privileged`。
- 不挂载 `/var/run/docker.sock` 到学生容器。
- 不挂载宿主机绝对路径。
- 默认 `no-new-privileges:true`。
- 容器使用独立 bridge 网络。
- 容器名、网络名由平台生成，带集群归属标签。

### 数据卷

- 只接受 Docker 命名卷。
- 平台自动添加前缀：`bd-c{clusterId}-{name}` / `bd-question-{serviceId}-{name}`。
- 拒绝 `..`、绝对宿主机路径和非法字符。
- 删除集群/服务时不自动删除命名卷，避免误删学生实训数据。

### 删除保护

- 删除集群前检查容器 label 与 network label。
- 不匹配的容器一律跳过。
- 删除镜像前检查 Docker 容器、集群节点、question 服务引用。
- 删除用户前检查其运行中的集群。
- 删除任务前要求先结束运行中的任务。
- 删除 question 服务前校验容器归属。

## 5. 输入校验

- 集群/节点/服务名称长度限制。
- 节点名只允许字母、数字、下划线、点、中划线，且以字母或数字开头。
- 环境变量名只允许 `[A-Za-z_][A-Za-z0-9_]*`。
- 环境变量值禁止换行，长度限制。
- 数据卷名只允许白名单字符。
- 容器内路径必须是绝对路径，禁止 `..`。
- 端口 1-65535。
- 健康检查路径必须以 `/` 开头，禁止空格。
- 访问前缀禁止 `api`、`ws`、`assets` 等系统保留前缀。
- 启动命令不经过 shell，使用参数拆分器解析，避免命令注入。
- 所有 SQL 使用 MyBatis-Plus 参数绑定；少量 `inSql` 只拼接经过白名单校验的角色/用户 ID。

## 6. 敏感信息

- 数据库密码、JWT 密钥、Docker 地址通过环境变量注入。
- 前端不包含数据库账号、JWT 密钥、Docker Socket 信息。
- 用户密码使用 BCrypt，永不返回。
- 操作日志对 `password`、`oldPassword`、`newPassword` 参数脱敏。
- `sys_config` 保存平台名称、终端超时、任务默认类型等非敏感配置。
- Harbor 密码使用 AES-GCM 加密后存入 `sys_config`，密钥由 `JWT_SECRET` 派生；接口只返回 `passwordConfigured`，不返回密码。
- 修改 `JWT_SECRET` 后，已保存的 Harbor 密码无法解密，需要管理员重新填写。
- Git 忽略 `deploy/.env`、日志、测试凭据。

## 7. 操作审计

通过 `@OpLog` + AOP 记录：

- 用户、角色
- 模块、动作
- 请求方法、URI、参数
- IP
- 成功/失败、错误信息
- 耗时

覆盖：登录、镜像配置/删除/拉取、集群创建/启停/删除、容器操作、任务创建/分配/结束、可视化服务创建/更新/删除、用户管理、系统设置。

教师只能查看自己的日志；管理员查看全部。

## 8. 生产加固建议

1. 修改所有默认密码与 `JWT_SECRET`。
2. Nginx 启用 HTTPS，WebSocket 使用 WSS。
3. 关闭 Docker TCP 2375，仅保留 Unix Socket。
4. 限制 80/8080/3307 的访问来源；MySQL 不应对公网开放。
5. 为后端容器使用独立网络与最小权限；如条件允许，使用 Docker Rootless / User Namespace。
6. 定期更新 Docker Engine、Nginx、JDK、依赖。
7. 定期备份 MySQL 数据卷。
8. 不要把不可信镜像配置为 QUESTION/BIGDATA 用途；管理员应确认镜像来源。
9. 对 question 容器设置资源限制（当前默认 1 CPU / 1024 MB，可按需扩展）。
10. Harbor 使用最小权限机器人账号，只授予指定项目的拉取权限；Harbor 使用 HTTPS，并确保后端 JVM 信任其 CA。
11. 磁盘配额依赖 Docker 存储驱动；如需硬配额，应使用 overlay2 + xfs pquota，或独立的存储配额方案。
12. 生产环境建议把后端日志接入集中日志系统。

## 9. 已知安全边界

- Docker 容器不是强安全沙箱。若镜像本身存在内核/运行时逃逸漏洞，平台无法完全消除风险；平台通过非特权、无 Socket、无宿主机挂载、`no-new-privileges`、资源限制降低风险。
- 后端拥有 Docker Socket，等价于宿主机高权限；必须把后端视为高信任组件。
- question 是外部提供的工作负载，管理员应确认其安全性；平台只负责部署和代理，不审计其内部 API。
- 当前未实现多租户网络隔离到内核级；同一宿主机上的 Docker 网络仍由 Docker 守护进程管理。
