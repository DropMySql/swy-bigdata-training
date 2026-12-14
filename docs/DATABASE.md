# 数据库设计说明

- 数据库：`bigdata_training`
- 版本：MySQL 5.7（已在 5.7.40 验证）
- 引擎：InnoDB
- 字符集：`utf8mb4` / `utf8mb4_general_ci`
- 主键：`BIGINT`，由 MyBatis-Plus 雪花算法生成
- 逻辑删除：业务表统一 `deleted TINYINT(1)`，0 正常，1 已删除
- 时间：`DATETIME`，应用时区 `Asia/Shanghai`
- 初始化脚本：
  - `swyBigdataSystem/src/main/resources/db/schema.sql`
  - `swyBigdataSystem/src/main/resources/db/data.sql`

> 前端 ID 说明：雪花 ID 超过 JavaScript 安全整数范围。后端通过 Jackson 把所有 `id` / `xxxId` 字段序列化为字符串；前端 TypeScript 使用字符串 ID。数据库仍使用 `BIGINT` 存储。

## 1. sys_user 用户表

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| username | VARCHAR(50) | 否 | 登录名，唯一 |
| password | VARCHAR(100) | 否 | BCrypt 密码 |
| real_name | VARCHAR(50) | 是 | 姓名 |
| email | VARCHAR(100) | 是 | 邮箱 |
| phone | VARCHAR(20) | 是 | 手机号 |
| status | TINYINT(1) | 否 | 1 启用，0 禁用 |
| last_login_time | DATETIME | 是 | 最后登录时间 |
| create_time | DATETIME | 否 | 创建时间 |
| update_time | DATETIME | 否 | 更新时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`uk_sys_user_username(username)`、`idx_sys_user_status(status, deleted)`。

## 2. sys_role 角色表

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| role_code | VARCHAR(32) | 否 | ADMIN / TEACHER / STUDENT |
| role_name | VARCHAR(50) | 否 | 角色名称 |
| description | VARCHAR(255) | 是 | 描述 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`uk_sys_role_code(role_code)`。

初始数据：`ADMIN` 管理员、`TEACHER` 教师、`STUDENT` 学生。

## 3. sys_user_role 用户角色关联

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| user_id | BIGINT | 否 | 用户 ID |
| role_id | BIGINT | 否 | 角色 ID |

索引：`uk_sys_user_role(user_id, role_id)`、`idx_sys_user_role_role(role_id)`。

一个用户可以有多个角色；前端取最高角色作为主角色（ADMIN > TEACHER > STUDENT）。

## 4. bigdata_image 镜像配置

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| image_name | VARCHAR(191) | 否 | 平台配置的镜像名称（逻辑名） |
| image_tag | VARCHAR(128) | 否 | Tag，默认 latest |
| resolved_name | VARCHAR(255) | 是 | 本地实际识别到的 `repo:tag`，例如 `bigdata1_images:latest` |
| image_id | VARCHAR(128) | 是 | Docker Image ID |
| display_name | VARCHAR(100) | 是 | 显示名称 |
| purpose | VARCHAR(20) | 否 | BIGDATA / PRACTICE / QUESTION |
| node_role | VARCHAR(32) | 是 | 默认节点角色 |
| cluster_mode | VARCHAR(20) | 是 | PREINSTALLED / PRACTICE / QUESTION |
| preset | TINYINT(1) | 否 | 是否七个预置镜像之一 |
| description | VARCHAR(500) | 是 | 描述 |
| startup_command | VARCHAR(500) | 是 | 覆盖镜像默认 Cmd，如 `/usr/sbin/sshd -D` |
| default_cpu | DECIMAL(4,2) | 否 | 环境配置中心：预设 CPU 核数，默认 1.00 |
| default_memory_mb | INT | 否 | 环境配置中心：预设内存 MB，默认 1024 |
| default_disk_gb | INT | 否 | 环境配置中心：预设磁盘 GB，默认 10 |
| default_hostname | VARCHAR(63) | 否 | 创建环境时预设主机名 |
| service_internal_port | INT | 否 | 可视化镜像预设内部端口 |
| service_health_path | VARCHAR(255) | 否 | 可视化镜像预设健康检查路径 |
| size | BIGINT | 是 | 镜像大小（字节） |
| image_created_at | DATETIME | 是 | 镜像创建时间 |
| exists_status | TINYINT(1) | 否 | 本地是否存在 |
| last_check_time | DATETIME | 是 | 最后识别时间 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`uk_bigdata_image_ref(image_name, image_tag)`、`idx_bigdata_image_purpose(purpose, deleted)`、`idx_bigdata_image_preset(preset)`。

自动识别会更新 `resolved_name`、`image_id`、`size`、`image_created_at`、`exists_status`、`last_check_time`，不会改变管理员配置的用途/角色/启动命令。

## 5. bigdata_cluster 集群

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| cluster_name | VARCHAR(64) | 否 | 集群名称 |
| cluster_code | VARCHAR(40) | 否 | 业务编码，唯一 |
| mode | VARCHAR(20) | 否 | PREINSTALLED / PRACTICE |
| status | VARCHAR(20) | 否 | CREATING / RUNNING / STOPPED / PARTIAL / ERROR / DELETED |
| description | VARCHAR(500) | 是 | 描述 |
| owner_id | BIGINT | 否 | 创建人/负责人用户 ID |
| owner_name | VARCHAR(50) | 是 | 负责人名称快照 |
| network_id | VARCHAR(128) | 是 | Docker 网络 ID |
| network_name | VARCHAR(128) | 是 | 专属网络名 `bd-net-{id}` |
| node_count | INT | 否 | 节点数 |
| cpu_limit | DECIMAL(6,2) | 是 | 所有节点 CPU 总和 |
| memory_limit_mb | INT | 是 | 所有节点内存总和 |
| ssh_trust | TINYINT(1) | 否 | 是否请求自动 SSH 互信 |
| error_message | VARCHAR(1000) | 是 | 失败原因或运行警告 |
| start_time | DATETIME | 是 | 最近启动时间 |
| stop_time | DATETIME | 是 | 最近停止时间 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`uk_bigdata_cluster_code`、`idx_bigdata_cluster_owner(owner_id, deleted)`、`idx_bigdata_cluster_status(status, deleted)`、`idx_bigdata_cluster_mode(mode)`、`idx_bigdata_cluster_create(create_time)`。

## 6. bigdata_cluster_node 集群节点

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| cluster_id | BIGINT | 否 | 所属集群 |
| node_name | VARCHAR(32) | 否 | 节点名（DNS/SSH 使用） |
| hostname | VARCHAR(64) | 是 | 容器 hostname |
| container_id | VARCHAR(128) | 是 | Docker 容器 ID |
| container_name | VARCHAR(128) | 是 | 容器名 `bd-c{clusterId}-{node}` |
| image_name | VARCHAR(191) | 否 | 实际镜像仓库 |
| image_tag | VARCHAR(128) | 是 | 实际 Tag |
| role | VARCHAR(32) | 是 | 节点角色（不假设镜像内部角色） |
| ip_address | VARCHAR(64) | 是 | 容器在专属网络中的 IP |
| ssh_port | INT | 是 | 若映射了 22 端口，记录宿主机端口 |
| host_ports | TEXT | 是 | JSON：端口映射数组 |
| env_json | TEXT | 是 | JSON：环境变量对象 |
| volume_json | TEXT | 是 | JSON：命名卷配置数组 |
| startup_command | VARCHAR(500) | 是 | 启动命令覆盖 |
| cpu_limit | DECIMAL(6,2) | 是 | CPU 核数 |
| memory_limit_mb | INT | 是 | 内存 MB |
| disk_gb | INT | 否 | 磁盘容量预设 GB |
| disk_quota_applied | TINYINT(1) | 否 | Docker 是否实际应用磁盘配额（0/1） |
| status | VARCHAR(20) | 否 | CREATING / CREATED / RUNNING / STOPPED / MISSING / ERROR |
| error_message | VARCHAR(1000) | 是 | 节点错误 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`idx_bigdata_node_cluster(cluster_id, deleted)`、`idx_bigdata_node_container(container_id)`、`idx_bigdata_node_status(status)`。

`container_id` 与 `cluster_id` 共同记录"容器属于哪个集群"；容器上还有 Docker Label `com.bigdata.training.clusterId`，删除前双重校验。

## 7. bigdata_task 实训任务

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| task_name | VARCHAR(100) | 否 | 任务名称 |
| task_desc | TEXT | 是 | 任务描述 |
| task_type | VARCHAR(32) | 否 | HADOOP / SPARK / HIVE / LINUX / CUSTOM |
| cluster_id | BIGINT | 否 | 关联集群 |
| creator_id | BIGINT | 否 | 创建人 |
| creator_name | VARCHAR(50) | 是 | 创建人快照 |
| status | VARCHAR(20) | 否 | DRAFT / RUNNING / FINISHED |
| progress | INT | 否 | 0-100，学生进度平均值 |
| assign_count | INT | 否 | 分配学生数 |
| start_time | DATETIME | 是 | 开始时间（首次分配） |
| end_time | DATETIME | 是 | 结束时间 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`idx_bigdata_task_cluster(cluster_id, deleted)`、`idx_bigdata_task_creator(creator_id, deleted)`、`idx_bigdata_task_status(status, deleted)`、`idx_bigdata_task_create(create_time)`。

## 8. bigdata_task_user 任务学生关联

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| task_id | BIGINT | 否 | 任务 ID |
| user_id | BIGINT | 否 | 学生 ID |
| user_name | VARCHAR(50) | 是 | 学生姓名快照 |
| assign_time | DATETIME | 是 | 分配时间 |
| finish_time | DATETIME | 是 | 完成时间 |
| progress | INT | 否 | 该学生进度 |
| status | VARCHAR(20) | 否 | ASSIGNED / FINISHED |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`uk_bigdata_task_user(task_id, user_id)`、`idx_bigdata_task_user_user(user_id, deleted)`、`idx_bigdata_task_user_status(status)`。

学生访问集群的判定：存在 `status = RUNNING` 的任务，且该任务在 `bigdata_task_user` 中分配给该学生。

## 9. bigdata_service question 可视化服务

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| service_name | VARCHAR(64) | 否 | 服务名称 |
| image_name | VARCHAR(191) | 否 | 实际镜像仓库 |
| image_tag | VARCHAR(128) | 是 | 实际 Tag |
| container_id | VARCHAR(128) | 是 | Docker 容器 ID |
| container_name | VARCHAR(128) | 是 | 容器名 `bd-question-{id}` |
| cluster_id | BIGINT | 是 | 主关联集群；可视化容器可不关联 |
| owner_id | BIGINT | 是 | 创建人（无集群可视化容器的权限依据） |
| owner_name | VARCHAR(50) | 是 | 创建人名称快照 |
| internal_port | INT | 否 | 可视化内部端口（管理员预设） |
| host_port | INT | 是 | 宿主机端口；可为空，由 Docker 分配 |
| access_path | VARCHAR(64) | 是 | Nginx 访问前缀，默认 `visual/{id}` |
| health_path | VARCHAR(255) | 否 | 健康检查路径（管理员预设） |
| health_status | VARCHAR(20) | 否 | HEALTHY / UNHEALTHY / UNKNOWN |
| status | VARCHAR(20) | 否 | CREATING / RUNNING / STOPPED / ERROR |
| env_json | TEXT | 是 | 用户环境变量 |
| volume_json | TEXT | 是 | 命名卷配置 |
| startup_command | VARCHAR(500) | 是 | 启动命令覆盖 |
| proxy_enabled | TINYINT(1) | 否 | Nginx 反向代理是否生效 |
| error_message | VARCHAR(1000) | 是 | 健康/代理错误 |
| last_health_check | DATETIME | 是 | 最后健康检查时间 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`idx_bigdata_service_cluster(cluster_id, deleted)`、`idx_bigdata_service_status(status, deleted)`。

平台会向容器注入 `BIGDATA_CLUSTER_IDS`、`BIGDATA_CLUSTER_NAMES`、`BIGDATA_CLUSTER_NETWORKS`、`BIGDATA_CLUSTERS_JSON`，具体数据交互协议由 question 自己决定。

## 10. bigdata_service_cluster 服务与集群多对多

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| service_id | BIGINT | 否 | 服务 ID |
| cluster_id | BIGINT | 否 | 集群 ID |
| create_time | DATETIME | 否 | 创建时间 |

索引：`uk_bigdata_service_cluster(service_id, cluster_id)`、`idx_bigdata_service_cluster_cluster(cluster_id)`。

## 11. bigdata_task_file 任务资料

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| task_id | BIGINT | 否 | 任务 ID |
| original_name | VARCHAR(255) | 否 | 原始文件名 |
| stored_name | VARCHAR(255) | 否 | 服务端存储文件名（UUID） |
| content_type | VARCHAR(100) | 是 | MIME 类型 |
| file_size | BIGINT | 否 | 文件大小（字节） |
| uploader_id | BIGINT | 是 | 上传教师 ID |
| uploader_name | VARCHAR(50) | 是 | 上传人名称 |
| create_time | DATETIME | 否 | 上传时间 |

索引：`idx_task_file_task(task_id)`。文件正文存储在 `UPLOAD_DIR`（默认 `./uploads`，Compose 为 `/app/uploads`）。

## 12. bigdata_operation_log 操作日志

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| user_id | BIGINT | 是 | 操作用户 |
| username | VARCHAR(50) | 是 | 用户名快照 |
| module | VARCHAR(32) | 是 | 认证/镜像/集群/容器/任务/可视化/用户/设置 |
| action | VARCHAR(64) | 是 | 动作 |
| description | VARCHAR(500) | 是 | 描述 |
| method | VARCHAR(255) | 是 | 后端方法 |
| request_uri | VARCHAR(255) | 是 | 请求 URI |
| request_method | VARCHAR(16) | 是 | HTTP 方法 |
| request_params | TEXT | 是 | 请求参数（密码脱敏，截断） |
| ip | VARCHAR(64) | 是 | 客户端 IP |
| status | VARCHAR(20) | 否 | SUCCESS / FAIL |
| error_message | VARCHAR(1000) | 是 | 失败原因 |
| duration_ms | BIGINT | 是 | 耗时 |
| create_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

索引：`idx_bigdata_log_user(user_id)`、`idx_bigdata_log_time(create_time)`、`idx_bigdata_log_module(module)`、`idx_bigdata_log_status(status)`。

## 13. sys_config 系统配置

| 字段 | 类型 | 允许空 | 说明 |
| --- | --- | --- | --- |
| id | BIGINT | 否 | 主键 |
| config_key | VARCHAR(100) | 否 | 配置键，唯一 |
| config_value | TEXT | 是 | 配置值 |
| description | VARCHAR(255) | 是 | 描述 |
| create_time / update_time | DATETIME | 否 | 时间 |
| deleted | TINYINT(1) | 否 | 逻辑删除 |

内置配置：

- `platform.name`
- `terminal.idleMinutes`
- `terminal.maxSessionsPerUser`
- `task.defaultType`
- `harbor.enabled`：Harbor 功能开关，默认 `false`
- `harbor.url` / `harbor.project` / `harbor.username`
- `harbor.password`：AES-GCM 加密后的 Harbor 密码，不返回前端

Docker 地址、JWT 密钥、数据库密码等敏感配置**不放在该表**，只从环境变量读取。

## 兼容性说明

- 所有表使用 `ENGINE=InnoDB DEFAULT CHARSET=utf8mb4`。
- 不使用 MySQL 8 的窗口函数、CTE、`CHECK` 约束、函数索引、`JSON_TABLE` 等。
- `TEXT` 字段不使用默认值。
- 初始化脚本使用 `CREATE TABLE IF NOT EXISTS` 和 `INSERT IGNORE`，重复执行不会覆盖已修改密码。
- 重新初始化需要清空 MySQL 数据卷（`docker volume rm swybigdata-mysql-data`），否则 `IF NOT EXISTS` 会跳过建表。


## v1.3 迁移

已有 v1.2 数据库执行：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.3.sql
```

新增：

- `bigdata_image.default_hostname`
- `bigdata_task_file` 表（任务书/环境说明等附件）

## v1.2 迁移

已有 v1.1 数据库执行：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.2.sql
```

新增：

- `bigdata_image.service_internal_port`
- `bigdata_image.service_health_path`
- `bigdata_service.owner_id`
- `bigdata_service.owner_name`

## v1.1 迁移

已有数据库执行：

```bash
mysql -uroot -p bigdata_training < swyBigdataSystem/src/main/resources/db/migration-v1.1.sql
```

新增：

- `bigdata_image.default_cpu`
- `bigdata_image.default_memory_mb`
- `bigdata_image.default_disk_gb`
- `bigdata_cluster_node.disk_gb`
- `bigdata_cluster_node.disk_quota_applied`

MySQL 5.7 不支持 `ADD COLUMN IF NOT EXISTS`，重复执行会提示列已存在，可忽略。
