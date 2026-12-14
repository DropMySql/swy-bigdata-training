# 部署与运维

## 1. 部署拓扑

```text
宿主机（Linux + Docker Engine）
├── bigdata-mysql     MySQL 5.7          :3307 -> 3306（可选暴露）
├── bigdata-backend   Spring Boot 2.7    :8080 -> 8080
├── bigdata-nginx     Nginx 1.25         :80 -> 80
├── bigdata-platform  bridge 网络
│   ├── bigdata-backend
│   ├── bigdata-nginx
│   ├── bigdata-mysql
│   └── question-*（运行时创建，同时接入关联集群网络）
└── 实训集群
    ├── bd-net-{clusterId}（每个集群一个专属 bridge 网络）
    ├── bd-c{clusterId}-{node}（实训节点容器）
    └── bd-question-{serviceId}（question 容器）
```

平台容器、网络均带 `com.bigdata.training.*` 标签，用于归属校验。

## 2. 环境要求

| 组件 | 版本/说明 |
| --- | --- |
| Linux | CentOS 7.9 / Ubuntu 20.04+ 均可 |
| Docker Engine | 20.10+，测试使用 26.1.4 |
| Docker Compose | v2（`docker compose`） |
| 内存 | 建议 ≥ 8 GB（3 节点 + question + MySQL） |
| 磁盘 | 建议 ≥ 50 GB（镜像较大） |
| 端口 | 80、8080、3307 可用 |

后端容器需要挂载 `/var/run/docker.sock`。

## 3. 首次部署

### 3.1 准备配置

```bash
cd deploy
cp .env.example .env
vi .env
```

必须修改：

```dotenv
MYSQL_ROOT_PASSWORD=强密码
JWT_SECRET=至少32字节随机字符串
PUBLIC_HOST=宿主机可访问地址，例如 192.168.100.200
```

可选：

```dotenv
HTTP_PORT=80
BACKEND_HOST_PORT=8080
MYSQL_HOST_PORT=3307
QUESTION_HEALTH_HOST=
```

`QUESTION_HEALTH_HOST` 说明：

- Compose 中后端与 question 容器在同一 `bigdata-platform` 网络，通常留空，后端直接访问 `http://<容器IP>:<internalPort>`。
- 如果后端运行在 Docker 外、无法路由到容器 IP，则填写宿主机地址，后端会使用 `http://<host>:<hostPort><healthPath>`。

### 3.2 构建并启动

在**具备 Java 8、Maven、Node.js** 的构建机上：

```bash
cd /path/to/Bigdata
chmod +x deploy/scripts/build.sh
./deploy/scripts/build.sh
```

脚本执行：

```text
mvn clean package -DskipTests
npm ci && npm run build
cp -r swyBigdataWeb/dist/* deploy/nginx/html/
cd deploy
docker compose build
docker compose up -d
等待 /api/health
```

如果只想手动构建：

```bash
cd swyBigdataSystem && mvn clean package -DskipTests
cd ../swyBigdataWeb && npm ci && npm run build
rm -rf ../deploy/nginx/html && mkdir -p ../deploy/nginx/html
cp -r dist/* ../deploy/nginx/html/
cd ../deploy
docker compose build
docker compose up -d
```

### 3.3 验证

```bash
curl -fsS http://127.0.0.1/api/health
curl -fsS http://127.0.0.1/api/public/info
docker compose ps
```

预期：

- `bigdata-mysql` 为 `healthy`
- `bigdata-backend` 为 `Up`
- `bigdata-nginx` 为 `Up`
- `/api/health` 返回 `database: true, docker: true`

访问：

```text
http://<PUBLIC_HOST>/
```

默认账号见 README；登录后立即修改密码。

## 4. 无构建工具链的服务器部署

测试机只装 Docker，可采用"本地构建、上传产物、远程 compose build"的方式：

```bash
# 本地构建
cd swyBigdataSystem && mvn clean package -DskipTests
cd ../swyBigdataWeb && npm run build
rm -rf ../deploy/nginx/html && mkdir -p ../deploy/nginx/html
cp -r dist/* ../deploy/nginx/html/

# 上传
rsync -av --delete \
  --exclude 'node_modules' --exclude '.git' \
  ./swyBigdataSystem/Dockerfile \
  ./swyBigdataSystem/target/swy-bigdata-system.jar \
  ./swyBigdataSystem/src/main/resources/db \
  ./deploy \
  root@192.168.100.200:/root/swyBigdata/

# 远程启动
ssh root@192.168.100.200
cd /root/swyBigdata/deploy
cp .env.example .env && vi .env
docker compose build
docker compose up -d
```

`deploy/nginx/html` 必须存在，否则 Nginx 镜像构建会失败。

## 5. 服务管理

```bash
cd deploy

docker compose ps
docker compose logs -f backend
docker compose logs -f nginx
docker compose logs -f mysql

docker compose restart backend
docker compose stop
docker compose start
docker compose down          # 保留命名卷
docker compose down -v       # 删除 MySQL/Nginx/日志卷（危险）
```

### 升级后端

```bash
cd swyBigdataSystem
mvn clean package -DskipTests
# 上传 target/swy-bigdata-system.jar 到服务器后：
cd /root/swyBigdata/deploy
docker compose build backend
docker compose up -d backend
```

### 升级前端

```bash
cd swyBigdataWeb
npm run build
rm -rf ../deploy/nginx/html && mkdir -p ../deploy/nginx/html
cp -r dist/* ../deploy/nginx/html/
cd /root/swyBigdata/deploy
docker compose build nginx
docker compose up -d nginx
```

Nginx 容器重建不会丢失 `/etc/nginx/question.d` 中的动态配置，因为该目录挂载了命名卷 `swybigdata-question-nginx`。后端启动时会重新生成运行中服务的配置。

## 6. Nginx 说明

- 前端：`/usr/share/nginx/html`，history 路由 `try_files $uri $uri/ /index.html`
- API：`/api/` → `http://backend:8080`（变量 + Docker DNS，避免启动时 backend 未就绪导致 `nginx -t` 失败）
- WebSocket：`/ws/` → `http://backend:8080`，带 Upgrade/Connection 头
- question：include `/etc/nginx/question.d/*.conf`，由后端动态写入
- question 配置包含：
  - `resolver 127.0.0.11` 使用 Docker 内置 DNS
  - `proxy_pass` 使用变量，避免容器重建后 IP 变化
  - WebSocket Upgrade
  - `X-Forwarded-Prefix`
  - 3600s 长连接超时

检查：

```bash
docker exec bigdata-nginx nginx -t
docker exec bigdata-nginx cat /etc/nginx/question.d/question-<id>.conf
```

## 7. 数据库运维

### 初始化

MySQL 容器首次启动会自动执行：

```text
/docker-entrypoint-initdb.d/01-schema.sql
/docker-entrypoint-initdb.d/02-data.sql
```

只会在数据目录为空时执行。

### 已有数据库升级到 v1.1（环境配置中心）

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.1.sql
```

如果使用 Compose 的 MySQL：

```bash
docker cp swyBigdataSystem/src/main/resources/db/migration-v1.1.sql bigdata-mysql:/tmp/migration.sql
docker exec bigdata-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" < /tmp/migration.sql'
```

迁移新增：`bigdata_image.default_cpu/default_memory_mb/default_disk_gb`、`bigdata_cluster_node.disk_gb/disk_quota_applied`。MySQL 5.7 重复执行会提示列已存在，可忽略。

如果数据库已经升级到 v1.1，再执行：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.2.sql
```

v1.2 新增：`bigdata_image.service_internal_port/service_health_path`、`bigdata_service.owner_id/owner_name`。

如果数据库已经升级到 v1.2，再执行：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.3.sql
```

v1.3 新增：`bigdata_image.default_hostname`、`bigdata_task_file` 表。任务资料文件存储在 `backend-uploads` 命名卷 `/app/uploads`。

### 重新初始化（危险）

```bash
cd deploy
docker compose down
docker volume rm swybigdata-mysql-data
docker compose up -d mysql
```

### 备份

```bash
docker exec bigdata-mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers bigdata_training' \
  > backup-$(date +%F).sql
```

### 恢复

```bash
cat backup.sql | docker exec -i bigdata-mysql sh -c \
  'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bigdata_training'
```

## 8. Harbor 与磁盘配额

### Harbor

- 默认关闭。
- 管理员进入“系统设置 → 内网 Harbor”，填写：
  - Harbor 地址，例如 `https://harbor.example.com`
  - 项目，例如 `bigdata`
  - 用户名/密码（建议使用只读机器人账号）
- 保存后点击“测试连接”，调用 Harbor v2 API：
  `GET {url}/api/v2.0/projects/{project}`。
- 在“镜像管理 → 从 Harbor 拉取”输入项目内镜像名（例如 `hadoop/base`）和 Tag。
- 后端使用 Docker Registry 认证拉取，不把密码暴露给前端。
- Harbor 使用内部 CA 时，需要把 CA 加入后端 JVM 信任库（`eclipse-temurin:8-jre-jammy`），否则 TLS 校验会失败。

### 磁盘配额

- 环境配置中心保存每个镜像的 CPU/内存/磁盘预设。
- 创建容器时尝试 Docker `--storage-opt size=NG`。
- 支持该参数的环境：overlay2 + xfs + `pquota`。
- 不支持时（常见 overlay2 + ext4 或未启用 pquota）：
  - 平台自动降级创建；
  - 集群状态仍为 RUNNING；
  - 节点 `disk_quota_applied=0`，详情显示“磁盘配额未强制”；
  - 集群 `errorMessage` 记录警告。
- 需要硬配额时，请使用支持 `pquota` 的 XFS 数据盘，或独立的存储配额方案。

## 9. 磁盘与数据卷

| 卷 | 说明 | 删除集群时 |
| --- | --- | --- |
| `swybigdata-mysql-data` | MySQL 数据 | 不删除 |
| `swybigdata-question-nginx` | question 动态 Nginx 配置 | 不删除 |
| `swybigdata-backend-logs` | 后端日志 | 不删除 |
| `bd-c{clusterId}-{name}` | 集群命名数据卷 | **保留**，避免误删学生数据 |
| `bd-question-{serviceId}-{name}` | question 命名卷 | **保留** |

清理集群数据卷需要管理员手动执行：

```bash
docker volume ls | grep '^local.*bd-c'
docker volume rm bd-c<clusterId>-data
```

不要在平台外删除正在被容器使用的卷。

## 10. 常见问题

### Q1. 后端启动报 Docker 客户端不可用

- 检查 `/var/run/docker.sock` 是否挂载到后端容器。
- 检查后端容器用户是否有 Socket 访问权限。
- `DOCKER_HOST` 默认 `unix:///var/run/docker.sock`。
- 查看 `docker logs bigdata-backend`。

### Q2. Nginx 502 / API 503

- 先 `curl http://127.0.0.1:8080/api/health` 判断后端。
- 再 `docker exec bigdata-nginx nginx -t`。
- 检查 Nginx 与 backend 是否在同一 `bigdata-platform` 网络。

### Q3. question 健康检查 UNHEALTHY

- 确认 `internalPort` 和 `healthPath` 是真实 question 服务的值。
- 进入容器手动测试：

```bash
docker exec -it bd-question-<id> sh
wget -qO- http://127.0.0.1:<internalPort><healthPath>
```

- 如果后端与 question 网络不通，设置 `QUESTION_HEALTH_HOST` 为宿主机地址，并配置 `hostPort`。

### Q4. question 反向代理未生效

- 检查 `bigdata-nginx` 是否存在并在运行。
- 检查 `docker exec bigdata-nginx ls /etc/nginx/question.d`。
- 检查 `/api/services` 返回的 `proxyEnabled` 和 `errorMessage`。
- 常见原因：Nginx 未启动、`nginx -t` 失败、容器名解析失败。

### Q5. 集群创建失败并回滚

- 列表保留 `ERROR` 记录，详情显示原因。
- 常见原因：端口被占用、镜像缺失、内存/CPU 超限、Docker 网络创建失败。
- 回滚会删除已创建容器与专属网络，但保留命名卷；可在列表中删除失败记录。

### Q6. Harbor 测试连接失败

- 检查后端容器能否访问 Harbor 地址（DNS、防火墙、端口）。
- 检查 Harbor 证书是否被 JVM 信任；内部 CA 需要导入。
- 检查项目是否存在、账号是否有项目读取/拉取权限。
- 查看页面提示或后端日志；密码错误会返回 401/403。

### Q7. 终端无法连接

- 确认集群节点 `RUNNING`。
- 确认浏览器 WebSocket 经过 Nginx `/ws/` 转发。
- 检查票据是否过期（60 秒）。
- 检查后端日志 `终端建立失败`、`Does not support hijacking` 等。
- 本项目固定 OkHttp 3.14.9，避免 Spring Boot 管理的 OkHttp 4.x 与 docker-java 3.2.x 不兼容。

## 11. 测试机部署记录

本次开发在 `192.168.100.200`（CentOS 7.9，Docker 26.1.4）完成：

```text
/root/swyBigdata/
├── deploy/
│   ├── .env
│   ├── docker-compose.yml
│   ├── nginx/（含 html 前端产物）
│   └── scripts/
└── swyBigdataSystem/
    ├── Dockerfile
    ├── target/swy-bigdata-system.jar
    └── src/main/resources/db/
```

启动命令：

```bash
cd /root/swyBigdata/deploy
docker compose build
docker compose up -d
```

运行状态：

```text
bigdata-backend   Up   0.0.0.0:8080->8080
bigdata-mysql     Up (healthy) 0.0.0.0:3307->3306
bigdata-nginx     Up   0.0.0.0:80->80
```

实测访问：

- `http://192.168.100.200/` 前端 200
- `http://192.168.100.200/api/health` 200
- `http://192.168.100.200/visual/2132307951134269441/health` 200
- WebSocket 终端输入 `hostname` 返回 `master`

> 测试机上的 Docker TCP `2375` 端口是开发期遗留配置，生产环境应关闭，仅保留 Unix Socket。
