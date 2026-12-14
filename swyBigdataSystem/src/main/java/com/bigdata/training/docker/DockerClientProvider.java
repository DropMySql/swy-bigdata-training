package com.bigdata.training.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.okhttp.OkDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import com.bigdata.training.common.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;

/**
 * Docker 客户端提供者。客户端只允许在后端进程内使用，绝不暴露给浏览器。
 */
@Component
public class DockerClientProvider {

    private static final Logger log = LoggerFactory.getLogger(DockerClientProvider.class);

    private final AppProperties properties;
    private volatile DockerClient dockerClient;
    private volatile String initError;

    public DockerClientProvider(AppProperties properties) {
        this.properties = properties;
    }

    @PostConstruct
    public void init() {
        try {
            DefaultDockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                    .withDockerHost(properties.getDocker().getHost())
                    .withApiVersion(properties.getDocker().getApiVersion())
                    .withDockerTlsVerify(false)
                    .build();
            DockerHttpClient httpClient = new OkDockerHttpClient.Builder()
                    .dockerHost(config.getDockerHost())
                    .sslConfig(config.getSSLConfig())
                    .connectTimeout(properties.getDocker().getConnectTimeoutSeconds() * 1000)
                    .readTimeout(properties.getDocker().getResponseTimeoutSeconds() * 1000)
                    .build();
            this.dockerClient = DockerClientBuilder.getInstance(config)
                    .withDockerHttpClient(httpClient)
                    .build();
            log.info("Docker 客户端已初始化，host={}, apiVersion={}",
                    properties.getDocker().getHost(), properties.getDocker().getApiVersion());
        } catch (Exception e) {
            this.initError = e.getMessage();
            log.error("Docker 客户端初始化失败: {}", e.getMessage(), e);
        }
    }

    public DockerClient getClient() {
        if (dockerClient == null) {
            throw new com.bigdata.training.common.BusinessException(503,
                    "Docker 客户端不可用: " + (initError == null ? "未初始化" : initError));
        }
        return dockerClient;
    }

    public boolean isInitialized() {
        return dockerClient != null;
    }

    public String getInitError() {
        return initError;
    }

    @PreDestroy
    public void close() {
        if (dockerClient != null) {
            try {
                dockerClient.close();
            } catch (Exception ignored) {
                // 忽略关闭异常
            }
        }
    }
}
