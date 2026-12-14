-- ============================================================
-- v1.1 迁移：环境配置中心（镜像预设 CPU/内存/磁盘）
-- 适用于已经初始化过的 MySQL 5.7 数据库。
-- MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS，重复执行会报列已存在，
-- 可忽略“Duplicate column name”错误，或先执行 SHOW COLUMNS 检查。
-- ============================================================
USE `bigdata_training`;

ALTER TABLE `bigdata_image`
  ADD COLUMN `default_cpu` DECIMAL(4,2) NOT NULL DEFAULT 1.00 COMMENT '环境配置中心：预设 CPU 核数' AFTER `startup_command`,
  ADD COLUMN `default_memory_mb` INT(11) NOT NULL DEFAULT 1024 COMMENT '环境配置中心：预设内存 MB' AFTER `default_cpu`,
  ADD COLUMN `default_disk_gb` INT(11) NOT NULL DEFAULT 10 COMMENT '环境配置中心：预设磁盘容量 GB' AFTER `default_memory_mb`;

ALTER TABLE `bigdata_cluster_node`
  ADD COLUMN `disk_gb` INT(11) NOT NULL DEFAULT 10 COMMENT '节点磁盘容量预设 GB' AFTER `memory_limit_mb`,
  ADD COLUMN `disk_quota_applied` TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'Docker 是否实际应用磁盘配额' AFTER `disk_gb`;
