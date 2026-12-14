# 轻量化大数据实训管理系统

GitHub 仓库：<https://github.com/DropMySql/swy-bigdata-training>

一套独立开发、可真实运行的轻量化大数据实训平台。它不做复杂教学管理，而是把 **Docker 集群编排、Linux 容器终端、大数据组件安装练习、question 可视化服务** 这几件真正有价值的事做好。

- 后端：`swyBigdataSystem`（Java 8 / Spring Boot 2.7 / MyBatis-Plus / Spring Security / JWT / Docker Java / WebSocket）
- 前端：`swyBigdataWeb`（Vue 3 / TypeScript / Vite / Element Plus / Pinia / Vue Router / Axios / xterm.js）
- 数据库：MySQL 5.7 / InnoDB / utf8mb4
- 部署：Docker Engine + Docker Compose + Nginx
- 测试环境：CentOS 7.9 / Docker 26.1.4 / MySQL 5.7.40（`192.168.100.200`）

> 本文档中的所有"已实现"功能都连接真实后端与 Docker API，不使用模拟数据。镜像内部是否安装 Hadoop、Spark、Hive、JDK，平台通过容器内实际命令检查后如实展示，不替镜像"假装"环境。详见 [实际镜像检查结果](#实际镜像检查结果重要)。

![工作台](docs/screenshots/dashboard.png)

## 目录

- [功能范围](#功能范围)
- [系统架构](#系统架构)
- [目录结构](#目录结构)
- [快速启动](#快速启动)
- [Docker Compose 部署](#docker-compose-部署)
- [默认账号](#默认账号)
- [实际镜像检查结果重要](#实际镜像检查结果重要)
- [核心业务流程](#核心业务流程)
- [配置项](#配置项)
- [安全设计](#安全设计)
- [文档索引](#文档索引)
- [已验证的集成测试](#已验证的集成测试)
- [已知边界](#已知边界)

## 功能范围

### 1. 系统工作台

- Docker 服务状态、版本
- 本地镜像数量
- 容器总数 / 运行中数量
- 实训集群数量 / 运行中数量
- 实训任务数量 / 进行中数量
- 宿主机 CPU、内存、磁盘使用率
- 最近集群、最近任务、快捷操作

所有指标通过 `/api/dashboard` 实时获取。

### 2. 镜像管理

- 获取本地全部 Docker 镜像
- 自动识别 7 个预置镜像：`bigdata1/2/3`、`master/slave1/slave2`、`question`
- 兼容实际镜像名（例如测试机上的 `bigdata1_images:latest` 会自动映射到 `bigdata1` 预置项）
- 镜像搜索、详情、大小、Tag、创建时间
- 镜像拉取、删除（删除前检查容器、集群节点、可视化服务引用）
- 支持把任意本地镜像“纳管”，并设置教师端展示的**镜像别名**
- 内网 Harbor 拉取：默认关闭；开启后配置 Harbor 地址、项目、用户名、密码，按项目拉取镜像
- Harbor 密码 AES-GCM 加密存储，不返回前端
- 镜像用途配置（BIGDATA / PRACTICE / QUESTION）
- 可视化镜像预设内部端口、健康检查路径，管理员一次配置，教师创建时直接使用
- 节点角色默认值配置
- **镜像启动命令覆盖**：不同镜像的启动方式不同，平台不假设；可以按实际镜像填写，例如 `/usr/sbin/sshd -D`

### 3. 大数据集群管理（两种模式）

**模式 A：预装大数据环境**

管理员：
1. 输入集群名称、选择预装模式
2. 勾选 bigdata 基础镜像
3. 为每个节点设置节点名、角色（MASTER/WORKER/自定义）
4. 设置每个节点 CPU、内存、磁盘
5. 配置端口映射、环境变量、命名数据卷

教师：
1. 输入集群名称、选择预装模式
2. 勾选带别名的镜像（可多选，每个镜像一个节点）
3. 直接创建；CPU/内存/磁盘/角色/启动命令/端口全部由管理员预设

平台自动创建专属 Docker 网络、容器、主机名、网络别名，启动并检查状态

**模式 B：大数据组件安装练习**

- 固定 `master`、`slave1`、`slave2` 三个节点
- 自动创建专属网络
- 自动配置节点主机名、网络别名和 `/etc/hosts`
- 可选自动配置 SSH 互信（在 master 生成密钥并分发到三个节点）
- 学生进入 master 后可以直接通过 `ssh slave1`、`ssh slave2` 访问其他节点
- 平台不替学生安装 Hadoop/Spark/Hive

**集群生命周期**

- 详情、节点列表、实时状态、IP、端口、资源
- 启动、停止、重启、删除
- 容器日志、资源统计、网络信息
- 节点环境检查（实际执行 `command -v java/hadoop/spark-submit/hive/...` 和 sshd 端口检查）
- 创建失败自动补偿：删除已创建容器、清理专属网络，并在数据库保留 `ERROR` 记录用于诊断
- 删除只操作带有本集群归属标签的容器和网络，命名数据卷保留

![集群详情](docs/screenshots/cluster-detail.png)

### 4. Web 在线终端

- xterm.js + WebSocket + Docker Exec
- 多终端标签页
- 终端尺寸自适应
- 断线提示与重新连接
- 一次性终端票据（不把长期 JWT 放进 WebSocket URL）
- JWT 登录 + 资源权限校验
- 学生只能进入分配给自己的任务所关联的集群节点
- 单用户会话数、平台总会话数、空闲超时、最大时长限制
- 终端 WebSocket 经 Nginx 转发

![在线终端](docs/screenshots/terminal.png)

### 5. 实训任务

- 创建、编辑、删除任务
- 关联实训集群
- 分配学生
- 查看任务详情、学生进度
- 学生更新自己的进度
- 教师/管理员更新指定学生进度
- 查看任务进度（0-100）
- 结束任务（结束后学生失去该集群终端访问权限）

### 6. 可视化容器

- 可视化容器统一归入“容器管理”，不再单独一个模块或页签
- 创建时只需选择管理员预设的可视化镜像，不再手动关联集群
- 内部端口、健康检查路径由管理员在镜像配置中预设
- 容器列表显示“可视化”标识、健康状态和访问地址
- 创建后直接出现在容器列表，可查看日志、资源、启停、删除
- 真实 HTTP 健康检查
- 通过 Nginx 反向代理访问：`/visual/{serviceId}/`
- 平台不假设 question 内部端口或 API 路径，全部由管理员在镜像配置中预设

### 7. 环境配置中心

- 为每个镜像预设 CPU 核心数、内存和磁盘容量
- 创建集群时自动带入镜像预设；管理员可在节点上覆盖，教师不能
- 预设范围：CPU 0.1-8 核、内存 128-16384 MB、磁盘 1-500 GB
- 磁盘容量是否强制生效取决于 Docker 存储驱动；不支持 `storage-opt size` 时自动降级为记录预设，并在集群详情标记"磁盘配额未强制"

### 8. 用户与权限

只有三种角色：

| 角色 | 权限 |
| --- | --- |
| 管理员 | 所有用户、镜像、集群、任务、服务、日志、系统设置 |
| 教师 | 只选择镜像创建自己负责的集群；创建任务、分配学生、查看集群/任务状态、访问集群终端；创建可视化容器 |
| 学生 | 查看分配给自己的任务、进入授权集群终端。可视化容器目前面向管理员/教师 |

JWT 登录认证 + 方法级角色校验 + 资源归属校验。

### 9. 操作日志

- 记录登录、镜像、集群、容器、任务、可视化服务、用户、设置等重要操作
- 记录用户、模块、动作、URI、方法、参数（密码脱敏）、IP、耗时、成功/失败
- 管理员查看全部；教师只看自己的日志
- 异步写入，不阻塞业务请求

## 系统架构

```text
┌─────────────────────────────────────────────────────────────┐
│                         浏览器                               │
│  Vue 3 + TS + Element Plus + xterm.js + Pinia + Router       │
└───────────────┬───────────────────────────────┬─────────────┘
                │ HTTP /api                     │ WebSocket /ws/terminal
                ▼                               ▼
┌─────────────────────────────────────────────────────────────┐
│                     Nginx（静态资源 + 反向代理）              │
│   /            -> 前端 dist                                  │
│   /api/        -> backend:8080                               │
│   /ws/         -> backend:8080（WebSocket Upgrade）          │
│   /visual/{id} -> question-{id}:{internalPort}（动态配置）    │
└───────────────────────────┬─────────────────────────────────┘
                            │
┌───────────────────────────▼─────────────────────────────────┐
│              Spring Boot 模块化单体（Java 8）                │
│  Auth / User / Image / Cluster / Terminal / Task /           │
│  Question / Monitor / Log / Settings / Container /           │
│  Environment / Harbor                                        │
│                                                             │
│  DockerService（唯一 Docker SDK 封装）                       │
│    ├─ 镜像 / 容器 / 网络 / 数据卷                             │
│    ├─ Exec 交互式终端                                        │
│    └─ 资源统计 / 日志 / 健康检查                             │
└───────────────┬───────────────────────────────┬─────────────┘
                │ JDBC                          │ Docker Socket
                ▼                               ▼
        ┌───────────────┐              ┌──────────────────────┐
        │  MySQL 5.7    │              │ Docker Engine         │
        │  bigdata_     │              │  ├─ 实训集群容器       │
        │  training     │              │  ├─ question 容器      │
        └───────────────┘              │  └─ 专属 bridge 网络   │
                                       └──────────────────────┘
```

### 关键设计

- **单体、模块化**：不引入 Kubernetes、消息队列、微服务。
- **Docker 操作统一封装**：`com.bigdata.training.docker.DockerService`，Controller 不直接调用 Docker SDK。
- **集群编排采用"数据库记录 + Docker 资源 + 补偿清理"**：不是只靠数据库事务。
- **终端票据**：JWT -> 一次性 60 秒票据 -> WebSocket，避免长期 Token 出现在 URL/代理日志。
- **雪花 ID 字符串化**：后端把所有 `id / xxxId` 序列化为字符串，避免 JavaScript 超过 `2^53` 精度丢失；前端统一使用字符串 ID。
- **Docker 资源归属标签**：所有平台容器、网络带 `com.bigdata.training.*` 标签；删除前校验标签，避免误删其他业务容器。

## 目录结构

```text
Bigdata/
├── swyBigdataSystem/                  # 后端
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/
│       ├── java/com/bigdata/training/
│       │   ├── common/                # Result、异常、配置、校验
│       │   ├── config/                # MyBatis、Jackson、WebSocket、线程池
│       │   ├── security/              # JWT、Spring Security、LoginUser
│       │   ├── docker/                # Docker Java 统一封装
│       │   ├── image/                 # 镜像识别与配置
│       │   ├── cluster/               # 双模式集群编排、补偿回滚
│       │   ├── terminal/              # 票据、WebSocket、Docker Exec
│       │   ├── task/                  # 实训任务
│       │   ├── question/              # question 服务 + Nginx 代理
│       │   ├── container/             # 容器管理
│       │   ├── environment/           # 环境配置中心（CPU/内存/磁盘预设）
│       │   ├── monitor/               # 工作台、宿主机指标
│       │   ├── log/                   # 操作日志 AOP
│       │   ├── system/                # 用户、设置、Harbor、配置加密
│       │   ├── controller/            # REST API
│       │   ├── entity/dto/vo/
│       │   └── mapper/
│       └── resources/
│           ├── application.yml
│           └── db/schema.sql、data.sql
├── swyBigdataWeb/                     # 前端
│   ├── package.json
│   ├── vite.config.ts
│   └── src/
│       ├── api/                       # Axios 接口封装
│       ├── components/                # NodeEditor、XtermPane
│       ├── layout/                    # 后台布局
│       ├── router/                    # 路由与权限守卫
│       ├── stores/                    # Pinia auth/app
│       ├── types/                     # TypeScript 类型
│       ├── utils/                     # 格式化、状态映射
│       └── views/                     # 11 个业务页面
├── deploy/
│   ├── docker-compose.yml
│   ├── .env.example
│   ├── nginx/                         # Nginx 配置、Dockerfile、前端构建产物
│   ├── question-demo/                 # 仅用于测试的极简 question 镜像
│   └── scripts/                       # 构建、练习镜像打 Tag
├── docs/                              # 架构、API、数据库、部署、测试、安全
└── tools/                             # 开发期 SSH/UI 冒烟测试脚本
```

## 快速启动

### 环境要求

- JDK 8
- Maven 3.6+
- Node.js 18+（测试使用 Node 22）
- MySQL 5.7
- Docker Engine（Linux 推荐；Docker Desktop 也可）
- 可选：Nginx 1.25

### 1. 初始化数据库

```bash
mysql -uroot -p < swyBigdataSystem/src/main/resources/db/schema.sql
mysql -uroot -p < swyBigdataSystem/src/main/resources/db/data.sql
```

数据库名：`bigdata_training`。脚本使用 `utf8mb4`、InnoDB，兼容 MySQL 5.7；不使用 MySQL 8 专有语法。

### 2. 启动后端

```bash
cd swyBigdataSystem
mvn clean package -DskipTests
java -jar target/swy-bigdata-system.jar
```

或通过环境变量覆盖：

```bash
export DB_URL='jdbc:mysql://127.0.0.1:3306/bigdata_training?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true'
export DB_USERNAME=root
export DB_PASSWORD='your-password'
export DOCKER_HOST='unix:///var/run/docker.sock'
export JWT_SECRET='至少32字节的随机字符串，生产环境务必修改'
java -jar target/swy-bigdata-system.jar
```

后端默认 `http://127.0.0.1:8080`。

### 3. 启动前端开发服务器

```bash
cd swyBigdataWeb
npm install
npm run dev
```

访问 `http://127.0.0.1:5173`。Vite 已代理 `/api` 和 `/ws` 到 `127.0.0.1:8080`。

### 4. 生产构建

```bash
cd swyBigdataWeb
npm run build
# dist/ 交给 Nginx，参考 deploy/nginx/
```

## 从 Git 仓库直接拉取部署

仓库中已包含可直接使用的 `swyBigdataSystem/target/swy-bigdata-system.jar` 和 `deploy/nginx/html` 前端产物，因此正式服务器只需要 Docker：

```bash
git clone https://github.com/DropMySql/swy-bigdata-training.git /opt/swybigdata
cd /opt/swybigdata/deploy
cp .env.example .env
vi .env
docker compose up -d --build
```

> 日常开发重新构建 jar/前端后，需要重新 `git add -f swyBigdataSystem/target/swy-bigdata-system.jar` 并提交前端 `deploy/nginx/html`，否则仓库里仍是旧产物。

## Docker Compose 部署

完整步骤见 [docs/DEPLOY.md](docs/DEPLOY.md)。最短路径：

```bash
cd deploy
cp .env.example .env
# 修改 .env 中的数据库密码、JWT_SECRET、PUBLIC_HOST

cd ..
chmod +x deploy/scripts/build.sh
./deploy/scripts/build.sh
```

脚本会：

1. Maven 构建后端 jar
2. npm 构建前端 dist
3. 复制前端到 `deploy/nginx/html`
4. `docker compose build`
5. `docker compose up -d`
6. 等待 `/api/health` 就绪

部署后访问 `http://<宿主机地址>/`。

Compose 包含：

- `bigdata-mysql`：MySQL 5.7，自动执行 `schema.sql` + `data.sql`
- `bigdata-backend`：Spring Boot，挂载 `/var/run/docker.sock`
- `bigdata-nginx`：前端静态资源 + API/WebSocket/question 反向代理
- `bigdata-platform` 网络：后端、Nginx、question 容器共享
- 命名卷：MySQL 数据、Nginx question 配置、后端日志

> 生产环境不要将 Docker Socket 暴露到公网；后端容器需要访问 Socket 才能管理集群。

## 默认账号

| 用户名 | 密码 | 角色 |
| --- | --- | --- |
| `admin` | `admin123` | 管理员 |
| `teacher` | `teacher123` | 教师 |
| `student` | `student123` | 学生 |

登录后请立即修改默认密码。密码使用 BCrypt 存储。

## 实际镜像检查结果（重要）

平台没有假设镜像内部环境。开发测试机（CentOS 7.9）上的实际检查结果如下：

### 1. bigdata1 / bigdata2 / bigdata3

测试机本地镜像实际名称为：

```text
bigdata1_images:latest
bigdata2_images:latest
bigdata3_images:latest
```

平台会自动把 `bigdata1` 预置项解析到 `bigdata1_images:latest`，并在镜像列表中显示实际 `resolvedName`。

实际进入镜像检查：

```bash
docker run --rm --entrypoint /bin/bash bigdata1_images:latest -c \
  'command -v sshd; command -v java; command -v hadoop; command -v spark-submit; command -v hive'
```

结果：

- 有 `/usr/sbin/sshd`
- **没有 JDK / Hadoop / Spark / Hive**
- 默认 `Cmd` 是 `/sbin/init`，在普通非特权容器中 systemd 无法正常启动
- 直接使用镜像默认启动方式时，容器虽然 `Up`，但 SSH 22 端口没有监听

因此平台提供：

- 镜像启动命令覆盖（管理员在镜像配置中填写 `/usr/sbin/sshd -D` 后，集群节点可正常 SSH）
- 节点环境检查（节点详情 → 环境检查）会如实显示 `java`、`hadoop`、`spark-submit`、`hive` 等是否安装
- 不会把"CentOS 7 + SSH"伪装成"预装 Hadoop 环境"

如果后续替换为真正安装好大数据组件的镜像，只需要在镜像管理中重新识别/绑定实际镜像，并按真实启动方式配置，平台无需改代码。

### 2. master / slave1 / slave2

测试机使用已有的 `centos7:ssh` 镜像，通过：

```bash
docker tag centos7:ssh master:latest
docker tag centos7:ssh slave1:latest
docker tag centos7:ssh slave2:latest
```

得到三个练习节点镜像。平台实际检查确认：

- 有 `sshd`
- root 密码已设置
- 容器间 DNS 和 22 端口可达
- 默认启动命令就是 `sshd -D`
- 没有 JDK / Hadoop / Spark / Hive，符合"从零安装练习"的定位

`deploy/scripts/tag-practice-images.sh` 仅用于测试环境打 Tag，不是平台运行必需步骤。

### 3. question

测试机原本没有 question 镜像。仓库提供 `deploy/question-demo/`，这是一个**仅用于集成测试**的极简 Nginx 静态页面 + `/health` 服务，不代表真实 question 实现。

真实 question 镜像接入时：

1. 在镜像管理中识别 `question` 镜像
2. 管理员在镜像配置中预设**内部 Web 端口**和**健康检查路径**，教师创建可视化容器时只需选择镜像
3. 填写**健康检查路径**（必填，例如 `/health` 或 `/api/health`，按真实服务填写）
4. 配置访问前缀、关联集群
5. 平台负责容器部署、健康检查和 Nginx 反向代理

平台不假设 question 的 API 路径和数据协议。

## 核心业务流程

### 创建练习集群

```text
用户输入
  -> 校验模式/节点/CPU/内存/端口/卷
  -> 写入集群与节点记录（CREATING）
  -> 创建专属 Docker 网络 bd-net-{clusterId}
  -> 逐个创建 3 个容器（网络别名 = 节点名）
  -> 启动容器并轮询运行状态
  -> 写入每个节点的 IP
  -> 写入 /etc/hosts 节点解析
  -> 可选：生成 SSH 密钥并分发到所有节点
  -> 更新集群 RUNNING（SSH 警告写入 errorMessage 但状态仍 RUNNING）
  -> 任一步失败：删除已创建容器、移除网络、集群标记 ERROR
```

### 打开终端

```text
浏览器 GET /api/terminal/nodes（JWT）
  -> 选择节点
  -> POST /api/terminal/ticket（JWT + 资源权限）
  -> 获得 60 秒一次性 ticket
  -> WebSocket /ws/terminal?ticket=...
  -> 后端消费 ticket
  -> 再次校验用户、集群、节点、容器运行状态
  -> Docker Exec 创建 TTY shell
  -> 输入/输出双向转发；resize 同步 Docker TTY
  -> 空闲/超时/关闭时清理会话
```

### question 服务与 Nginx

```text
创建 question 容器（平台网络 + 关联集群网络）
  -> 健康检查 http://<containerIp>:<internalPort><healthPath>
  -> 生成 Nginx location 配置
  -> Docker API 写入 Nginx 容器 /etc/nginx/question.d/
  -> nginx -t 校验
  -> nginx -s reload
  -> 浏览器访问 /visual/{serviceId}/
```

Nginx 配置包含 WebSocket Upgrade、`X-Forwarded-Prefix`、长连接超时和 Docker DNS resolver。

## 配置项

### 后端环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_ADDRESS` | `0.0.0.0` | 监听地址；jar 直部署建议 `127.0.0.1` |
| `SERVER_PORT` | `8080` | 后端端口 |
| `DB_URL` | 本机 `bigdata_training` | JDBC URL |
| `DB_USERNAME` | `root` | 数据库用户 |
| `DB_PASSWORD` | `bigdata123` | 数据库密码，生产必改 |
| `JWT_SECRET` | 内置开发值 | 至少 32 字节，生产必改 |
| `JWT_EXPIRES` | `28800` | Token 有效期（秒） |
| `DOCKER_HOST` | `unix:///var/run/docker.sock` | Docker API 地址 |
| `DOCKER_API_VERSION` | `1.41` | Docker API 版本 |
| `NGINX_ENABLED` | `true` | 是否启用 question 反向代理 |
| `NGINX_MODE` | `docker` | `docker`：写 Nginx 容器；`host`：写宿主机目录并 reload |
| `NGINX_CONTAINER` | `bigdata-nginx` | Docker 模式 Nginx 容器名 |
| `NGINX_HOST_CONFIG_DIR` | `/etc/nginx/question.d` | host 模式配置目录 |
| `NGINX_BINARY` | `nginx` | host 模式 nginx 可执行文件 |
| `NGINX_CONFIG_DIR` | `/etc/nginx/question.d` | Nginx 配置目录 |
| `PLATFORM_NETWORK` | `bigdata-platform` | question/Nginx 共享网络 |
| `QUESTION_HEALTH_HOST` | 空 | 后端无法直连容器 IP 时，用宿主机地址做健康检查 |
| `PUBLIC_HOST` | 空 | 生成 question 直连 URL 的宿主机地址 |
| `harbor.enabled` | `false` | Harbor 功能开关（也优先使用系统设置页保存的值） |
| `harbor.url` / `harbor.project` / `harbor.username` | 空 | 内网 Harbor 配置 |
| `harbor.password` | 空 | Harbor 密码（AES-GCM 加密存储） |
| `MONITOR_DISK_PATH` | `/` | 工作台磁盘统计路径；Compose 中为 `/host` |
| `PLATFORM_NAME` | 轻量化大数据实训管理系统 | 平台名称 |
| `LOG_FILE` | `logs/swy-bigdata-system.log` | 日志文件 |

### 镜像配置项

| 字段 | 说明 |
| --- | --- |
| 镜像名称 / Tag | 平台逻辑引用；可由自动识别更新实际 `resolvedName` |
| 用途 | BIGDATA / PRACTICE / QUESTION |
| 默认节点角色 | 例如 MASTER/WORKER；预装模式创建时可覆盖 |
| 启动命令 | 覆盖镜像默认 Cmd；不经过 shell 执行，按参数拆分 |
| 描述 | 说明镜像实际用途 |

## 安全设计

- 浏览器永远不接触 Docker Socket；所有 Docker 操作在后端 `DockerService` 内完成。
- 管理接口全部要求 JWT；角色使用 `@PreAuthorize` 控制。
- 学生访问集群、节点、任务、question 服务都经过归属/任务分配校验。
- 终端使用一次性票据 + JWT 登录 + 集群权限校验 + 容器归属校验。
- 终端会话有单用户上限、平台总上限、空闲超时、最大时长。
- 容器 CPU / 内存受限；默认 `no-new-privileges`；不挂载宿主机目录。
- 数据卷只接受 Docker 命名卷，平台自动加 `bd-{clusterId}-` 前缀；拒绝任意宿主机路径。
- 删除集群前校验容器/网络归属标签，只删除本集群资源；命名数据卷保留。
- 删除镜像前检查容器与平台记录。
- 操作日志对 `password` / `newPassword` / `oldPassword` 参数脱敏。
- 数据库账号、JWT 密钥、Docker 地址通过环境变量注入，不写入前端。
- 建议生产环境：
  - 修改所有默认密码和 `JWT_SECRET`
  - Nginx 配置 HTTPS
  - 不把 `2375` Docker TCP 端口暴露到网络
  - 为后端运行用户配置最小 Docker 权限
  - 定期备份 MySQL 数据卷

更完整的对照见 [docs/SECURITY.md](docs/SECURITY.md)。

## 文档索引

- [架构设计](docs/ARCHITECTURE.md)
- [数据库字段说明](docs/DATABASE.md)
- [REST API 与 WebSocket 协议](docs/API.md)
- [部署与运维](docs/DEPLOY.md)
- [正式服务器部署与迁移](docs/PRODUCTION.md)
- [直接 jar 包部署（宿主机 Nginx）](docs/JAR-DEPLOY.md)
- [集成测试报告](docs/TEST.md)
- [安全设计](docs/SECURITY.md)

## 已验证的集成测试

测试环境：

- CentOS Linux 7.9.2009
- Docker Engine 26.1.4（API 1.45）
- MySQL 5.7.40
- 测试机 `192.168.100.200`

已完成：

- MySQL 5.7 初始化、12 张表、种子数据
- 7 个预置镜像自动识别（含 `bigdata1_images` 别名映射）
- 模式 B 练习集群：3 个 CentOS 容器、专属网络、主机名、DNS、SSH 互信、CPU/内存限制、端口映射、命名卷
- 模式 A 预装集群：3 个 bigdata 容器、可配置角色、启动命令覆盖
- 环境检查：真实显示 `java/hadoop/spark-submit/hive` 缺失，`sshd` 监听
- Web 终端：xterm.js 输入 `hostname` 返回 `master`，学生账号可进入授权集群
- 学生隔离：学生无法访问未分配集群（403）、无法访问镜像/用户管理接口（403）
- question：容器部署、健康检查 `HEALTHY`、直连 18082、Nginx `/visual/{id}/` 反向代理 200
- 任务：创建、分配学生、学生进度更新
- 集群停止/启动
- 镜像删除保护：被集群/服务使用的镜像返回 409
- 创建失败回滚：端口冲突时清理容器与网络，数据库保留 `ERROR` 记录
- Harbor：默认关闭、配置保存/读取、密码加密落库、连接失败提示、关闭状态禁止拉取
- 环境配置：7 个镜像预设读取、修改 CPU/内存/磁盘、创建集群自动带入
- 磁盘配额：当前测试机 overlay2 不支持 `storage-opt size`，平台降级并记录“磁盘配额未强制”，集群仍正常运行
- 容器/可视化合并：容器管理只有一个列表，可视化容器直接勾选镜像创建，不再单独展示或关联集群
- 教师权限：教师创建集群只选镜像；实测提交 8 核/16 GB/500 GB/自定义启动命令，后端最终仍使用管理员预设 1 核/1 GB/10 GB/镜像启动命令
- 前端 Playwright 冒烟：登录、工作台、镜像、集群、创建集群弹窗、任务、终端、容器/可视化、环境配置、用户、日志、设置
- Docker Compose 全栈部署：`bigdata-mysql`、`bigdata-backend`、`bigdata-nginx` 正常运行

![创建集群](docs/screenshots/create-cluster.png)

![环境配置中心](docs/screenshots/environment.png)

![镜像别名与纳管](docs/screenshots/image-register.png)

![教师创建集群](docs/screenshots/teacher-create.png)

![创建可视化容器](docs/screenshots/visual-create.png)


复测方法见 [docs/TEST.md](docs/TEST.md)。

## 已知边界

1. **实际 bigdata 测试镜像没有 JDK/Hadoop/Spark/Hive**：平台如实展示，不自动安装组件。换成真正的预装镜像即可。
2. **question 测试镜像是演示用 Nginx 静态页**：真实 question 需填写内部端口、健康检查路径，数据协议由 question 自己决定。
3. **SSH 互信是可选基础设施**：如果镜像缺少 `ssh-keygen` 或 sshd 未启动，集群仍会启动，但会记录提示；学生仍可通过 Web 终端进入。
4. **命名数据卷在删除集群时保留**：避免误删用户数据；需要手动清理时由管理员操作宿主机 Docker 卷。
5. **磁盘容量是"尽力配额"**：Docker 的 `storage-opt size` 仅在 overlay2 + xfs pquota 等驱动组合下生效；不支持时平台降级创建并明确标记，不能保证宿主机层面的硬配额。
6. **Harbor 连接未在真实 Harbor 实例上回归**：测试机没有 Harbor，已验证默认关闭、配置加密、连接失败处理、关闭状态禁止拉取；真实环境需要管理员填写可访问的 Harbor 地址并信任其 TLS 证书。
7. **集群创建是同步接口**：三节点创建通常几秒到几十秒；前端会显示 loading。失败记录保留在列表，便于排查。
8. **未实现复杂教学功能**：课程、题库、在线考试、资源库等不在范围内。
9. **Docker 权限**：后端需要访问 Docker Socket；这等价于宿主机高权限，生产环境必须限制后端部署边界。

---

如果这个项目对你有帮助，欢迎基于现有模块继续扩展。二次开发时请优先阅读 [架构设计](docs/ARCHITECTURE.md) 和 [数据库字段说明](docs/DATABASE.md)。
