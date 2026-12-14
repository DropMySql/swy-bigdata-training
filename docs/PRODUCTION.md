# 正式服务器部署与迁移指南

本文面向**正式服务器**部署。开发测试机 `192.168.100.200` 上的容器、网络、容器 ID **不能直接搬到新服务器**；可以迁移数据库中的用户/配置，但集群和 question 服务建议在新服务器上重新创建。

> 如果希望后端直接以 jar 运行、Nginx 装在宿主机，不走后端容器，请看 [JAR-DEPLOY.md](JAR-DEPLOY.md)。

## 1. 部署方式选择

### 方式 A：在正式服务器上构建（推荐有 Java/Node 工具链）

服务器需要 JDK 8、Maven、Node.js 18+。

```bash
# 上传整个 Bigdata 目录到服务器
cd /opt/swybigdata
chmod +x deploy/scripts/build.sh
./deploy/scripts/build.sh
```

### 方式 B：构建机生成发布包，正式服务器只装 Docker（推荐生产）

在开发/构建机执行：

```bash
cd /path/to/Bigdata

# 1. 构建后端
cd swyBigdataSystem
mvn clean package -DskipTests

# 2. 构建前端
cd ../swyBigdataWeb
npm ci
npm run build

# 3. 复制前端到 Nginx 构建上下文
rm -rf ../deploy/nginx/html
mkdir -p ../deploy/nginx/html
cp -r dist/* ../deploy/nginx/html/

# 4. 生成发布包
cd ..
chmod +x deploy/scripts/package-release.sh
./deploy/scripts/package-release.sh
```

生成：

```text
release/swybigdata-release-YYYYmmdd-HHMMSS.tar.gz
```

上传到正式服务器：

```bash
scp release/swybigdata-release-*.tar.gz root@<正式服务器IP>:/opt/
ssh root@<正式服务器IP>
mkdir -p /opt/swybigdata
tar -xzf /opt/swybigdata-release-*.tar.gz -C /opt/swybigdata
```

发布包内含：

```text
README.md
docs/
deploy/
  docker-compose.yml
  .env.example
  nginx/（含已构建前端）
  scripts/
swyBigdataSystem/
  Dockerfile
  target/swy-bigdata-system.jar
  src/main/resources/db/
  certs/
```

正式服务器**不需要**安装 Java、Maven、Node，只需要 Docker Engine + Docker Compose。

## 2. 正式服务器要求

| 项目 | 建议 |
| --- | --- |
| 操作系统 | CentOS 7.9 / Rocky 8 / Ubuntu 20.04+ |
| Docker | 20.10+，推荐 24+ |
| Docker Compose | v2（`docker compose`） |
| CPU | ≥ 4 核 |
| 内存 | ≥ 8 GB（3 节点 + MySQL + question 建议 16 GB） |
| 磁盘 | ≥ 50 GB，镜像和命名卷会持续增长 |
| 端口 | 80/443 对外；8080/3307 保持仅本机 |
| Docker Socket | `/var/run/docker.sock` 可访问 |

检查：

```bash
docker version
docker compose version
docker info
```

## 3. 正式服务器初始化

### 3.1 目录

```bash
mkdir -p /opt/swybigdata
cd /opt/swybigdata
# 解压发布包
tar -xzf /opt/swybigdata-release-*.tar.gz -C /opt/swybigdata
ls -la
```

### 3.2 配置 `.env`

```bash
cd /opt/swybigdata/deploy
cp .env.example .env
vi .env
```

必须修改：

```dotenv
MYSQL_ROOT_PASSWORD=强随机密码
JWT_SECRET=至少32字节随机字符串
PUBLIC_HOST=正式域名或IP
```

生成 JWT 密钥：

```bash
openssl rand -base64 48
```

注意：

- `PUBLIC_HOST` **只填主机名或 IP，不要带 `http://` 或 `https://`**，例如 `training.example.com`。
- `HTTP_PORT` 默认 80。如果正式机已有 Nginx 占用 80，改成 8081，再由宿主机 Nginx 反向代理（见第 8 节）。
- `MYSQL_HOST_PORT` 和 `BACKEND_HOST_PORT` 默认只绑定 `127.0.0.1`，不要改成 `0.0.0.0` 暴露数据库/后端。
- 如果通过域名 + HTTPS 访问，Nginx 对外是 443，容器内仍是 80；`PUBLIC_HOST` 填域名即可。

### 3.3 防火墙 / SELinux

firewalld：

```bash
firewall-cmd --permanent --add-service=http
firewall-cmd --permanent --add-service=https
firewall-cmd --reload
```

CentOS 7 SELinux 通常不需要关闭。若遇到宿主机 Nginx 无法访问后端端口，再检查：

```bash
getenforce
ausearch -m avc -ts recent
```

不要为了省事直接 `setenforce 0`，应先确认具体拒绝项。

Docker Socket：

```bash
ls -l /var/run/docker.sock
docker info | head
```

后端容器以 root 运行并挂载 Socket；这是管理集群的必要条件，正式环境要限制服务器登录权限。

### 3.4 可选：Harbor 内部 CA

如果 Harbor 使用公司内部 CA：

```bash
# 在构建机上
cp harbor-ca.crt swyBigdataSystem/certs/harbor-ca.crt
cd swyBigdataSystem
mvn clean package -DskipTests
# 重新生成发布包
cd ..
./deploy/scripts/package-release.sh
```

`Dockerfile` 会把 `certs/*.crt` 导入后端 JVM 信任库，然后后端即可通过 HTTPS 访问 Harbor。

如果已经部署完成才拿到 CA，最干净的做法是重新构建 backend 镜像并重启：

```bash
# 把 CA 放到发布包源码的 swyBigdataSystem/certs/
cd /opt/swybigdata/deploy
docker compose build backend
docker compose up -d backend
```

## 4. 启动

```bash
cd /opt/swybigdata/deploy
docker compose up -d --build
```

首次启动会：

1. 创建 `bigdata-platform` 网络
2. 创建 MySQL 数据卷并执行 `schema.sql` + `data.sql`
3. 启动后端
4. 启动 Nginx
5. 初始化 12 张表、3 个默认用户、7 个预置镜像配置

查看状态：

```bash
docker compose ps
docker compose logs -f backend
docker compose logs -f nginx
```

验证：

```bash
curl -fsS http://127.0.0.1/api/health
curl -fsS http://127.0.0.1/api/public/info
```

预期：

```json
{"status":"UP","database":true,"docker":true}
```

浏览器访问：

```text
http://<正式服务器IP或域名>/
```

默认账号：

```text
admin / admin123
teacher / teacher123
student / student123
```

**上线后立即修改所有默认密码。**

## 5. 首次使用配置

### 5.1 镜像准备（重要）

正式服务器必须本地存在集群/可视化所需的 Docker 镜像。可以从测试机导出：

```bash
# 测试机
docker save \
  bigdata1_images:latest bigdata2_images:latest bigdata3_images:latest \
  master:latest slave1:latest slave2:latest question:latest \
  | gzip > /root/swybigdata-images.tar.gz

scp /root/swybigdata-images.tar.gz root@<正式服务器>:/opt/

# 正式服务器
docker load < /opt/swybigdata-images.tar.gz
docker images | grep -E 'bigdata|master|slave|question'
```

或者把镜像推送到内网 Harbor，在平台“镜像管理 → 从 Harbor 拉取”按项目拉取。

> 导出/导入的是镜像层，不包含运行中的容器。容器、网络在正式服务器上重新创建。

1. 登录管理员。
2. **镜像管理 → 识别本地镜像**：
   - 如果正式服务器的镜像名与测试机不同，按实际镜像名/Tag 修改预置配置。
   - 对 bigdata 镜像配置实际启动命令（测试机是 `/usr/sbin/sshd -D`）。
3. **环境配置**：设置每个镜像的默认 CPU/内存/磁盘。
4. **容器管理 → 新建实训环境**：填写环境名称并多选镜像，验证节点网络、SSH、终端。
5. **系统设置 → 内网 Harbor**：
   - 默认关闭。
   - 需要时开启并填写地址/项目/账号/密码。
   - 点“测试连接”。
6. **可视化容器**：进入“容器管理 → 创建可视化容器”，选择管理员预设的可视化镜像；内部端口/健康路径由管理员在镜像配置中预设。
7. 教师/学生账号按实际需要创建或修改。

## 6. 从测试机迁移数据（可选，谨慎）

### 6.1 不能迁移什么

以下资源与 Docker 宿主机强绑定，**不要直接迁移**：

- 容器 ID、容器本身
- Docker 网络
- 容器 IP
- `/var/lib/docker` 数据
- 集群/节点记录中指向旧容器的 `container_id`
- question 容器和 Nginx 动态配置

把旧数据库直接恢复后，旧集群记录在新服务器上通常显示“容器丢失”。因此迁移后要清理环境相关记录，重新创建集群。

### 6.2 导出测试机数据库

```bash
# 在测试机执行
docker exec bigdata-mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers --databases bigdata_training' \
  > /root/swybigdata-test.sql

scp /root/swybigdata-test.sql root@<正式服务器>:/opt/swybigdata-test.sql
```

### 6.3 在正式服务器恢复

先只启动 MySQL：

```bash
cd /opt/swybigdata/deploy
docker compose up -d mysql
```

重建数据库并导入：

```bash
docker exec bigdata-mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "DROP DATABASE IF EXISTS bigdata_training; CREATE DATABASE bigdata_training DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"'

docker exec -i bigdata-mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bigdata_training' < /opt/swybigdata-test.sql
```

### 6.4 清理宿主机相关数据

在正式服务器执行：

```bash
docker exec -i bigdata-mysql sh -c 'exec mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bigdata_training' <<'SQL'
-- 删除与旧 Docker 宿主机绑定的环境和历史
DELETE FROM bigdata_service_cluster;
DELETE FROM bigdata_service;
DELETE FROM bigdata_task_user;
DELETE FROM bigdata_task;
DELETE FROM bigdata_cluster_node;
DELETE FROM bigdata_cluster;
DELETE FROM bigdata_operation_log;

-- 镜像配置保留用途/角色/启动命令/环境预设，清空本地识别结果，启动后重新识别
UPDATE bigdata_image
SET image_id = NULL,
    resolved_name = NULL,
    exists_status = 0,
    size = 0,
    last_check_time = NULL;

-- Harbor 密码使用测试机 JWT_SECRET 加密，换服务器后必须清空并重新填写
UPDATE sys_config SET config_value = 'false' WHERE config_key = 'harbor.enabled';
UPDATE sys_config SET config_value = '' WHERE config_key IN
  ('harbor.url', 'harbor.project', 'harbor.username', 'harbor.password');
SQL
```

然后启动后端：

```bash
docker compose up -d backend nginx
```

登录后：

1. 重新识别镜像
2. 重新配置 Harbor 密码
3. 重新创建实训集群
4. 重新创建任务/分配学生
5. 检查用户密码是否需要重置

### 6.5 只迁移用户与基础配置（推荐更简单）

如果不需要保留测试数据，建议正式服务器保持全新数据库，只通过界面重新创建用户。这样不会带入测试集群、测试任务和旧 Harbor 密钥。

## 7. 数据库迁移 v1.1

如果是**已有正式数据库**从旧版本升级，而不是全新安装：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.1.sql
```

Compose 中：

```bash
docker cp swyBigdataSystem/src/main/resources/db/migration-v1.1.sql bigdata-mysql:/tmp/migration.sql
docker exec bigdata-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" < /tmp/migration.sql'
```

新增字段：

- `bigdata_image.default_cpu/default_memory_mb/default_disk_gb`
- `bigdata_cluster_node.disk_gb/disk_quota_applied`
- v1.2：`bigdata_image.service_internal_port/service_health_path`
- v1.2：`bigdata_service.owner_id/owner_name`

数据库已到 v1.1 时再执行：

```bash
docker cp swyBigdataSystem/src/main/resources/db/migration-v1.2.sql bigdata-mysql:/tmp/migration-v1.2.sql
docker exec bigdata-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bigdata_training < /tmp/migration-v1.2.sql'
```

v1.3：

```bash
docker cp swyBigdataSystem/src/main/resources/db/migration-v1.3.sql bigdata-mysql:/tmp/migration-v1.3.sql
docker exec bigdata-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" bigdata_training < /tmp/migration-v1.3.sql'
```

v1.3 新增 `bigdata_image.default_hostname` 和 `bigdata_task_file` 表。任务附件存储在 Compose 命名卷 `swybigdata-backend-uploads`，备份时不要遗漏。

MySQL 5.7 不支持 `ADD COLUMN IF NOT EXISTS`，重复执行会提示列已存在，可忽略。

## 8. HTTPS 与已有 Nginx

### 方案 1：宿主机 Nginx 终止 TLS（推荐）

如果宿主机已有 Nginx/Certbot：

1. 将 Compose 的 `HTTP_PORT` 改为 `8081`：

```dotenv
HTTP_PORT=8081
```

2. 启动：

```bash
docker compose up -d
```

3. 宿主机 Nginx 配置：

```nginx
server {
    listen 443 ssl http2;
    server_name training.example.com;

    ssl_certificate     /etc/letsencrypt/live/training.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/training.example.com/privkey.pem;

    client_max_body_size 20m;

    location / {
        proxy_pass http://127.0.0.1:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto https;
    }

    location /ws/ {
        proxy_pass http://127.0.0.1:8081;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection "upgrade";
        proxy_set_header Host $host;
        proxy_read_timeout 3600s;
        proxy_send_timeout 3600s;
    }
}
```

> 可视化服务的 `/visual/...` 也会经过 `/` 反代，不需要单独配置；容器内 Nginx 会处理。

### 方案 2：直接给 Compose Nginx 配 443

需要修改 `deploy/nginx/nginx.conf`、`conf.d/app.conf`，挂载证书并增加 443 server。当前发布包默认只监听 80，推荐使用方案 1。

### PUBLIC_HOST

无论哪种方式，`PUBLIC_HOST` 只填域名，例如：

```dotenv
PUBLIC_HOST=training.example.com
```

question 的反向代理使用相对路径 `/visual/{id}/`，不受协议影响；直连地址仍由 `PUBLIC_HOST:hostPort` 生成。

## 9. Harbor 配置

正式环境建议使用 Harbor 的 **机器人账号**，只授予目标项目的 pull 权限。

系统设置中填写：

- 地址：`https://harbor.example.com`
- 项目：`bigdata`
- 用户名：`robot$bigdata`
- 密码

测试连接：

```bash
curl -k -u 'robot$bigdata:密码' \
  https://harbor.example.com/api/v2.0/projects/bigdata
```

如果使用内部 CA，按第 3.4 节把 CA 放入 `swyBigdataSystem/certs/` 并重新构建 backend。否则会出现：

```text
PKIX path building failed / unable to find valid certification path
```

Docker 拉取还需要宿主机 Docker 信任 Harbor 证书；如果 Harbor 是自签名证书，需要把 CA 放到：

```text
/etc/docker/certs.d/harbor.example.com/ca.crt
```

然后 `systemctl restart docker`。否则 Docker Engine 拉取阶段会失败。

## 10. 磁盘容量配额

环境配置中心的磁盘容量通过 Docker `storage-opt size` 尝试限制。

检查是否支持：

```bash
docker info --format '{{.Driver}}'
docker run --rm --storage-opt size=1G alpine sh -c 'df -h /'
```

支持条件通常是：

```text
overlay2 + xfs + pquota
```

不支持时会报：

```text
--storage-opt is supported only for overlay over xfs with 'pquota' mount option
```

平台此时会：

- 自动降级创建容器
- 集群仍可 RUNNING
- 节点 `disk_quota_applied=0`
- 详情显示“磁盘配额未强制”
- 集群 errorMessage 记录警告

这是有意的诚实降级，不伪造配额。若正式环境必须硬限制磁盘，请准备带 pquota 的 XFS 数据盘并使用 Docker data-root。

## 11. 备份与升级

### 备份 MySQL

```bash
docker exec bigdata-mysql sh -c \
  'exec mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction --routines --triggers bigdata_training' \
  > /backup/swybigdata-$(date +%F).sql
```

### 备份 Nginx question 配置

```bash
docker run --rm -v swybigdata-question-nginx:/data -v /backup:/backup alpine \
  tar -czf /backup/question-nginx-$(date +%F).tar.gz -C /data .
```

### 备份任务资料上传卷

```bash
docker run --rm -v swybigdata-backend-uploads:/data -v /backup:/backup alpine \
  tar -czf /backup/task-uploads-$(date +%F).tar.gz -C /data .
```

### 升级

```bash
# 构建机生成新发布包
./deploy/scripts/package-release.sh

# 正式服务器
cd /opt/swybigdata
tar -xzf /opt/swybigdata-release-新版本.tar.gz -C /opt/swybigdata
cd deploy
# 如有数据库迁移，先执行 migration
docker compose build
docker compose up -d
```

Nginx question 动态配置保存在命名卷 `swybigdata-question-nginx`，升级不会丢失；后端启动时会重新生成。

## 12. 上线检查清单

- [ ] 已修改 `MYSQL_ROOT_PASSWORD`
- [ ] 已修改 `JWT_SECRET`
- [ ] 已修改三个默认账号密码
- [ ] `PUBLIC_HOST` 正确
- [ ] 80/443 已放行，8080/3307 未暴露公网
- [ ] `curl /api/health` 返回 `database=true, docker=true`
- [ ] 前端可登录
- [ ] 镜像识别正常
- [ ] 练习集群三节点可创建、SSH 互通
- [ ] Web 终端可输入命令
- [ ] question 可视化可访问
- [ ] Harbor 测试连接通过（如启用）
- [ ] 磁盘配额行为符合预期
- [ ] MySQL 已配置定时备份
- [ ] 已配置 HTTPS/WSS
- [ ] 已检查 Docker Socket 权限与服务器登录权限
- [ ] 已确认宿主机 Docker 2375 TCP 未对公网开放（推荐只保留 Unix Socket）

## 13. 常见问题

### 端口 80 被占用

```bash
ss -lntp | grep ':80'
```

停掉宿主机 Nginx，或设置 `HTTP_PORT=8081` 并用宿主机 Nginx 反代。

### Nginx 502

```bash
docker compose ps
docker logs bigdata-backend --tail 100
docker exec bigdata-nginx nginx -t
```

### 后端无法访问 Docker

```bash
docker inspect bigdata-backend --format '{{json .Mounts}}'
```

确认 `/var/run/docker.sock` 已挂载，且 Docker 服务正常。

### MySQL 初始化没有执行

初始化脚本只在数据卷为空时执行。已经存在 `swybigdata-mysql-data` 时：

```bash
docker compose down
docker volume rm swybigdata-mysql-data
docker compose up -d mysql
```

这会清空数据库，先备份。

### 修改了 JWT_SECRET 后 Harbor 密码失效

Harbor 密码使用 JWT_SECRET 派生密钥加密。修改 JWT_SECRET 后：

1. 进入系统设置
2. 重新填写 Harbor 密码
3. 保存

### 测试机数据迁移后集群显示容器丢失

这是预期的：旧容器在新服务器不存在。按第 6.4 节清理旧集群/服务记录，在新服务器重新创建。
