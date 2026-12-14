package com.bigdata.training.system;

import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.dto.HarborConfigRequest;
import com.bigdata.training.dto.HarborPullRequest;
import com.bigdata.training.image.ImageService;
import com.bigdata.training.vo.HarborConfigVO;
import com.bigdata.training.vo.HarborPullResultVO;
import com.bigdata.training.vo.HarborTestResultVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 内网 Harbor 镜像拉取。默认关闭，只有管理员显式开启并填写地址/项目/账号后才能使用。
 */
@Service
public class HarborService {

    private static final Logger log = LoggerFactory.getLogger(HarborService.class);

    private final SysConfigService configService;
    private final SecretCryptoService cryptoService;
    private final DockerService dockerService;
    private final ImageService imageService;

    public HarborService(SysConfigService configService, SecretCryptoService cryptoService,
                         DockerService dockerService, ImageService imageService) {
        this.configService = configService;
        this.cryptoService = cryptoService;
        this.dockerService = dockerService;
        this.imageService = imageService;
    }

    public HarborConfigVO config() {
        HarborConfigVO vo = new HarborConfigVO();
        vo.setEnabled("true".equalsIgnoreCase(configService.get(Constants.CONFIG_HARBOR_ENABLED, "false")));
        String url = configService.get(Constants.CONFIG_HARBOR_URL, "");
        vo.setUrl(url);
        vo.setProject(configService.get(Constants.CONFIG_HARBOR_PROJECT, ""));
        vo.setUsername(configService.get(Constants.CONFIG_HARBOR_USERNAME, ""));
        String password = configService.get(Constants.CONFIG_HARBOR_PASSWORD, "");
        vo.setPasswordConfigured(StringUtils.hasText(password));
        vo.setRegistryHost(registryHost(url));
        return vo;
    }

    public HarborConfigVO save(HarborConfigRequest request) {
        boolean enabled = Boolean.TRUE.equals(request.getEnabled());
        String url = normalizeUrl(request.getUrl());
        String project = trim(request.getProject());
        String username = trim(request.getUsername());
        String oldPassword = configService.get(Constants.CONFIG_HARBOR_PASSWORD, "");
        String password = request.getPassword();
        if (StringUtils.hasText(password)) {
            configService.set(Constants.CONFIG_HARBOR_PASSWORD, cryptoService.encrypt(password),
                    "Harbor 密码（AES-GCM 加密存储）");
            oldPassword = password;
        }
        if (enabled) {
            if (!StringUtils.hasText(url)) {
                throw new BusinessException("开启 Harbor 时必须填写 Harbor 地址");
            }
            URI uri = parseHttpUri(url);
            if (uri == null) {
                throw new BusinessException("Harbor 地址必须是 http:// 或 https:// 开头的合法地址");
            }
            if (!StringUtils.hasText(project)) {
                throw new BusinessException("开启 Harbor 时必须填写项目名称");
            }
            if (!StringUtils.hasText(username)) {
                throw new BusinessException("开启 Harbor 时必须填写用户名");
            }
            if (!StringUtils.hasText(oldPassword)) {
                throw new BusinessException("开启 Harbor 时必须填写密码");
            }
        }
        configService.set(Constants.CONFIG_HARBOR_ENABLED, String.valueOf(enabled), "是否启用内网 Harbor 拉取");
        configService.set(Constants.CONFIG_HARBOR_URL, url, "Harbor 地址");
        configService.set(Constants.CONFIG_HARBOR_PROJECT, project, "Harbor 项目名称");
        configService.set(Constants.CONFIG_HARBOR_USERNAME, username, "Harbor 用户名");
        log.info("Harbor 配置已更新 enabled={}, url={}, project={}", enabled, url, project);
        return config();
    }

    public HarborTestResultVO testConnection() {
        HarborConfigVO config = config();
        HarborTestResultVO result = new HarborTestResultVO();
        if (!StringUtils.hasText(config.getUrl()) || !StringUtils.hasText(config.getProject())
                || !StringUtils.hasText(config.getUsername())) {
            result.setSuccess(false);
            result.setMessage("请先完整填写 Harbor 地址、项目和用户名");
            return result;
        }
        String password = cryptoService.decrypt(configService.get(Constants.CONFIG_HARBOR_PASSWORD, ""));
        if (!StringUtils.hasText(password)) {
            result.setSuccess(false);
            result.setMessage("请先填写 Harbor 密码");
            return result;
        }
        HttpURLConnection connection = null;
        try {
            String endpoint = config.getUrl() + "/api/v2.0/projects/"
                    + URLEncoder.encode(config.getProject(), StandardCharsets.UTF_8.name());
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(8000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", basicAuth(config.getUsername(), password));
            int code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (stream != null) {
                stream.close();
            }
            if (code >= 200 && code < 300) {
                result.setSuccess(true);
                result.setMessage("Harbor 连接成功，项目 " + config.getProject() + " 可访问");
            } else if (code == 401 || code == 403) {
                result.setSuccess(false);
                result.setMessage("Harbor 认证失败（HTTP " + code + "），请检查用户名/密码或项目权限");
            } else if (code == 404) {
                result.setSuccess(false);
                result.setMessage("Harbor 项目不存在或当前账号无权访问（HTTP 404）");
            } else {
                result.setSuccess(false);
                result.setMessage("Harbor 返回 HTTP " + code + "，请检查地址与项目");
            }
        } catch (Exception e) {
            result.setSuccess(false);
            result.setMessage("连接 Harbor 失败: " + ValidationUtils.safeErrorMessage(e.getMessage(), 300));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
        return result;
    }

    public HarborPullResultVO pull(HarborPullRequest request) {
        HarborConfigVO config = config();
        if (!config.isEnabled()) {
            throw new BusinessException("Harbor 功能未开启，请先在系统设置中启用并填写地址、项目、账号");
        }
        if (!StringUtils.hasText(config.getUrl()) || !StringUtils.hasText(config.getProject())
                || !StringUtils.hasText(config.getUsername())) {
            throw new BusinessException("Harbor 配置不完整，请先在系统设置中填写地址、项目、用户名和密码");
        }
        String password = cryptoService.decrypt(configService.get(Constants.CONFIG_HARBOR_PASSWORD, ""));
        if (!StringUtils.hasText(password)) {
            throw new BusinessException("Harbor 密码未配置或无法解密，请重新填写");
        }
        String project = StringUtils.hasText(request.getProject()) ? request.getProject().trim() : config.getProject();
        validateProject(project);
        String imageName = request.getImageName().trim();
        if (imageName.contains("://") || imageName.startsWith("/") || imageName.endsWith("/")
                || imageName.contains("..")) {
            throw new BusinessException("镜像名称必须是项目内相对路径，例如 hadoop/base");
        }
        if (imageName.startsWith(project + "/")) {
            imageName = imageName.substring(project.length() + 1);
        }
        String tag = StringUtils.hasText(request.getImageTag()) ? request.getImageTag().trim() : "latest";
        String repository = config.getRegistryHost() + "/" + project + "/" + imageName;
        String reference = repository + ":" + tag;
        dockerService.pullImage(repository, tag, config.getRegistryHost(), config.getUsername(), password);
        imageService.detect();
        HarborPullResultVO result = new HarborPullResultVO();
        result.setReference(reference);
        result.setMessage("Harbor 镜像已拉取到本地，请按实际用途在镜像管理中配置");
        return result;
    }

    public String getPassword() {
        return cryptoService.decrypt(configService.get(Constants.CONFIG_HARBOR_PASSWORD, ""));
    }

    private String normalizeUrl(String value) {
        if (!StringUtils.hasText(value)) {
            return "";
        }
        String url = value.trim();
        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

    private URI parseHttpUri(String value) {
        try {
            URI uri = URI.create(value);
            if (uri.getScheme() == null || (!"http".equalsIgnoreCase(uri.getScheme())
                    && !"https".equalsIgnoreCase(uri.getScheme()))) {
                return null;
            }
            if (!StringUtils.hasText(uri.getHost())) {
                return null;
            }
            return uri;
        } catch (Exception e) {
            return null;
        }
    }

    private String registryHost(String url) {
        URI uri = parseHttpUri(url);
        if (uri == null) {
            return "";
        }
        return uri.getPort() > 0 ? uri.getHost() + ":" + uri.getPort() : uri.getHost();
    }

    private void validateProject(String project) {
        if (!StringUtils.hasText(project) || !project.matches("^[a-zA-Z0-9][a-zA-Z0-9._-]{0,99}$")) {
            throw new BusinessException("Harbor 项目名不合法");
        }
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private String basicAuth(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
