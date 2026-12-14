package com.bigdata.training.common;

/**
 * 全局常量：角色、业务状态、Docker 标签、配置键。
 */
public final class Constants {

    private Constants() {
    }

    // 角色编码
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_TEACHER = "TEACHER";
    public static final String ROLE_STUDENT = "STUDENT";

    // 用户状态
    public static final int USER_ENABLED = 1;
    public static final int USER_DISABLED = 0;

    // 集群模式
    public static final String MODE_PREINSTALLED = "PREINSTALLED";
    public static final String MODE_PRACTICE = "PRACTICE";

    // 镜像用途
    public static final String PURPOSE_BIGDATA = "BIGDATA";
    public static final String PURPOSE_PRACTICE = "PRACTICE";
    public static final String PURPOSE_QUESTION = "QUESTION";

    // 集群/节点状态
    public static final String STATUS_CREATING = "CREATING";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_STOPPED = "STOPPED";
    public static final String STATUS_PARTIAL = "PARTIAL";
    public static final String STATUS_ERROR = "ERROR";
    public static final String STATUS_DELETED = "DELETED";

    // 任务状态
    public static final String TASK_DRAFT = "DRAFT";
    public static final String TASK_RUNNING = "RUNNING";
    public static final String TASK_FINISHED = "FINISHED";

    // 可视化服务状态
    public static final String SERVICE_CREATING = "CREATING";
    public static final String SERVICE_RUNNING = "RUNNING";
    public static final String SERVICE_STOPPED = "STOPPED";
    public static final String SERVICE_ERROR = "ERROR";

    // 健康状态
    public static final String HEALTH_HEALTHY = "HEALTHY";
    public static final String HEALTH_UNHEALTHY = "UNHEALTHY";
    public static final String HEALTH_UNKNOWN = "UNKNOWN";

    // Docker 资源归属标签
    public static final String LABEL_MANAGED = "com.bigdata.training.managed";
    public static final String LABEL_CLUSTER_ID = "com.bigdata.training.clusterId";
    public static final String LABEL_NODE_ID = "com.bigdata.training.nodeId";
    public static final String LABEL_NODE_NAME = "com.bigdata.training.nodeName";
    public static final String LABEL_SERVICE_ID = "com.bigdata.training.serviceId";
    public static final String LABEL_MODE = "com.bigdata.training.mode";
    public static final String LABEL_ROLE = "com.bigdata.training.role";
    public static final String LABEL_CREATED_BY = "com.bigdata.training.createdBy";

    // 系统配置键
    public static final String CONFIG_PLATFORM_NAME = "platform.name";
    public static final String CONFIG_TERMINAL_IDLE = "terminal.idleMinutes";
    public static final String CONFIG_TERMINAL_MAX_PER_USER = "terminal.maxSessionsPerUser";
    public static final String CONFIG_TASK_DEFAULT_TYPE = "task.defaultType";

    // Harbor 配置键
    public static final String CONFIG_HARBOR_ENABLED = "harbor.enabled";
    public static final String CONFIG_HARBOR_URL = "harbor.url";
    public static final String CONFIG_HARBOR_PROJECT = "harbor.project";
    public static final String CONFIG_HARBOR_USERNAME = "harbor.username";
    public static final String CONFIG_HARBOR_PASSWORD = "harbor.password";

    // 平台网络（question 容器与 Nginx 共享）
    public static final String PLATFORM_NETWORK_DEFAULT = "bigdata-platform";
}
