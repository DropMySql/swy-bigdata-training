-- ============================================================
-- 轻量化大数据实训管理系统 数据库初始化脚本
-- 兼容 MySQL 5.7 / InnoDB / utf8mb4
-- 不使用 MySQL 8.0 专有语法
-- ============================================================

CREATE DATABASE IF NOT EXISTS `bigdata_training`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;
USE `bigdata_training`;
SET NAMES utf8mb4;

-- 1. 用户表
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id` BIGINT(20) NOT NULL COMMENT '主键',
  `username` VARCHAR(50) NOT NULL COMMENT '登录用户名',
  `password` VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码',
  `real_name` VARCHAR(50) DEFAULT NULL COMMENT '姓名',
  `email` VARCHAR(100) DEFAULT NULL COMMENT '邮箱',
  `phone` VARCHAR(20) DEFAULT NULL COMMENT '手机号',
  `status` TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  `last_login_time` DATETIME DEFAULT NULL COMMENT '最后登录时间',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_username` (`username`),
  KEY `idx_sys_user_status` (`status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户';

-- 2. 角色表
CREATE TABLE IF NOT EXISTS `sys_role` (
  `id` BIGINT(20) NOT NULL,
  `role_code` VARCHAR(32) NOT NULL COMMENT 'ADMIN/TEACHER/STUDENT',
  `role_name` VARCHAR(50) NOT NULL,
  `description` VARCHAR(255) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统角色';

-- 3. 用户角色关联表
CREATE TABLE IF NOT EXISTS `sys_user_role` (
  `id` BIGINT(20) NOT NULL,
  `user_id` BIGINT(20) NOT NULL,
  `role_id` BIGINT(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_user_role` (`user_id`, `role_id`),
  KEY `idx_sys_user_role_role` (`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联';

-- 4. 镜像配置表
CREATE TABLE IF NOT EXISTS `bigdata_image` (
  `id` BIGINT(20) NOT NULL,
  `image_name` VARCHAR(191) NOT NULL COMMENT '平台配置的镜像名称',
  `image_tag` VARCHAR(128) NOT NULL DEFAULT 'latest',
  `resolved_name` VARCHAR(255) DEFAULT NULL COMMENT '本地实际识别到的镜像引用',
  `image_id` VARCHAR(128) DEFAULT NULL COMMENT 'Docker Image ID',
  `display_name` VARCHAR(100) DEFAULT NULL,
  `purpose` VARCHAR(20) NOT NULL DEFAULT 'BIGDATA' COMMENT 'BIGDATA/PRACTICE/QUESTION',
  `node_role` VARCHAR(32) DEFAULT NULL COMMENT '默认节点角色，可为空',
  `cluster_mode` VARCHAR(20) DEFAULT NULL COMMENT 'PREINSTALLED/PRACTICE/QUESTION',
  `preset` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否预置镜像',
  `description` VARCHAR(500) DEFAULT NULL,
  `startup_command` VARCHAR(500) DEFAULT NULL COMMENT '覆盖镜像启动 Cmd，空则用镜像默认值',
  `default_hostname` VARCHAR(63) DEFAULT NULL COMMENT '创建环境时预设主机名',
  `service_internal_port` INT(11) DEFAULT NULL COMMENT '可视化镜像预设内部端口',
  `service_health_path` VARCHAR(255) DEFAULT NULL COMMENT '可视化镜像预设健康检查路径',
  `default_cpu` DECIMAL(4,2) NOT NULL DEFAULT 1.00 COMMENT '环境配置中心：预设 CPU 核数',
  `default_memory_mb` INT(11) NOT NULL DEFAULT 1024 COMMENT '环境配置中心：预设内存 MB',
  `default_disk_gb` INT(11) NOT NULL DEFAULT 10 COMMENT '环境配置中心：预设磁盘容量 GB（尽力配额）',
  `size` BIGINT(20) DEFAULT 0 COMMENT '镜像大小（字节）',
  `image_created_at` DATETIME DEFAULT NULL,
  `exists_status` TINYINT(1) NOT NULL DEFAULT 0 COMMENT '本地是否存在',
  `last_check_time` DATETIME DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bigdata_image_ref` (`image_name`, `image_tag`),
  KEY `idx_bigdata_image_purpose` (`purpose`, `deleted`),
  KEY `idx_bigdata_image_preset` (`preset`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='镜像用途与节点角色配置';

-- 5. 集群表
CREATE TABLE IF NOT EXISTS `bigdata_cluster` (
  `id` BIGINT(20) NOT NULL,
  `cluster_name` VARCHAR(64) NOT NULL,
  `cluster_code` VARCHAR(40) NOT NULL,
  `mode` VARCHAR(20) NOT NULL COMMENT 'PREINSTALLED/PRACTICE',
  `status` VARCHAR(20) NOT NULL DEFAULT 'CREATING',
  `description` VARCHAR(500) DEFAULT NULL,
  `owner_id` BIGINT(20) NOT NULL,
  `owner_name` VARCHAR(50) DEFAULT NULL,
  `network_id` VARCHAR(128) DEFAULT NULL,
  `network_name` VARCHAR(128) DEFAULT NULL,
  `node_count` INT(11) NOT NULL DEFAULT 0,
  `cpu_limit` DECIMAL(6,2) DEFAULT 0,
  `memory_limit_mb` INT(11) DEFAULT 0,
  `ssh_trust` TINYINT(1) NOT NULL DEFAULT 1,
  `error_message` VARCHAR(1000) DEFAULT NULL,
  `start_time` DATETIME DEFAULT NULL,
  `stop_time` DATETIME DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bigdata_cluster_code` (`cluster_code`),
  KEY `idx_bigdata_cluster_owner` (`owner_id`, `deleted`),
  KEY `idx_bigdata_cluster_status` (`status`, `deleted`),
  KEY `idx_bigdata_cluster_mode` (`mode`),
  KEY `idx_bigdata_cluster_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='大数据实训集群';

-- 6. 集群节点表
CREATE TABLE IF NOT EXISTS `bigdata_cluster_node` (
  `id` BIGINT(20) NOT NULL,
  `cluster_id` BIGINT(20) NOT NULL,
  `node_name` VARCHAR(32) NOT NULL,
  `hostname` VARCHAR(64) DEFAULT NULL,
  `container_id` VARCHAR(128) DEFAULT NULL,
  `container_name` VARCHAR(128) DEFAULT NULL,
  `image_name` VARCHAR(191) NOT NULL,
  `image_tag` VARCHAR(128) DEFAULT NULL,
  `role` VARCHAR(32) DEFAULT NULL,
  `ip_address` VARCHAR(64) DEFAULT NULL,
  `ssh_port` INT(11) DEFAULT NULL,
  `host_ports` TEXT COMMENT 'JSON 端口映射',
  `env_json` TEXT COMMENT 'JSON 环境变量',
  `volume_json` TEXT COMMENT 'JSON 数据卷',
  `startup_command` VARCHAR(500) DEFAULT NULL,
  `cpu_limit` DECIMAL(6,2) DEFAULT 1.00,
  `memory_limit_mb` INT(11) DEFAULT 1024,
  `disk_gb` INT(11) NOT NULL DEFAULT 10 COMMENT '节点磁盘容量预设 GB',
  `disk_quota_applied` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Docker 是否实际应用磁盘配额',
  `status` VARCHAR(20) NOT NULL DEFAULT 'CREATING',
  `error_message` VARCHAR(1000) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_bigdata_node_cluster` (`cluster_id`, `deleted`),
  KEY `idx_bigdata_node_container` (`container_id`),
  KEY `idx_bigdata_node_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='集群节点与容器归属';

-- 7. 实训任务表
CREATE TABLE IF NOT EXISTS `bigdata_task` (
  `id` BIGINT(20) NOT NULL,
  `task_name` VARCHAR(100) NOT NULL,
  `task_desc` TEXT,
  `task_type` VARCHAR(32) NOT NULL,
  `cluster_id` BIGINT(20) NOT NULL,
  `creator_id` BIGINT(20) NOT NULL,
  `creator_name` VARCHAR(50) DEFAULT NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/RUNNING/FINISHED',
  `progress` INT(11) NOT NULL DEFAULT 0,
  `assign_count` INT(11) NOT NULL DEFAULT 0,
  `start_time` DATETIME DEFAULT NULL,
  `end_time` DATETIME DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_bigdata_task_cluster` (`cluster_id`, `deleted`),
  KEY `idx_bigdata_task_creator` (`creator_id`, `deleted`),
  KEY `idx_bigdata_task_status` (`status`, `deleted`),
  KEY `idx_bigdata_task_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训任务';

-- 8. 任务学生关联表
CREATE TABLE IF NOT EXISTS `bigdata_task_user` (
  `id` BIGINT(20) NOT NULL,
  `task_id` BIGINT(20) NOT NULL,
  `user_id` BIGINT(20) NOT NULL,
  `user_name` VARCHAR(50) DEFAULT NULL,
  `assign_time` DATETIME DEFAULT NULL,
  `finish_time` DATETIME DEFAULT NULL,
  `progress` INT(11) NOT NULL DEFAULT 0,
  `status` VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED' COMMENT 'ASSIGNED/FINISHED',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bigdata_task_user` (`task_id`, `user_id`),
  KEY `idx_bigdata_task_user_user` (`user_id`, `deleted`),
  KEY `idx_bigdata_task_user_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='任务分配学生';

-- 9. question 可视化服务表
CREATE TABLE IF NOT EXISTS `bigdata_service` (
  `id` BIGINT(20) NOT NULL,
  `service_name` VARCHAR(64) NOT NULL,
  `image_name` VARCHAR(191) NOT NULL,
  `image_tag` VARCHAR(128) DEFAULT NULL,
  `container_id` VARCHAR(128) DEFAULT NULL,
  `container_name` VARCHAR(128) DEFAULT NULL,
  `cluster_id` BIGINT(20) DEFAULT NULL COMMENT '主关联集群',
  `owner_id` BIGINT(20) DEFAULT NULL COMMENT '创建人',
  `owner_name` VARCHAR(50) DEFAULT NULL COMMENT '创建人名称快照',
  `internal_port` INT(11) NOT NULL COMMENT '容器内部端口，由管理员按实际镜像填写',
  `host_port` INT(11) DEFAULT NULL,
  `access_path` VARCHAR(64) DEFAULT NULL,
  `health_path` VARCHAR(255) NOT NULL COMMENT '健康检查路径',
  `health_status` VARCHAR(20) NOT NULL DEFAULT 'UNKNOWN',
  `status` VARCHAR(20) NOT NULL DEFAULT 'CREATING',
  `env_json` TEXT,
  `volume_json` TEXT,
  `startup_command` VARCHAR(500) DEFAULT NULL,
  `proxy_enabled` TINYINT(1) NOT NULL DEFAULT 0,
  `error_message` VARCHAR(1000) DEFAULT NULL,
  `last_health_check` DATETIME DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_bigdata_service_cluster` (`cluster_id`, `deleted`),
  KEY `idx_bigdata_service_status` (`status`, `deleted`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='question 可视化服务';

-- 10. 可视化服务与集群多对多关联
CREATE TABLE IF NOT EXISTS `bigdata_service_cluster` (
  `id` BIGINT(20) NOT NULL,
  `service_id` BIGINT(20) NOT NULL,
  `cluster_id` BIGINT(20) NOT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bigdata_service_cluster` (`service_id`, `cluster_id`),
  KEY `idx_bigdata_service_cluster_cluster` (`cluster_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='可视化服务关联多个集群';

-- 11. 任务资料附件
CREATE TABLE IF NOT EXISTS `bigdata_task_file` (
  `id` BIGINT(20) NOT NULL COMMENT '主键',
  `task_id` BIGINT(20) NOT NULL COMMENT '任务 ID',
  `original_name` VARCHAR(255) NOT NULL COMMENT '原始文件名',
  `stored_name` VARCHAR(255) NOT NULL COMMENT '存储文件名',
  `content_type` VARCHAR(100) DEFAULT NULL COMMENT 'MIME 类型',
  `file_size` BIGINT(20) NOT NULL DEFAULT 0 COMMENT '文件大小',
  `uploader_id` BIGINT(20) DEFAULT NULL COMMENT '上传人',
  `uploader_name` VARCHAR(50) DEFAULT NULL COMMENT '上传人名称',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '上传时间',
  PRIMARY KEY (`id`),
  KEY `idx_task_file_task` (`task_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='实训任务资料附件';

-- 12. 操作日志表
CREATE TABLE IF NOT EXISTS `bigdata_operation_log` (
  `id` BIGINT(20) NOT NULL,
  `user_id` BIGINT(20) DEFAULT NULL,
  `username` VARCHAR(50) DEFAULT NULL,
  `module` VARCHAR(32) DEFAULT NULL,
  `action` VARCHAR(64) DEFAULT NULL,
  `description` VARCHAR(500) DEFAULT NULL,
  `method` VARCHAR(255) DEFAULT NULL,
  `request_uri` VARCHAR(255) DEFAULT NULL,
  `request_method` VARCHAR(16) DEFAULT NULL,
  `request_params` TEXT,
  `ip` VARCHAR(64) DEFAULT NULL,
  `status` VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
  `error_message` VARCHAR(1000) DEFAULT NULL,
  `duration_ms` BIGINT(20) DEFAULT 0,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_bigdata_log_user` (`user_id`),
  KEY `idx_bigdata_log_time` (`create_time`),
  KEY `idx_bigdata_log_module` (`module`),
  KEY `idx_bigdata_log_status` (`status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志';

-- 13. 系统配置表
CREATE TABLE IF NOT EXISTS `sys_config` (
  `id` BIGINT(20) NOT NULL,
  `config_key` VARCHAR(100) NOT NULL,
  `config_value` TEXT,
  `description` VARCHAR(255) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted` TINYINT(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_sys_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统配置';
