-- ============================================================
-- 初始化数据（可重复执行，不覆盖已修改的密码与配置）
-- 默认账号：admin/admin123、teacher/teacher123、student/student123
-- 生产环境请登录后立即修改密码
-- ============================================================
USE `bigdata_training`;
SET NAMES utf8mb4;

INSERT IGNORE INTO `sys_role` (`id`, `role_code`, `role_name`, `description`) VALUES
(1, 'ADMIN', '管理员', '管理所有用户、镜像、集群、任务与系统配置'),
(2, 'TEACHER', '教师', '创建实训任务与集群、分配学生、查看实训状态'),
(3, 'STUDENT', '学生', '查看分配任务、进入授权集群、使用终端与可视化服务');

INSERT IGNORE INTO `sys_user` (`id`, `username`, `password`, `real_name`, `email`, `status`) VALUES
(1, 'admin', '$2a$10$CiH.uQuck7NXfdHr9.fbrue9ph1yHmedUEFamO53rNCkt93Vcqype', '系统管理员', 'admin@example.com', 1),
(2, 'teacher', '$2a$10$FmQ40GliSQjCle3kB8yqx.8KxaLJPjY1N3OJwqY0OHXEm3g/n8.hu', '实训教师', 'teacher@example.com', 1),
(3, 'student', '$2a$10$smH6YpP2dxKxLHj1xCyv8ux.Qh4Im1DPcBM.g3W7o9yiB6dSCjgMq', '实训学生', 'student@example.com', 1);

INSERT IGNORE INTO `sys_user_role` (`id`, `user_id`, `role_id`) VALUES
(1, 1, 1),
(2, 2, 2),
(3, 3, 3);

-- 七个预置镜像配置。image_name 是逻辑名称，本地实际名称由“识别本地镜像”写入 resolved_name。
INSERT IGNORE INTO `bigdata_image`
(`id`, `image_name`, `image_tag`, `display_name`, `purpose`, `node_role`, `cluster_mode`, `preset`, `description`) VALUES
(1, 'bigdata1', 'latest', '大数据环境镜像 1', 'BIGDATA', NULL, 'PREINSTALLED', 1, '预装大数据环境基础镜像，节点角色由管理员配置'),
(2, 'bigdata2', 'latest', '大数据环境镜像 2', 'BIGDATA', NULL, 'PREINSTALLED', 1, '预装大数据环境基础镜像，节点角色由管理员配置'),
(3, 'bigdata3', 'latest', '大数据环境镜像 3', 'BIGDATA', NULL, 'PREINSTALLED', 1, '预装大数据环境基础镜像，节点角色由管理员配置'),
(4, 'master', 'latest', '组件安装练习 master', 'PRACTICE', 'MASTER', 'PRACTICE', 1, '从零安装大数据组件的 master 节点镜像'),
(5, 'slave1', 'latest', '组件安装练习 slave1', 'PRACTICE', 'WORKER', 'PRACTICE', 1, '从零安装大数据组件的 slave1 节点镜像'),
(6, 'slave2', 'latest', '组件安装练习 slave2', 'PRACTICE', 'WORKER', 'PRACTICE', 1, '从零安装大数据组件的 slave2 节点镜像'),
(7, 'question', 'latest', 'question 可视化服务', 'QUESTION', NULL, 'QUESTION', 1, '可视化服务镜像，内部端口与健康检查路径必须由管理员按实际镜像配置');

INSERT IGNORE INTO `sys_config` (`id`, `config_key`, `config_value`, `description`) VALUES
(1, 'platform.name', '轻量化大数据实训管理系统', '平台显示名称'),
(2, 'terminal.idleMinutes', '30', '终端空闲超时时间（分钟）'),
(3, 'terminal.maxSessionsPerUser', '5', '单用户最大终端会话数'),
(4, 'task.defaultType', 'HADOOP', '新建任务默认类型'),
(5, 'harbor.enabled', 'false', '是否启用内网 Harbor 拉取'),
(6, 'harbor.url', '', 'Harbor 地址，例如 https://harbor.example.com'),
(7, 'harbor.project', '', 'Harbor 项目名称'),
(8, 'harbor.username', '', 'Harbor 用户名'),
(9, 'harbor.password', '', 'Harbor 密码（AES-GCM 加密存储，不会返回前端）');
