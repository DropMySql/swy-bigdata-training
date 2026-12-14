-- v1.3：环境预设主机名 + 任务资料附件
ALTER TABLE `bigdata_image`
  ADD COLUMN `default_hostname` VARCHAR(63) DEFAULT NULL COMMENT '创建环境时预设主机名' AFTER `default_disk_gb`;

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
