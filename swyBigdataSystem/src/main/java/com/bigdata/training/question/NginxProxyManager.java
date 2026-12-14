package com.bigdata.training.question;

import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.docker.ExecResult;
import com.bigdata.training.entity.BigdataService;
import com.github.dockerjava.api.model.Container;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 生成 question 服务的 Nginx location 配置。
 *
 * 两种模式：
 * - docker：写入 Nginx 容器并热加载（默认，适合 Docker Compose）
 * - host：写入宿主机配置目录并执行 nginx -s reload（适合直接 java -jar 部署）
 */
@Component
public class NginxProxyManager {

    private static final Logger log = LoggerFactory.getLogger(NginxProxyManager.class);

    private final DockerService dockerService;
    private final AppProperties properties;

    public NginxProxyManager(DockerService dockerService, AppProperties properties) {
        this.dockerService = dockerService;
        this.properties = properties;
    }

    public boolean isAvailable() {
        if (!properties.getNginx().isEnabled()) {
            return false;
        }
        if ("host".equalsIgnoreCase(properties.getNginx().getMode())) {
            return Files.isDirectory(Paths.get(properties.getNginx().getHostConfigDir()));
        }
        try {
            return findNginxContainer() != null;
        } catch (Exception e) {
            return false;
        }
    }

    public void apply(BigdataService service) {
        if (!properties.getNginx().isEnabled()) {
            throw new BusinessException("Nginx 反向代理未启用");
        }
        if ("host".equalsIgnoreCase(properties.getNginx().getMode())) {
            applyHost(service);
        } else {
            applyDocker(service);
        }
    }

    private void applyDocker(BigdataService service) {
        Container nginx = findNginxContainer();
        if (nginx == null) {
            throw new BusinessException("未找到 Nginx 容器 " + properties.getNginx().getContainerName()
                    + "，请先启动网关服务");
        }
        String containerId = nginx.getId();
        String configDir = properties.getNginx().getConfigDir();
        String fileName = fileName(service);
        ExecResult mkdir = dockerService.execInContainer(containerId, "mkdir -p " + configDir);
        if (!mkdir.isSuccess()) {
            throw new BusinessException("创建 Nginx 配置目录失败: " + safe(mkdir.getOutput()));
        }
        byte[] tar = tar(fileName, buildConfig(service, false));
        dockerService.copyTarToContainer(containerId, configDir, tar);
        ExecResult test = dockerService.execInContainer(containerId, "nginx -t");
        if (!test.isSuccess()) {
            dockerService.removeContainerFile(containerId, configDir + "/" + fileName);
            throw new BusinessException("Nginx 配置校验失败: " + safe(test.getOutput()));
        }
        if (properties.getNginx().isReload()) {
            ExecResult reload = dockerService.execInContainer(containerId, "nginx -s reload");
            if (!reload.isSuccess()) {
                throw new BusinessException("Nginx 热加载失败: " + safe(reload.getOutput()));
            }
        }
        log.info("question 反向代理已生效 serviceId={}, path={}", service.getId(), service.getAccessPath());
    }

    private void applyHost(BigdataService service) {
        Path directory = Paths.get(properties.getNginx().getHostConfigDir());
        Path file = directory.resolve(fileName(service));
        try {
            Files.createDirectories(directory);
            Files.write(file, buildConfig(service, true).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (Exception e) {
            throw new BusinessException("写入宿主机 Nginx 配置失败: " + e.getMessage());
        }
        if (!properties.getNginx().isReload()) {
            return;
        }
        ExecResult test = runHostNginx("-t");
        if (!test.isSuccess()) {
            try {
                Files.deleteIfExists(file);
            } catch (Exception ignored) {
                // 忽略
            }
            throw new BusinessException("Nginx 配置校验失败: " + safe(test.getOutput()));
        }
        ExecResult reload = runHostNginx("-s", "reload");
        if (!reload.isSuccess()) {
            throw new BusinessException("Nginx 热加载失败: " + safe(reload.getOutput()));
        }
        log.info("question 反向代理已生效（host 模式）serviceId={}, path={}", service.getId(), service.getAccessPath());
    }

    public void remove(Long serviceId) {
        if (!properties.getNginx().isEnabled()) {
            return;
        }
        try {
            String fileName = "question-" + serviceId + ".conf";
            if ("host".equalsIgnoreCase(properties.getNginx().getMode())) {
                Path file = Paths.get(properties.getNginx().getHostConfigDir()).resolve(fileName);
                Files.deleteIfExists(file);
                if (properties.getNginx().isReload()) {
                    runHostNginx("-s", "reload");
                }
                return;
            }
            Container nginx = findNginxContainer();
            if (nginx == null) {
                return;
            }
            String path = properties.getNginx().getConfigDir() + "/" + fileName;
            dockerService.removeContainerFile(nginx.getId(), path);
            if (properties.getNginx().isReload()) {
                dockerService.execInContainer(nginx.getId(), "nginx -s reload");
            }
        } catch (Exception e) {
            log.warn("删除 Nginx 配置失败 serviceId={}: {}", serviceId, e.getMessage());
        }
    }

    public void regenerate(List<BigdataService> services) {
        if (!isAvailable()) {
            return;
        }
        for (BigdataService service : services) {
            try {
                apply(service);
            } catch (Exception e) {
                log.warn("重建 question 反向代理失败 serviceId={}: {}", service.getId(), e.getMessage());
            }
        }
    }

    private Container findNginxContainer() {
        List<Container> containers = dockerService.listContainers(true);
        for (Container container : containers) {
            if (container.getNames() == null) {
                continue;
            }
            for (String name : container.getNames()) {
                if (name.replaceFirst("^/", "").equals(properties.getNginx().getContainerName())) {
                    return container;
                }
            }
        }
        return null;
    }

    private String buildConfig(BigdataService service, boolean hostMode) {
        String path = service.getAccessPath() == null ? "visual/" + service.getId() : service.getAccessPath();
        String upstream;
        if (hostMode) {
            String ip = dockerService.containerIp(service.getContainerId(),
                    properties.getQuestion().getPlatformNetwork());
            if (ip == null || ip.isEmpty()) {
                throw new BusinessException("无法获取 question 容器 IP，宿主机 Nginx 无法反向代理");
            }
            upstream = "http://" + ip + ":" + service.getInternalPort();
        } else {
            upstream = "http://" + service.getContainerName() + ":" + service.getInternalPort();
        }
        StringBuilder config = new StringBuilder();
        config.append("# managed by swy-bigdata-system, service=").append(service.getId()).append("\n");
        config.append("location = /").append(path).append(" { return 301 /").append(path).append("/; }\n");
        config.append("location /").append(path).append("/ {\n");
        if (!hostMode) {
            config.append("    resolver 127.0.0.11 valid=10s ipv6=off;\n");
        }
        config.append("    set $bd_question_upstream ").append(upstream).append(";\n");
        config.append("    rewrite ^/").append(path).append("/(.*)$ /$1 break;\n");
        config.append("    proxy_pass $bd_question_upstream$uri$is_args$args;\n");
        config.append("    proxy_http_version 1.1;\n");
        config.append("    proxy_set_header Host $host;\n");
        config.append("    proxy_set_header X-Real-IP $remote_addr;\n");
        config.append("    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;\n");
        config.append("    proxy_set_header X-Forwarded-Proto $scheme;\n");
        config.append("    proxy_set_header X-Forwarded-Prefix /").append(path).append(";\n");
        config.append("    proxy_set_header Upgrade $http_upgrade;\n");
        config.append("    proxy_set_header Connection \"upgrade\";\n");
        config.append("    proxy_read_timeout 3600s;\n");
        config.append("    proxy_send_timeout 3600s;\n");
        config.append("    proxy_buffering off;\n");
        config.append("    client_max_body_size 20m;\n");
        config.append("}\n");
        return config.toString();
    }

    private byte[] tar(String fileName, String content) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            TarArchiveOutputStream tar = new TarArchiveOutputStream(output);
            tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            TarArchiveEntry entry = new TarArchiveEntry(fileName);
            entry.setSize(bytes.length);
            entry.setMode(0644);
            tar.putArchiveEntry(entry);
            tar.write(bytes);
            tar.closeArchiveEntry();
            tar.finish();
            tar.close();
            return output.toByteArray();
        } catch (Exception e) {
            throw new BusinessException("生成 Nginx 配置包失败: " + e.getMessage());
        }
    }

    private ExecResult runHostNginx(String... args) {
        try {
            String binary = properties.getNginx().getBinary();
            ProcessBuilder builder = new ProcessBuilder();
            builder.command(binary);
            for (String arg : args) {
                builder.command().add(arg);
            }
            builder.redirectErrorStream(true);
            Process process = builder.start();
            String output;
            try (InputStream input = process.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int read;
                while ((read = input.read(chunk)) > 0) {
                    buffer.write(chunk, 0, read);
                }
                output = buffer.toString(StandardCharsets.UTF_8.name());
            }
            boolean finished = process.waitFor(15, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return new ExecResult(-1, output + "\n[Nginx 命令超时]");
            }
            return new ExecResult(process.exitValue(), output);
        } catch (Exception e) {
            return new ExecResult(-1, e.getMessage() == null ? "执行 nginx 失败" : e.getMessage());
        }
    }

    private String fileName(BigdataService service) {
        return "question-" + service.getId() + ".conf";
    }

    private String safe(String value) {
        if (value == null) {
            return "";
        }
        String oneLine = value.replaceAll("[\\r\\n]+", " ").trim();
        return oneLine.length() > 500 ? oneLine.substring(0, 500) : oneLine;
    }
}
