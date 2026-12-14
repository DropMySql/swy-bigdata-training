# 集成测试报告

测试时间：2026-12-14
测试机：`192.168.100.200`（CentOS 7.9.2009）
Docker：26.1.4（API 1.45，最低 1.24）
MySQL：5.7.40（容器）
后端：Java 8（本地）与 `eclipse-temurin:8-jre-jammy`（Compose）
前端：Vue 3 + Vite 5 + Element Plus 2.8
浏览器自动化：Playwright Core + 系统 Edge

## 1. 测试范围

| 模块 | 测试内容 | 结果 |
| --- | --- | --- |
| 数据库 | MySQL 5.7 建表、索引、种子数据 | 通过 |
| 登录 | admin/teacher/student 登录、JWT、/me | 通过 |
| 权限 | 学生访问未分配集群/镜像/用户接口 | 403，通过 |
| 镜像 | 7 个预置镜像识别、别名映射、启动命令配置 | 通过 |
| 集群 A | 预装模式 3 节点创建 | 通过 |
| 集群 B | 练习模式 master/slave1/slave2 创建 | 通过 |
| 节点网络 | 专属网络、主机名、DNS、/etc/hosts | 通过 |
| SSH | master -> slave1/slave2 免密 | 通过 |
| 资源限制 | CPU/内存限制、端口映射、命名卷 | 通过 |
| 生命周期 | 停止、启动、重启、删除 | 通过 |
| 失败回滚 | 端口冲突导致创建失败，容器/网络清理 | 通过（修复后） |
| 终端 | xterm.js + WebSocket + Docker Exec | 通过 |
| 终端隔离 | 学生只能进入分配任务的集群 | 通过 |
| question | 创建容器、健康检查、Nginx 反向代理 | 通过 |
| 任务 | 创建、分配、学生进度、结束 | 通过 |
| 镜像删除保护 | 被容器/集群/服务引用时拒绝删除 | 通过 |
| Harbor | 默认关闭、配置加密、连接失败处理 | 通过 |
| 环境配置 | 镜像 CPU/内存/磁盘预设 | 通过 |
| 磁盘容量 | storage-opt 不支持时降级并标记 | 通过 |
| 容器/可视化合并 | 单一容器列表；可视化勾选镜像创建 | 通过 |
| 前端页面 | 11 个页面/弹窗/路由守卫 | 通过 |
| Compose | MySQL + Backend + Nginx 全栈部署 | 通过 |

## 2. 镜像实际检查

### 2.1 bigdata 镜像

```bash
docker run --rm --entrypoint /bin/bash bigdata1_images:latest -c \
  'command -v sshd; command -v java; command -v hadoop; command -v spark-submit; command -v hive'
```

实际输出仅包含：

```text
/usr/sbin/sshd
```

JDK / Hadoop / Spark / Hive 均不存在。

默认启动测试：

```bash
docker run -d --name bd_probe_init bigdata1_images:latest
sleep 5
docker exec bd_probe_init ps -ef
docker exec bd_probe_init systemctl is-system-running
docker exec bd_probe_init ss -lntp
```

结果：

- PID 1 为 `/sbin/init`
- `systemctl is-system-running` 返回 `Failed to get D-Bus connection: Operation not permitted`
- 22 端口未监听

处理：

- 在镜像配置中把启动命令设为 `/usr/sbin/sshd -D`。
- 重启容器后 sshd 正常监听。
- 节点环境检查会显示 `java/hadoop/spark-submit/hive` 为空，平台不伪造预装环境。

### 2.2 练习镜像

```bash
docker tag centos7:ssh master:latest
docker tag centos7:ssh slave1:latest
docker tag centos7:ssh slave2:latest
```

检查：

```text
sshd: /usr/sbin/sshd
ssh: /usr/bin/ssh
ssh-keygen: /usr/bin/ssh-keygen
java/hadoop/spark-submit/hive: 不存在
root: 密码已设置
```

符合"从零安装组件"的练习定位。

### 2.3 question 镜像

测试机原本没有 question 镜像。使用 `deploy/question-demo` 构建了一个测试用 Nginx 静态页 + `/health` 服务，仅用于验证平台部署/代理/健康检查链路，不代表真实 question 实现。

## 3. 数据库测试

```bash
docker exec bd-mysql-test mysql -uroot -pbigdata123 -e \
  'USE bigdata_training; SHOW TABLES; SELECT id,username,status FROM sys_user;'
```

结果：12 张表全部创建，3 个默认用户，7 个预置镜像配置。

MySQL 版本 5.7.40，脚本未使用 MySQL 8 专有语法。

## 4. 集群创建测试

### 4.1 练习模式

请求：

```json
{
  "clusterName": "centos7-practice-01",
  "mode": "PRACTICE",
  "sshTrust": true,
  "nodes": [
    { "nodeName": "master", "cpuLimit": 0.5, "memoryLimitMb": 512,
      "ports": [{ "containerPort": 22, "hostPort": 2241 }],
      "volumes": [{ "volumeName": "data", "containerPath": "/data", "readOnly": false }] },
    { "nodeName": "slave1", "cpuLimit": 0.5, "memoryLimitMb": 512,
      "ports": [{ "containerPort": 22, "hostPort": 2242 }] },
    { "nodeName": "slave2", "cpuLimit": 0.5, "memoryLimitMb": 512,
      "ports": [{ "containerPort": 22, "hostPort": 2243 }] }
  ]
}
```

实际结果：

- 集群 `RUNNING`
- 3 个节点 `RUNNING`
- 专属网络 `bd-net-{clusterId}`
- 节点 IP 自动写入
- `/etc/hosts` 包含三个节点
- SSH 互信验证通过：

```bash
docker exec <master> ssh -o BatchMode=yes root@slave1 hostname
# slave1
docker exec <master> ssh -o BatchMode=yes root@slave2 hostname
# slave2
```

- 容器资源限制验证：

```text
NanoCpus=500000000
Memory=536870912
SecurityOpt=["no-new-privileges:true"]
```

- 端口映射：`22/tcp -> 0.0.0.0:2241`

### 4.2 预装模式

- 使用 `bigdata1_images:latest` / `bigdata2_images:latest` / `bigdata3_images:latest`
- 角色由管理员配置为 MASTER / WORKER / WORKER
- 启动命令覆盖 `/usr/sbin/sshd -D`
- 3 节点全部 `RUNNING`
- 环境检查结果：

```text
java: 未安装
hadoop: 未安装
spark-submit: 未安装
hive: 未安装
ssh: /usr/bin/ssh
sshd: /usr/sbin/sshd
sshd:listen: yes
```

平台没有把镜像描述成"已预装大数据组件"。

## 5. 失败回滚测试

触发方式：创建一个预装节点，把宿主机端口设置为已被练习集群占用的 `2241`。

实际结果（修复后）：

```text
POST /api/clusters -> 500
集群记录 status=ERROR
node.container_id=null
node.status=ERROR
cluster.network_id=null
Docker 容器已删除
Docker 网络已删除
```

修复内容：

- `DockerService.stopContainer` 忽略 Docker 304 / not running。
- 回滚与删除路径直接 `removeContainer(force=true)`。
- `BigdataClusterNode.containerId`、`BigdataCluster.networkId` 等字段使用 `FieldStrategy.IGNORED`，允许真正清空数据库中的旧值。

## 6. 终端测试

### 6.1 WebSocket 测试

```text
READY {"type":"ready","shell":"/bin/bash","node":"master","cluster":"..."}
[root@master /]# hostname
master
[root@master /]# id
uid=0(root) gid=0(root) groups=0(root)
[root@master /]# java -version
bash: java: command not found
```

- 多标签页：前端可同时打开多个节点
- resize：xterm fit 后发送 cols/rows
- 断线：前端显示重新连接
- 学生：使用 student 账号可进入分配任务关联的 master
- 学生无法进入未分配的 preinstalled 集群（接口 403）

### 6.2 票据安全

- 票据 60 秒有效且一次性消费。
- 复用票据建立第二次 WebSocket 会被拒绝。
- 没有 JWT 无法调用 `/api/terminal/ticket`。

## 7. question 测试

创建：

```json
{
  "serviceName": "question 可视化演示",
  "imageName": "question",
  "imageTag": "latest",
  "internalPort": 8080,
  "hostPort": 18082,
  "healthPath": "/health",
  "clusterIds": ["<practice-cluster-id>"]
}
```

结果：

- 容器 `RUNNING`
- 健康检查 `HEALTHY`
- 直连 `http://192.168.100.200:18082/health` 返回 200
- Nginx 反向代理 `http://192.168.100.200/visual/<serviceId>/health` 返回 200
- `proxyEnabled=true`
- Nginx 配置写入 `/etc/nginx/question.d/question-<id>.conf`

Nginx 配置校验：

```text
nginx: configuration file /etc/nginx/nginx.conf test is successful
```

## 8. 任务与权限测试

- 管理员创建任务并分配 student。
- 学生任务列表只显示该任务。
- 学生更新自己的进度：0 -> 35。
- 学生访问未分配集群详情：403。
- 学生访问 `/api/images`：403。
- 学生访问 `/api/users`：403。
- 学生可以访问任务关联集群的终端和 question 服务。
- 结束任务后，学生不再满足 `active task` 条件，失去集群终端访问。

## 9. 镜像删除保护测试

| 镜像 | 使用情况 | 结果 |
| --- | --- | --- |
| `master` | 被练习集群 3 个容器使用 | 409，拒绝 |
| `bigdata1` | 被预装集群节点使用 | 409，拒绝 |
| `question` | 被 question 容器使用 | 409，拒绝 |

错误信息包含被引用的容器/节点/服务数量。

## 10. 前端自动化测试

Playwright 使用系统 Edge，无头模式，覆盖：

- 登录（admin / student）
- 工作台
- 镜像管理、镜像配置弹窗
- 集群列表、创建集群弹窗、练习模式节点卡片
- 集群详情
- 容器管理
- 实训任务、学生任务详情
- 在线终端：点击 master、xterm 输入 `hostname`、断言输出包含 `master`
- 用户管理、新建用户弹窗
- 操作日志
- 系统设置
- 学生菜单只包含：工作台、集群管理、实训任务、在线终端（容器管理面向管理员/教师）
- 控制台/pageerror 为 0（忽略 favicon 404）

截图见 `docs/screenshots/`。

## 11. Docker Compose 全栈测试

```bash
cd /root/swyBigdata/deploy
docker compose build
docker compose up -d
```

服务：

```text
bigdata-mysql     Up (healthy)   0.0.0.0:3307->3306
bigdata-backend   Up             0.0.0.0:8080->8080
bigdata-nginx     Up             0.0.0.0:80->80
```

验证：

```text
GET /                             200
GET /api/health                   200  database=true docker=true
POST /api/auth/login              200
GET /visual/<serviceId>/health    200
```

## 12. 新增功能验证（v1.1）

### 12.1 环境配置中心

- `GET /api/environment/presets` 返回 7 个镜像及默认 CPU/内存/磁盘。
- `PUT /api/environment/presets/{imageId}` 修改成功，数据库字段更新。
- 创建集群时节点请求可传入 `diskGb`；不传时使用镜像预设。
- 真实测试机 Docker 为 `overlay2 + xfs` 但未启用 pquota：
  - `docker run --storage-opt size=1G ...` 报错“storage-opt is supported only for overlay over xfs with 'pquota'”。
  - 平台创建 3 节点、每节点 5 GB 预设的测试集群，结果 `RUNNING`；
  - 节点 `diskQuotaApplied=0`；
  - 集群 `errorMessage` 包含“磁盘配额未强制”；
  - 未伪造配额成功。

### 12.2 Harbor

- 默认配置：`enabled=false`，`passwordConfigured=false`。
- 关闭状态调用 `/api/images/harbor/pull` 返回 400，提示先开启。
- 保存启用配置（地址/项目/用户名/密码）成功；数据库 `harbor.password` 值为 `ENC:` 开头，证明加密落库。
- `GET /api/settings/harbor` 不返回密码，只返回 `passwordConfigured=true`。
- 测试连接指向不存在的地址，接口返回 `success=false` 和 `Connection refused`，没有 500。
- 测试完成后把功能恢复为关闭状态，清除演示密码。

### 12.3 容器管理与实训环境合并

- 管理员/教师菜单中只有“容器管理”，不再有“集群管理”。
- 页面包含“个人实验环境”和“平台容器”两个区域。
- “新建实训环境”弹窗只有：
  - 环境名称
  - 环境配置（multiple 下拉，多选）
  - 说明
- 不再有预装/练习模式切换，也没有逐节点 CPU/内存/磁盘输入。
- 环境配置下拉按用途分组：平台搭建、已部署好的集群、数据可视化。
- 选择普通镜像创建实训环境；选择可视化镜像创建可视化容器；混选会提示并禁止提交。
- “环境配置”显示管理员设置的镜像别名；环境表显示 CPU、内存、磁盘总量。
- 工作台、任务详情、集群详情的入口统一指向 `/containers`；`/clusters` 重定向到 `/containers`。
- Playwright 检查：菜单无“集群管理”项，弹窗无模式单选，下拉可见 7 个环境配置，控制台零错误。

### 12.4 教师端权限

- 管理员/教师使用同一个创建入口，但教师提交资源参数仍被后端忽略。
- Playwright 实测教师弹窗中 `CPU 限制` 等输入为 0。
- 教师通过 API 提交 8 核 / 16384 MB / 500 GB / 自定义启动命令 / 端口 / 环境变量：
  - 最终节点仍为 1 核 / 1024 MB / 10 GB
  - 启动命令为镜像配置 `/usr/sbin/sshd -D`
  - 端口和环境变量为空

### 12.5 可视化无集群测试

- 创建 `clusterIds=[]` 的 question 服务成功。
- 服务 `clusterId=null`、`clusterIds=[]`，健康状态 `HEALTHY`，`proxyEnabled=true`。
- 容器列表返回 `serviceName`、`serviceHealth`、`proxyUrl`。
- 删除容器后服务记录 404，容器列表无残留。

### 12.6 主机名预设

- 管理员在“环境配置”为镜像设置预设主机名，例如 master / worker1 / slave1。
- 新建环境后节点 `hostname` 使用预设值，而不是自动的 node-1。
- 实测 bigdata1 预设 `master`，创建后节点 `hostname=master`、角色 `MASTER`。

### 12.7 任务资料附件

- 管理员菜单不再显示“实训任务”；访问 `/tasks` 会回到工作台。
- 教师进入任务详情可上传任务书/环境说明；学生可看到文件并下载到 Windows。
- 后端实测：上传 200、列表 200、下载 200（`Content-Disposition: attachment`）、删除 200。
- 前端实测：教师上传 `环境说明.txt` 后列表立即出现；学生打开同一任务可以看到并下载，下载文件名正确。
- 单文件限制 50MB，支持 PDF/Office/压缩包/图片/文本。

### 12.8 重新构建

- 后端 `mvn package` 成功。
- 前端 `vue-tsc --noEmit` 零错误，`vite build` 成功。
- Compose 重新构建 backend/nginx，`/api/health` 返回 UP。

## 13. 复测步骤

### 13.1 基础健康

```bash
curl -fsS http://<host>/api/health
curl -fsS http://<host>/api/public/info
```

### 13.2 登录并创建练习集群

```bash
TOKEN=$(curl -s -X POST http://<host>/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | jq -r .data.token)

curl -s -X POST http://<host>/api/clusters \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "clusterName":"practice-check",
    "mode":"PRACTICE",
    "sshTrust":true,
    "nodes":[
      {"nodeName":"master","cpuLimit":0.5,"memoryLimitMb":512},
      {"nodeName":"slave1","cpuLimit":0.5,"memoryLimitMb":512},
      {"nodeName":"slave2","cpuLimit":0.5,"memoryLimitMb":512}
    ]
  }' | jq
```

### 13.3 环境检查

```bash
curl -s http://<host>/api/clusters/<id>/environment-check \
  -H "Authorization: Bearer $TOKEN" | jq
```

### 13.4 终端

使用页面操作，或：

```bash
# 1. 获取节点
curl -s http://<host>/api/terminal/nodes -H "Authorization: Bearer $TOKEN" | jq
# 2. 换票据
curl -s -X POST http://<host>/api/terminal/ticket \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"nodeId":"<node-id>"}' | jq
# 3. 用 WebSocket 客户端连接 /ws/terminal?ticket=...
```

### 13.5 question

```bash
curl -s -X POST http://<host>/api/services \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "serviceName":"question-check",
    "imageName":"question",
    "imageTag":"latest",
    "internalPort":8080,
    "hostPort":18080,
    "healthPath":"/health",
    "clusterIds":["<cluster-id>"]
  }' | jq
```

## 14. 已知测试限制

- 测试机的 bigdata 镜像没有大数据组件，因此"预装环境"测试验证的是编排、网络、SSH、资源限制与真实环境检查，不是 Hadoop 运行验证。
- question 测试使用演示 Nginx 镜像，不是真实业务可视化系统。
- 未做高并发压测；终端并发上限按配置逻辑验证。
- 未测试多宿主机 Docker 集群；当前架构面向单 Docker 宿主机。
- 未测试 HTTPS/WSS 证书链；Nginx 已支持反向代理，生产建议配置 TLS。
- 测试机没有 Harbor，Harbor 真实拉取未回归；已验证默认关闭、配置加密、连接失败处理和关闭状态禁止拉取。
- 磁盘硬配额未在 pquota 环境回归；当前测试机为 overlay2 未启用 pquota，只验证了降级路径。
