-- v1.2：可视化镜像预设 + 可视化容器创建人
-- MySQL 5.7 不支持 ADD COLUMN IF NOT EXISTS；重复执行会提示列已存在，可忽略。

ALTER TABLE `bigdata_image`
  ADD COLUMN `service_internal_port` INT(11) DEFAULT NULL COMMENT '可视化镜像预设内部端口' AFTER `startup_command`,
  ADD COLUMN `service_health_path` VARCHAR(255) DEFAULT NULL COMMENT '可视化镜像预设健康检查路径' AFTER `service_internal_port`;

ALTER TABLE `bigdata_service`
  ADD COLUMN `owner_id` BIGINT(20) DEFAULT NULL COMMENT '创建人' AFTER `cluster_id`,
  ADD COLUMN `owner_name` VARCHAR(50) DEFAULT NULL COMMENT '创建人名称快照' AFTER `owner_id`;
