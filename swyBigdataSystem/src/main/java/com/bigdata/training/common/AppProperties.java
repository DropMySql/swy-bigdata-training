package com.bigdata.training.common;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 平台配置。Docker 地址、JWT 密钥等敏感项只允许通过环境变量覆盖。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Docker docker = new Docker();
    private Terminal terminal = new Terminal();
    private Nginx nginx = new Nginx();
    private Monitor monitor = new Monitor();
    private Cluster cluster = new Cluster();
    private Question question = new Question();
    private Platform platform = new Platform();

    @Data
    public static class Jwt {
        private String secret;
        private long expirationSeconds = 28800;
        private String issuer = "swy-bigdata-training";
    }

    @Data
    public static class Docker {
        private String host = "unix:///var/run/docker.sock";
        private String apiVersion = "1.41";
        private int connectTimeoutSeconds = 10;
        private int responseTimeoutSeconds = 120;
    }

    @Data
    public static class Terminal {
        private int ticketTtlSeconds = 60;
        private int idleMinutes = 30;
        private int maxSessionsPerUser = 5;
        private int maxTotalSessions = 50;
        private int maxDurationMinutes = 240;
    }

    @Data
    public static class Nginx {
        private boolean enabled = true;
        /** docker：写入 Nginx 容器；host：写入宿主机目录并执行 nginx -s reload；disabled 由 enabled 控制 */
        private String mode = "docker";
        private String containerName = "bigdata-nginx";
        private String configDir = "/etc/nginx/question.d";
        private String hostConfigDir = "/etc/nginx/question.d";
        private String binary = "nginx";
        private String publicPrefix = "/visual";
        private boolean reload = true;
    }

    @Data
    public static class Monitor {
        private String diskPath = "/";
    }

    @Data
    public static class Cluster {
        private int maxNodes = 6;
        private double minCpu = 0.1;
        private double maxCpu = 8;
        private int minMemoryMb = 128;
        private int maxMemoryMb = 16384;
        private int maxTotalMemoryMb = 24576;
        private String volumePrefix = "bd";
    }

    @Data
    public static class Question {
        /** 后端可以直连容器 IP 时留空；后端与 Docker 网络不通时配置可从宿主机访问的健康检查地址 */
        private String healthHost;
        private int healthConnectTimeoutSeconds = 3;
        private int healthReadTimeoutSeconds = 3;
        private String platformNetwork = "bigdata-platform";
    }

    @Data
    public static class Platform {
        private String name = "轻量化大数据实训管理系统";
        private String version = "1.0.0";
        private int defaultPageSize = 10;
        private int maxPageSize = 100;
        /** 浏览器可直接访问的宿主机地址，用于生成 question 直连地址，例如 192.168.100.200 */
        private String publicHost;
    }
}
