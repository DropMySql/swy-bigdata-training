# 直接使用 jar 包部署（宿主机 Nginx）

适合不想把后端放进 Docker 的正式服务器。后端 jar 直接运行在宿主机，Docker Engine 仍用于创建实训容器；Nginx 直接安装在宿主机，前端静态文件和 API/WebSocket/question 反向代理都由宿主机 Nginx 提供。

> 这种模式要求后端进程能访问 `/var/run/docker.sock`，并能写入 Nginx 配置目录、执行 `nginx -s reload`。通常以 root 运行 systemd 服务；请限制服务器登录权限。

## 1. 运行架构

```text
浏览器
  │
  ▼
宿主机 Nginx :80/443
  ├── /            -> /opt/swybigdata/web（前端 dist）
  ├── /api/        -> 127.0.0.1:8080（jar）
  ├── /ws/         -> 127.0.0.1:8080（WebSocket）
  └── /visual/{id} -> question 容器 IP:内部端口
                         ▲
                         │ Docker Engine
宿主机 Java 8 进程（jar） ─┘
  ├─ MySQL 5.7
  ├─ Docker Socket
  └─ 写入 /etc/nginx/question.d/*.conf 并 reload Nginx
```

关键：question 反向代理使用“宿主机 Nginx + 容器 IP”模式，不是 Docker Nginx 容器模式。

## 2. 安装依赖

以 CentOS 7 为例：

```bash
# Java 8
java -version

# Maven（仅构建机需要，正式服务器可只放 jar）
mvn -v

# MySQL 5.7
mysql --version

# Nginx
nginx -v

# Docker
docker version
docker compose version
```

正式服务器只需要 **Java 8 运行时 + MySQL 5.7 + Nginx + Docker Engine**，不需要 Node.js 和 Maven。

## 3. 目录规划

```text
/opt/swybigdata/
├── app.jar
├── app.env
├── web/                 # 前端 dist
├── logs/
└── certs/               # 可选，Harbor CA
```

```bash
mkdir -p /opt/swybigdata/{web,logs,certs}
```

## 4. 初始化 MySQL

```bash
mysql -uroot -p < schema.sql
mysql -uroot -p < data.sql
```

脚本在：

```text
swyBigdataSystem/src/main/resources/db/schema.sql
swyBigdataSystem/src/main/resources/db/data.sql
```

已有旧数据库先执行迁移：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.1.sql
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.2.sql
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.3.sql
```

## 5. 准备 jar 和前端

### 5.1 构建机构建

```bash
cd swyBigdataSystem
mvn clean package -DskipTests

cd ../swyBigdataWeb
npm ci
npm run build
```

上传：

```bash
scp swyBigdataSystem/target/swy-bigdata-system.jar root@<正式服务器>:/opt/swybigdata/app.jar
scp -r swyBigdataWeb/dist/* root@<正式服务器>:/opt/swybigdata/web/
```

### 5.2 或者从发布包取

发布包 `release/swybigdata-release-*.tar.gz` 中已有：

```text
swyBigdataSystem/target/swy-bigdata-system.jar
deploy/nginx/html/
```

解压后复制即可：

```bash
cp swyBigdataSystem/target/swy-bigdata-system.jar /opt/swybigdata/app.jar
cp -r deploy/nginx/html/* /opt/swybigdata/web/
```

## 6. 配置 app.env

```bash
vi /opt/swybigdata/app.env
```

示例：

```dotenv
SERVER_ADDRESS=127.0.0.1
SERVER_PORT=8080

DB_URL=jdbc:mysql://127.0.0.1:3306/bigdata_training?useUnicode=true&characterEncoding=utf8&useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true
DB_USERNAME=root
DB_PASSWORD=强密码

JWT_SECRET=至少32字节随机字符串
JWT_EXPIRES=28800

DOCKER_HOST=unix:///var/run/docker.sock
DOCKER_API_VERSION=1.41

# 关键：宿主机 Nginx 模式
NGINX_ENABLED=true
NGINX_MODE=host
NGINX_HOST_CONFIG_DIR=/etc/nginx/question.d
NGINX_BINARY=/usr/sbin/nginx

PLATFORM_NETWORK=bigdata-platform
PUBLIC_HOST=training.example.com
MONITOR_DISK_PATH=/
PLATFORM_NAME=轻量化大数据实训管理系统

LOG_FILE=/opt/swybigdata/logs/app.log
UPLOAD_DIR=/opt/swybigdata/uploads
```

说明：

- `SERVER_ADDRESS=127.0.0.1`：jar 只监听本机，由 Nginx 对外提供服务。
- `NGINX_MODE=host`：question 配置写入宿主机目录，并调用 `nginx -s reload`。
- `NGINX_HOST_CONFIG_DIR`：必须与宿主机 Nginx 的 `include` 路径一致。
- `NGINX_BINARY`：Nginx 可执行文件路径；`which nginx` 确认。
- `PUBLIC_HOST`：域名或 IP，不要带 `http://`。
- `PLATFORM_NETWORK`：question 容器接入的 Docker 网络；平台会自动创建，也可以手动创建。

生成 JWT 密钥：

```bash
openssl rand -base64 48
```

创建 Docker 网络：

```bash
docker network create bigdata-platform 2>/dev/null || true
```

## 7. 配置宿主机 Nginx

### 7.1 配置目录

```bash
mkdir -p /etc/nginx/question.d
chmod 755 /etc/nginx/question.d
```

### 7.2 nginx.conf

确保 `http {}` 内有一个 server，并在 **server 内** include question 配置：

```nginx
worker_processes auto;

events {
    worker_connections 1024;
}

http {
    include       /etc/nginx/mime.types;
    default_type  application/octet-stream;
    sendfile      on;
    keepalive_timeout 65;
    client_max_body_size 20m;

    server {
        listen 80;
        server_name training.example.com;

        root /opt/swybigdata/web;
        index index.html;

        # 必须放在 server 上下文，因为生成的是 location 片段
        include /etc/nginx/question.d/*.conf;

        location /api/ {
            proxy_pass http://127.0.0.1:8080;
            proxy_http_version 1.1;
            proxy_set_header Host $host;
            proxy_set_header X-Real-IP $remote_addr;
            proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
            proxy_set_header X-Forwarded-Proto $scheme;
            proxy_read_timeout 300s;
        }

        location /ws/ {
            proxy_pass http://127.0.0.1:8080;
            proxy_http_version 1.1;
            proxy_set_header Upgrade $http_upgrade;
            proxy_set_header Connection "upgrade";
            proxy_set_header Host $host;
            proxy_read_timeout 3600s;
            proxy_send_timeout 3600s;
        }

        location / {
            try_files $uri $uri/ /index.html;
        }
    }
}
```

检查：

```bash
nginx -t
systemctl restart nginx
```

> 如果已有其他站点，把 `include /etc/nginx/question.d/*.conf;` 放到对应 server 块内，或单独建一个 server。生成的配置只包含 `location`，不能直接放在 `http {}` 下。

### 7.3 反向代理 question 时的网络

`NGINX_MODE=host` 时，后端会：

1. 创建 question 容器并接入 `bigdata-platform`
2. 读取容器 IP
3. 生成 `proxy_pass http://<container-ip>:<internalPort>`
4. 执行 `nginx -t` 和 `nginx -s reload`

宿主机 Nginx 必须能访问 Docker bridge 的容器 IP。通常可以：

```bash
docker ps
docker inspect <question-container> --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}'
curl http://<container-ip>:<internalPort>/<healthPath>
```

如果访问不通，检查宿主机防火墙/路由，或改用 Docker Nginx 模式（见第 12 节）。

## 8. systemd 运行 jar

创建 `/etc/systemd/system/swybigdata.service`：

```ini
[Unit]
Description=SWY Bigdata Training System
After=network-online.target docker.service mysqld.service
Wants=network-online.target

[Service]
Type=simple
User=root
WorkingDirectory=/opt/swybigdata
EnvironmentFile=/opt/swybigdata/app.env
ExecStart=/usr/bin/java -Xms512m -Xmx1024m -Duser.timezone=Asia/Shanghai -Dfile.encoding=UTF-8 -jar /opt/swybigdata/app.jar
Restart=on-failure
RestartSec=5
LimitNOFILE=65536

[Install]
WantedBy=multi-user.target
```

启动：

```bash
systemctl daemon-reload
systemctl enable --now swybigdata
systemctl status swybigdata
journalctl -u swybigdata -f
```

验证：

```bash
curl -fsS http://127.0.0.1:8080/api/health
curl -fsS http://127.0.0.1/api/health
```

浏览器访问：

```text
http://<域名或IP>/
```

默认账号：

```text
admin / admin123
teacher / teacher123
student / student123
```

首次登录后立即修改密码。

## 9. Harbor（直接 jar 模式）

### 9.1 平台配置

登录管理员：

**系统设置 → 内网 Harbor**

填写 Harbor 地址、项目、用户名、密码，保存后测试连接。

### 9.2 内部 CA

如果 Harbor 使用公司内部 CA，需要导入运行 jar 的 JDK 信任库：

```bash
# 找到 java home
readlink -f $(which java)

# JDK 8 常见路径二选一
keytool -importcert -noprompt -trustcacerts \
  -alias harbor-ca \
  -file /opt/swybigdata/certs/harbor-ca.crt \
  -keystore "$JAVA_HOME/jre/lib/security/cacerts" \
  -storepass changeit

# 或 Temurin/OpenJDK：
keytool -importcert -noprompt -trustcacerts \
  -alias harbor-ca \
  -file /opt/swybigdata/certs/harbor-ca.crt \
  -keystore "$JAVA_HOME/lib/security/cacerts" \
  -storepass changeit

systemctl restart swybigdata
```

同时 Docker daemon 也需要信任 Harbor：

```bash
mkdir -p /etc/docker/certs.d/harbor.example.com
cp harbor-ca.crt /etc/docker/certs.d/harbor.example.com/ca.crt
systemctl restart docker
```

否则会出现：

```text
x509: certificate signed by unknown authority
```

### 9.3 Harbor 密码与 JWT_SECRET

Harbor 密码使用 `JWT_SECRET` 派生密钥加密。修改 `JWT_SECRET` 后，需要在系统设置重新填写 Harbor 密码。

## 10. 磁盘容量

jar 模式同样通过 Docker `storage-opt size` 尝试限制磁盘。

检查：

```bash
docker info --format '{{.Driver}}'
docker run --rm --storage-opt size=1G alpine sh -c 'df -h /'
```

不支持时平台自动降级并在集群详情显示“磁盘配额未强制”，不会伪造硬配额。

## 11. 从测试机迁移

不能迁移：

- 容器、容器 ID
- Docker 网络
- `/var/lib/docker`

可以迁移：

- MySQL 中的用户、角色、镜像配置、系统配置
- 镜像文件（`docker save` / `docker load`）
- 前端和 jar

步骤与 [PRODUCTION.md](PRODUCTION.md) 第 6 节一致。恢复数据库后清理旧集群/任务/服务记录，重置 `bigdata_image` 的本地识别字段，并清空 Harbor 密码。

导入镜像：

```bash
# 测试机
docker save bigdata1_images:latest bigdata2_images:latest bigdata3_images:latest \
  master:latest slave1:latest slave2:latest question:latest \
  | gzip > /root/swybigdata-images.tar.gz

# 正式服务器
docker load < /opt/swybigdata-images.tar.gz
```

## 12. 如果不想用宿主机 Nginx

也可以保留 `NGINX_MODE=docker`，只运行一个 Nginx 容器：

```bash
docker network create bigdata-platform 2>/dev/null || true

docker run -d --name bigdata-nginx \
  --network bigdata-platform \
  -p 80:80 \
  -v /etc/nginx/question.d:/etc/nginx/question.d \
  -v /opt/swybigdata/web:/usr/share/nginx/html:ro \
  -v /opt/swybigdata/nginx.conf:/etc/nginx/nginx.conf:ro \
  nginx:1.25-alpine
```

这种方式下 jar 仍然在宿主机，但 question 反向代理走 Docker Nginx 容器，配置由后端写入容器。需要自行准备 `nginx.conf` 和 `conf.d/app.conf`，与 `deploy/nginx` 保持一致。

## 13. 更新与回滚

更新后端：

```bash
cp /opt/swybigdata/app.jar /opt/swybigdata/app.jar.bak
cp new-swy-bigdata-system.jar /opt/swybigdata/app.jar
systemctl restart swybigdata
```

更新前端：

```bash
rm -rf /opt/swybigdata/web/*
cp -r new-dist/* /opt/swybigdata/web/
```

更新 question 配置：

- jar 启动时会重新生成运行中 question 服务的配置
- 也可以在服务详情点一次健康检查/重启，触发重新生成

回滚：

```bash
cp /opt/swybigdata/app.jar.bak /opt/swybigdata/app.jar
systemctl restart swybigdata
```

## 14. 排错

### Nginx 404 / 前端空白

```bash
ls /opt/swybigdata/web/index.html
nginx -t
```

### API 502

```bash
systemctl status swybigdata
curl http://127.0.0.1:8080/api/health
```

### question 代理不生效

检查：

```bash
echo $NGINX_MODE          # 必须是 host（或 jar 环境文件中的值）
ls -l /etc/nginx/question.d
nginx -t
docker ps --filter name=bd-question
docker inspect <question> --format '{{range .NetworkSettings.Networks}}{{.IPAddress}}{{end}}'
curl http://<container-ip>:<内网端口>/<健康路径>
```

如果后端日志出现：

```text
Nginx 配置校验失败
```

直接执行 `nginx -t` 查看具体错误。常见原因是 `include` 放在了 `http` 上下文而不是 `server` 上下文。

### Docker 权限

如果 systemd 不是 root 运行，需要把用户加入 docker 组：

```bash
usermod -aG docker swybigdata
systemctl restart swybigdata
```

同时该用户还需要能写 `/etc/nginx/question.d` 并执行 `nginx -s reload`，否则无法自动配置 question 代理。简化做法是用 root 运行 systemd 服务，并严格限制 SSH 登录。

### 端口

```bash
ss -lntp | grep -E ':80|:443|:8080|:3306'
```

正式环境推荐：

- Nginx：80/443
- jar：127.0.0.1:8080
- MySQL：127.0.0.1:3306
- Docker Socket：仅本机

## 15. 上线检查清单

- [ ] Java 8 运行时可用
- [ ] MySQL 5.7 初始化完成
- [ ] `NGINX_MODE=host` 且 `/etc/nginx/question.d` 存在
- [ ] Nginx `include` 位于 server 块内
- [ ] jar 以 systemd 运行且 `curl /api/health` 正常
- [ ] 前端 `/opt/swybigdata/web/index.html` 存在
- [ ] `/api`、`/ws` 反向代理正常
- [ ] Docker Socket 可访问
- [ ] 已导入实训镜像或配置 Harbor
- [ ] 默认密码已修改
- [ ] 已配置 HTTPS
- [ ] 已配置 MySQL 备份
