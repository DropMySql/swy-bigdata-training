package com.bigdata.training.question;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.bigdata.training.cluster.ClusterAccessService;
import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.IdUtils;
import com.bigdata.training.common.JsonUtils;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.PageUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.docker.CommandUtils;
import com.bigdata.training.docker.ContainerSpec;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.dto.ClusterCreateRequest;
import com.bigdata.training.dto.ServiceCreateRequest;
import com.bigdata.training.dto.ServiceUpdateRequest;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.entity.BigdataImage;
import com.bigdata.training.entity.BigdataService;
import com.bigdata.training.entity.BigdataServiceCluster;
import com.bigdata.training.image.ImageService;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.mapper.BigdataServiceClusterMapper;
import com.bigdata.training.mapper.BigdataServiceMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.ServiceVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Ports;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class QuestionService {

    private static final Logger log = LoggerFactory.getLogger(QuestionService.class);

    private final BigdataServiceMapper serviceMapper;
    private final BigdataServiceClusterMapper serviceClusterMapper;
    private final BigdataClusterMapper clusterMapper;
    private final BigdataClusterNodeMapper nodeMapper;
    private final ImageService imageService;
    private final DockerService dockerService;
    private final ClusterAccessService accessService;
    private final NginxProxyManager nginxProxyManager;
    private final AppProperties properties;

    public QuestionService(BigdataServiceMapper serviceMapper, BigdataServiceClusterMapper serviceClusterMapper,
                           BigdataClusterMapper clusterMapper, BigdataClusterNodeMapper nodeMapper,
                           ImageService imageService, DockerService dockerService,
                           ClusterAccessService accessService, NginxProxyManager nginxProxyManager,
                           AppProperties properties) {
        this.serviceMapper = serviceMapper;
        this.serviceClusterMapper = serviceClusterMapper;
        this.clusterMapper = clusterMapper;
        this.nodeMapper = nodeMapper;
        this.imageService = imageService;
        this.dockerService = dockerService;
        this.accessService = accessService;
        this.nginxProxyManager = nginxProxyManager;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void restoreProxyConfigs() {
        try {
            List<BigdataService> services = serviceMapper.selectList(new LambdaQueryWrapper<BigdataService>()
                    .eq(BigdataService::getStatus, Constants.SERVICE_RUNNING));
            if (!services.isEmpty() && nginxProxyManager.isAvailable()) {
                nginxProxyManager.regenerate(services);
            }
        } catch (Exception e) {
            log.warn("启动时恢复 question 代理配置失败: {}", e.getMessage());
        }
    }

    // ------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------

    public PageResult<ServiceVO> page(Long page, Long size, String keyword, String status) {
        LoginUser user = SecurityUtils.currentUser();
        LambdaQueryWrapper<BigdataService> wrapper = new LambdaQueryWrapper<BigdataService>();
        if (user.hasRole(Constants.ROLE_TEACHER) && !user.hasRole(Constants.ROLE_ADMIN)) {
            wrapper.inSql(BigdataService::getId,
                    "SELECT sc.service_id FROM bigdata_service_cluster sc " +
                            "JOIN bigdata_cluster c ON c.id = sc.cluster_id " +
                            "WHERE c.deleted = 0 AND c.owner_id = " + user.getUserId());
        } else if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)) {
            wrapper.inSql(BigdataService::getId,
                    "SELECT sc.service_id FROM bigdata_service_cluster sc " +
                            "JOIN bigdata_task t ON t.cluster_id = sc.cluster_id " +
                            "JOIN bigdata_task_user tu ON tu.task_id = t.id " +
                            "WHERE t.deleted = 0 AND tu.deleted = 0 AND t.status = 'RUNNING' AND tu.user_id = "
                            + user.getUserId());
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(BigdataService::getServiceName, value)
                    .or().like(BigdataService::getImageName, value));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(BigdataService::getStatus, status.trim());
        }
        wrapper.orderByDesc(BigdataService::getCreateTime);
        Page<BigdataService> result = serviceMapper.selectPage(
                new Page<BigdataService>(PageUtils.page(page), PageUtils.size(size, 10, 100)), wrapper);
        List<ServiceVO> records = new ArrayList<ServiceVO>();
        for (BigdataService service : result.getRecords()) {
            records.add(toVO(service, true));
        }
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public ServiceVO detail(Long id) {
        BigdataService service = requireView(id, SecurityUtils.currentUser());
        return toVO(service, true);
    }

    // ------------------------------------------------------------
    // 创建
    // ------------------------------------------------------------

    public ServiceVO create(ServiceCreateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        String name = ValidationUtils.requireText(request.getServiceName(), "服务名称", 64);
        BigdataImage imageConfig = resolveQuestionImage(request.getImageName(), request.getImageTag());
        int internalPort = request.getInternalPort() != null
                ? ValidationUtils.port(request.getInternalPort(), "question 内部端口")
                : (imageConfig.getServiceInternalPort() == null ? 0 : imageConfig.getServiceInternalPort());
        if (internalPort <= 0) {
            throw new BusinessException("管理员尚未配置该可视化镜像的内部端口");
        }
        String healthPath = StringUtils.hasText(request.getHealthPath())
                ? ValidationUtils.healthPath(request.getHealthPath())
                : imageConfig.getServiceHealthPath();
        if (!StringUtils.hasText(healthPath)) {
            throw new BusinessException("管理员尚未配置该可视化镜像的健康检查路径");
        }
        Integer hostPort = request.getHostPort() == null || request.getHostPort() <= 0 ? null
                : ValidationUtils.port(request.getHostPort(), "宿主机端口");
        List<BigdataCluster> clusters = request.getClusterIds() == null || request.getClusterIds().isEmpty()
                ? Collections.<BigdataCluster>emptyList() : resolveClusters(request.getClusterIds(), user);
        Image local = imageService.requireLocalImage(imageConfig);
        String reference = imageService.imageReference(imageConfig);
        String repository = imageService.referenceRepository(reference);
        String tag = imageService.referenceTag(reference);
        long serviceId = IdWorker.getId();
        String accessPath = normalizeAccessPath(request.getAccessPath(), serviceId);
        checkAccessPath(accessPath, null);

        BigdataService service = new BigdataService();
        service.setId(serviceId);
        service.setServiceName(name);
        service.setImageName(repository);
        service.setImageTag(tag);
        service.setContainerName("bd-question-" + serviceId);
        service.setClusterId(clusters.isEmpty() ? null : clusters.get(0).getId());
        service.setOwnerId(user.getUserId());
        service.setOwnerName(StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
        service.setInternalPort(internalPort);
        service.setHostPort(hostPort);
        service.setAccessPath(accessPath);
        service.setHealthPath(healthPath);
        service.setHealthStatus(Constants.HEALTH_UNKNOWN);
        service.setStatus(Constants.SERVICE_CREATING);
        service.setEnvJson(JsonUtils.toJson(normalizeEnv(request.getEnv())));
        service.setVolumeJson(JsonUtils.toJson(request.getVolumes() == null
                ? Collections.emptyList() : request.getVolumes()));
        service.setStartupCommand(StringUtils.hasText(request.getStartupCommand())
                ? ValidationUtils.optionalText(request.getStartupCommand(), "启动命令", 500)
                : imageConfig.getStartupCommand());
        if (StringUtils.hasText(service.getStartupCommand())) {
            CommandUtils.parse(service.getStartupCommand());
        }
        service.setProxyEnabled(0);
        serviceMapper.insert(service);
        replaceClusterLinks(serviceId, clusters);
        try {
            runContainer(service, clusters, request.getVolumes());
            return toVO(serviceMapper.selectById(serviceId), true);
        } catch (Exception e) {
            service.setStatus(Constants.SERVICE_ERROR);
            service.setErrorMessage(ValidationUtils.safeErrorMessage(e.getMessage(), 900));
            serviceMapper.updateById(service);
            throw e;
        }
    }

    public ServiceVO update(Long id, ServiceUpdateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataService service = requireManage(id, user);
        String name = ValidationUtils.requireText(request.getServiceName(), "服务名称", 64);
        List<BigdataCluster> clusters = request.getClusterIds() == null || request.getClusterIds().isEmpty()
                ? clustersOf(service) : resolveClusters(request.getClusterIds(), user);
        if (clusters.isEmpty()) {
            throw new BusinessException("至少关联一个实训集群");
        }
        String imageName = StringUtils.hasText(request.getImageName()) ? request.getImageName() : service.getImageName();
        String imageTag = StringUtils.hasText(request.getImageTag()) ? request.getImageTag() : service.getImageTag();
        BigdataImage imageConfig = resolveQuestionImage(imageName, imageTag);
        Image local = imageService.requireLocalImage(imageConfig);
        String reference = imageService.imageReference(imageConfig);
        int internalPort = request.getInternalPort() == null ? service.getInternalPort()
                : ValidationUtils.port(request.getInternalPort(), "question 内部端口");
        Integer hostPort = request.getHostPort() == null ? service.getHostPort()
                : (request.getHostPort() <= 0 ? null : ValidationUtils.port(request.getHostPort(), "宿主机端口"));
        String healthPath = StringUtils.hasText(request.getHealthPath())
                ? ValidationUtils.healthPath(request.getHealthPath()) : service.getHealthPath();
        String accessPath = StringUtils.hasText(request.getAccessPath())
                ? normalizeAccessPath(request.getAccessPath(), id) : service.getAccessPath();
        checkAccessPath(accessPath, id);
        Map<String, String> env = request.getEnv() == null ? parseEnv(service.getEnvJson())
                : normalizeEnv(request.getEnv());
        List<ClusterCreateRequest.VolumeSpec> volumes = request.getVolumes() == null
                ? parseVolumes(service.getVolumeJson()) : request.getVolumes();

        if (StringUtils.hasText(service.getContainerId())) {
            removeOldContainer(service);
        }
        service.setServiceName(name);
        service.setImageName(imageService.referenceRepository(reference));
        service.setImageTag(imageService.referenceTag(reference));
        service.setClusterId(clusters.get(0).getId());
        service.setInternalPort(internalPort);
        service.setHostPort(hostPort);
        service.setAccessPath(accessPath);
        service.setHealthPath(healthPath);
        service.setEnvJson(JsonUtils.toJson(env));
        service.setVolumeJson(JsonUtils.toJson(volumes));
        service.setStartupCommand(StringUtils.hasText(request.getStartupCommand())
                ? ValidationUtils.optionalText(request.getStartupCommand(), "启动命令", 500)
                : service.getStartupCommand());
        if (StringUtils.hasText(service.getStartupCommand())) {
            CommandUtils.parse(service.getStartupCommand());
        }
        service.setContainerId(null);
        service.setStatus(Constants.SERVICE_CREATING);
        service.setHealthStatus(Constants.HEALTH_UNKNOWN);
        service.setProxyEnabled(0);
        service.setErrorMessage(null);
        serviceMapper.updateById(service);
        replaceClusterLinks(id, clusters);
        try {
            runContainer(service, clusters, volumes);
            return toVO(serviceMapper.selectById(id), true);
        } catch (Exception e) {
            service.setStatus(Constants.SERVICE_ERROR);
            service.setErrorMessage(ValidationUtils.safeErrorMessage(e.getMessage(), 900));
            serviceMapper.updateById(service);
            throw e;
        }
    }

    // ------------------------------------------------------------
    // 启停、健康、删除
    // ------------------------------------------------------------

    public ServiceVO start(Long id) {
        BigdataService service = requireManage(id, SecurityUtils.currentUser());
        requireServiceContainer(service);
        InspectContainerResponse inspect = dockerService.inspectContainer(service.getContainerId());
        if (inspect.getState() == null || !Boolean.TRUE.equals(inspect.getState().getRunning())) {
            dockerService.startContainer(service.getContainerId());
            waitRunning(service.getContainerId());
        }
        service.setStatus(Constants.SERVICE_RUNNING);
        serviceMapper.updateById(service);
        refreshHealth(service);
        applyProxy(service);
        serviceMapper.updateById(service);
        return toVO(serviceMapper.selectById(id), true);
    }

    public ServiceVO stop(Long id) {
        BigdataService service = requireManage(id, SecurityUtils.currentUser());
        requireServiceContainer(service);
        dockerService.stopContainer(service.getContainerId());
        service.setStatus(Constants.SERVICE_STOPPED);
        service.setHealthStatus(Constants.HEALTH_UNKNOWN);
        serviceMapper.updateById(service);
        return toVO(serviceMapper.selectById(id), true);
    }

    public ServiceVO restart(Long id) {
        BigdataService service = requireManage(id, SecurityUtils.currentUser());
        requireServiceContainer(service);
        dockerService.restartContainer(service.getContainerId());
        waitRunning(service.getContainerId());
        service.setStatus(Constants.SERVICE_RUNNING);
        serviceMapper.updateById(service);
        refreshHealth(service);
        applyProxy(service);
        serviceMapper.updateById(service);
        return toVO(serviceMapper.selectById(id), true);
    }

    public ServiceVO checkHealth(Long id) {
        BigdataService service = requireView(id, SecurityUtils.currentUser());
        refreshHealth(service);
        serviceMapper.updateById(service);
        return toVO(serviceMapper.selectById(id), true);
    }

    @Transactional
    public void delete(Long id) {
        BigdataService service = requireManage(id, SecurityUtils.currentUser());
        if (StringUtils.hasText(service.getContainerId())) {
            try {
                InspectContainerResponse inspect = dockerService.inspectContainer(service.getContainerId());
                String label = inspect.getConfig() == null ? null
                        : inspect.getConfig().getLabels().get(Constants.LABEL_SERVICE_ID);
                if (String.valueOf(id).equals(label)) {
                    dockerService.removeContainer(service.getContainerId(), true);
                }
            } catch (Exception e) {
                log.warn("删除 question 容器失败 id={}: {}", id, e.getMessage());
            }
        }
        nginxProxyManager.remove(id);
        LambdaQueryWrapper<BigdataServiceCluster> linkWrapper = new LambdaQueryWrapper<BigdataServiceCluster>();
        linkWrapper.eq(BigdataServiceCluster::getServiceId, id);
        serviceClusterMapper.delete(linkWrapper);
        serviceMapper.deleteById(id);
    }

    public String logs(Long id, int tail) {
        BigdataService service = requireView(id, SecurityUtils.currentUser());
        requireServiceContainer(service);
        return dockerService.containerLogs(service.getContainerId(), Math.max(1, Math.min(tail, 2000)));
    }

    // ------------------------------------------------------------
    // Docker 编排
    // ------------------------------------------------------------

    private void runContainer(BigdataService service, List<BigdataCluster> clusters,
                              List<ClusterCreateRequest.VolumeSpec> volumes) {
        if (!dockerService.ping()) {
            throw new BusinessException(503, "Docker 服务不可用，无法部署 question 服务");
        }
        Map<String, String> labels = new LinkedHashMap<String, String>();
        labels.put(Constants.LABEL_MANAGED, "true");
        labels.put(Constants.LABEL_SERVICE_ID, String.valueOf(service.getId()));
        if (service.getClusterId() != null) {
            labels.put(Constants.LABEL_CLUSTER_ID, String.valueOf(service.getClusterId()));
        }
        labels.put(Constants.LABEL_CREATED_BY, String.valueOf(SecurityUtils.userId()));
        labels.put("com.bigdata.training.serviceName", service.getServiceName());

        dockerService.ensureNetwork(properties.getQuestion().getPlatformNetwork(),
                Collections.singletonMap(Constants.LABEL_MANAGED, "true"));

        ContainerSpec spec = new ContainerSpec();
        spec.setName(service.getContainerName());
        spec.setHostname(service.getContainerName());
        spec.setImage(service.getImageName() + ":" + service.getImageTag());
        spec.setNetworkName(properties.getQuestion().getPlatformNetwork());
        spec.setAliases(Collections.singletonList(service.getContainerName()));
        spec.setLabels(labels);
        spec.setCpu(1.0);
        spec.setMemoryMb(1024);
        spec.setStartupCommand(service.getStartupCommand());
        spec.getSecurityOpts().add("no-new-privileges:true");

        Map<String, String> env = parseEnv(service.getEnvJson());
        env.putAll(clusterEnvironment(clusters));
        List<String> envList = new ArrayList<String>();
        for (Map.Entry<String, String> entry : env.entrySet()) {
            envList.add(entry.getKey() + "=" + entry.getValue());
        }
        spec.setEnv(envList);

        ContainerSpec.PortMapping port = new ContainerSpec.PortMapping();
        port.setContainerPort(service.getInternalPort());
        port.setHostPort(service.getHostPort());
        port.setProtocol("tcp");
        spec.setPorts(Collections.singletonList(port));

        List<ContainerSpec.VolumeMapping> volumeMappings = new ArrayList<ContainerSpec.VolumeMapping>();
        if (volumes != null) {
            Set<String> names = new LinkedHashSet<String>();
            Set<String> paths = new LinkedHashSet<String>();
            for (ClusterCreateRequest.VolumeSpec volume : volumes) {
                String name = ValidationUtils.volumeName(volume.getVolumeName());
                String path = ValidationUtils.containerPath(volume.getContainerPath());
                if (!names.add(name) || !paths.add(path)) {
                    throw new BusinessException("question 数据卷名称或容器路径重复");
                }
                String actual = "bd-question-" + service.getId() + "-" + name;
                volumeMappings.add(new ContainerSpec.VolumeMapping(actual, path,
                        Boolean.TRUE.equals(volume.getReadOnly())));
            }
        }
        spec.setVolumes(volumeMappings);

        String containerId = dockerService.createContainer(spec);
        service.setContainerId(containerId);
        service.setStatus(Constants.SERVICE_CREATING);
        serviceMapper.updateById(service);
        try {
            dockerService.startContainer(containerId);
            InspectContainerResponse inspect = waitRunning(containerId);
            if (inspect == null || inspect.getState() == null || !Boolean.TRUE.equals(inspect.getState().getRunning())) {
                String logs = dockerService.containerLogs(containerId, 80);
                throw new BusinessException("question 容器启动失败: " + ValidationUtils.safeErrorMessage(logs, 500));
            }
            for (BigdataCluster cluster : clusters) {
                if (!StringUtils.hasText(cluster.getNetworkName())) {
                    throw new BusinessException("集群 " + cluster.getClusterName() + " 没有 Docker 网络");
                }
                dockerService.connectNetwork(cluster.getNetworkName(), containerId,
                        Collections.singletonList(service.getContainerName()));
            }
            Integer actualHostPort = resolveHostPort(containerId, service.getInternalPort());
            service.setHostPort(actualHostPort);
            service.setStatus(Constants.SERVICE_RUNNING);
            service.setErrorMessage(null);
            serviceMapper.updateById(service);
            refreshHealth(service);
            applyProxy(service);
            serviceMapper.updateById(service);
        } catch (Exception e) {
            try {
                dockerService.removeContainer(containerId, true);
            } catch (Exception cleanup) {
                log.warn("清理失败的 question 容器失败: {}", cleanup.getMessage());
            }
            service.setContainerId(null);
            service.setStatus(Constants.SERVICE_ERROR);
            serviceMapper.updateById(service);
            throw e;
        }
    }

    private void refreshHealth(BigdataService service) {
        if (!StringUtils.hasText(service.getContainerId())) {
            service.setHealthStatus(Constants.HEALTH_UNKNOWN);
            service.setLastHealthCheck(LocalDateTime.now());
            return;
        }
        String ip = null;
        try {
            ip = dockerService.containerIp(service.getContainerId(), properties.getQuestion().getPlatformNetwork());
        } catch (Exception e) {
            log.debug("读取 question 容器 IP 失败: {}", e.getMessage());
        }
        String host = properties.getQuestion().getHealthHost();
        String url;
        if (StringUtils.hasText(host) && service.getHostPort() != null) {
            url = "http://" + host + ":" + service.getHostPort() + service.getHealthPath();
        } else if (StringUtils.hasText(ip)) {
            url = "http://" + ip + ":" + service.getInternalPort() + service.getHealthPath();
        } else {
            service.setHealthStatus(Constants.HEALTH_UNKNOWN);
            service.setLastHealthCheck(LocalDateTime.now());
            service.setErrorMessage("无法确定 question 容器地址，健康检查未执行");
            return;
        }
        int code = -1;
        String error = null;
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(properties.getQuestion().getHealthConnectTimeoutSeconds() * 1000);
            connection.setReadTimeout(properties.getQuestion().getHealthReadTimeoutSeconds() * 1000);
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "swy-bigdata-health-check");
            code = connection.getResponseCode();
            InputStream stream = code >= 400 ? connection.getErrorStream() : connection.getInputStream();
            if (stream != null) {
                stream.close();
            }
            if (code >= 200 && code < 400) {
                service.setHealthStatus(Constants.HEALTH_HEALTHY);
                service.setErrorMessage(null);
            } else {
                service.setHealthStatus(Constants.HEALTH_UNHEALTHY);
                service.setErrorMessage("健康检查返回 HTTP " + code + "，地址 " + url);
            }
        } catch (Exception e) {
            service.setHealthStatus(Constants.HEALTH_UNHEALTHY);
            error = ValidationUtils.safeErrorMessage(e.getMessage(), 300);
            service.setErrorMessage("健康检查失败: " + error + "，地址 " + url);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
            service.setLastHealthCheck(LocalDateTime.now());
        }
    }

    private void applyProxy(BigdataService service) {
        try {
            nginxProxyManager.apply(service);
            service.setProxyEnabled(1);
            if (service.getErrorMessage() != null && service.getErrorMessage().contains("反向代理未生效")) {
                service.setErrorMessage(null);
            }
        } catch (Exception e) {
            service.setProxyEnabled(0);
            String warning = "反向代理未生效: " + ValidationUtils.safeErrorMessage(e.getMessage(), 300);
            if (service.getErrorMessage() == null) {
                service.setErrorMessage(warning);
            } else {
                service.setErrorMessage(ValidationUtils.safeErrorMessage(service.getErrorMessage() + "；" + warning, 900));
            }
            log.warn("question 反向代理失败 serviceId={}: {}", service.getId(), e.getMessage());
        }
    }

    private void removeOldContainer(BigdataService service) {
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(service.getContainerId());
            String label = inspect.getConfig() == null ? null
                    : inspect.getConfig().getLabels().get(Constants.LABEL_SERVICE_ID);
            if (!String.valueOf(service.getId()).equals(label)) {
                throw new BusinessException("question 容器归属校验失败，拒绝重建");
            }
            dockerService.removeContainer(service.getContainerId(), true);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.warn("移除旧 question 容器失败: {}", e.getMessage());
        }
    }

    private void requireServiceContainer(BigdataService service) {
        if (!StringUtils.hasText(service.getContainerId())) {
            throw new BusinessException("该服务没有关联容器，请重新保存服务配置");
        }
        InspectContainerResponse inspect = dockerService.inspectContainer(service.getContainerId());
        String label = inspect.getConfig() == null ? null
                : inspect.getConfig().getLabels().get(Constants.LABEL_SERVICE_ID);
        if (!String.valueOf(service.getId()).equals(label)) {
            throw new BusinessException("question 容器归属校验失败，拒绝操作");
        }
    }

    private InspectContainerResponse waitRunning(String containerId) {
        for (int i = 0; i < 30; i++) {
            try {
                InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
                if (inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning())) {
                    return inspect;
                }
                if (inspect.getState() != null && "exited".equalsIgnoreCase(inspect.getState().getStatus())) {
                    return inspect;
                }
            } catch (Exception ignored) {
                // 继续等待
            }
            try {
                Thread.sleep(500L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        try {
            return dockerService.inspectContainer(containerId);
        } catch (Exception e) {
            return null;
        }
    }

    private Integer resolveHostPort(String containerId, int internalPort) {
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
            if (inspect.getNetworkSettings() != null && inspect.getNetworkSettings().getPorts() != null) {
                Ports ports = inspect.getNetworkSettings().getPorts();
                for (Map.Entry<ExposedPort, Ports.Binding[]> entry : ports.getBindings().entrySet()) {
                    if (entry.getKey().getPort() == internalPort && entry.getValue() != null
                            && entry.getValue().length > 0) {
                        String spec = entry.getValue()[0].getHostPortSpec();
                        if (StringUtils.hasText(spec)) {
                            return Integer.parseInt(spec);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("读取 question 宿主机端口失败: {}", e.getMessage());
        }
        return null;
    }

    // ------------------------------------------------------------
    // 镜像、集群、权限、组装
    // ------------------------------------------------------------

    private BigdataImage resolveQuestionImage(String imageName, String imageTag) {
        String tag = StringUtils.hasText(imageTag) ? imageTag : "latest";
        for (BigdataImage config : imageService.configs()) {
            if (!Constants.PURPOSE_QUESTION.equals(config.getPurpose())) {
                continue;
            }
            if (imageName.equals(config.getImageName()) && tag.equals(config.getImageTag())) {
                return config;
            }
            if (config.getResolvedName() != null && (imageName + ":" + tag).equals(config.getResolvedName())) {
                return config;
            }
            if (config.getResolvedName() != null) {
                String repo = imageService.referenceRepository(config.getResolvedName());
                String resolvedTag = imageService.referenceTag(config.getResolvedName());
                if (repo.equals(imageName) && resolvedTag.equals(tag)) {
                    return config;
                }
            }
        }
        throw new BusinessException("未找到 question 镜像配置，请先在镜像管理中识别并配置 question 镜像");
    }

    private List<BigdataCluster> resolveClusters(List<Long> clusterIds, LoginUser user) {
        if (clusterIds == null || clusterIds.isEmpty()) {
            throw new BusinessException("至少关联一个实训集群");
        }
        List<BigdataCluster> result = new ArrayList<BigdataCluster>();
        Set<Long> unique = new LinkedHashSet<Long>();
        for (Long clusterId : clusterIds) {
            if (clusterId == null || !unique.add(clusterId)) {
                continue;
            }
            BigdataCluster cluster = clusterMapper.selectById(clusterId);
            if (cluster == null) {
                throw BusinessException.notFound("实训集群不存在: " + clusterId);
            }
            if (Constants.STATUS_DELETED.equals(cluster.getStatus())) {
                throw new BusinessException("不能关联已删除的集群");
            }
            if (!accessService.canManage(user, cluster)) {
                throw BusinessException.forbidden("只能关联本人负责的实训集群");
            }
            result.add(cluster);
        }
        if (result.isEmpty()) {
            throw new BusinessException("至少关联一个实训集群");
        }
        return result;
    }

    private void replaceClusterLinks(Long serviceId, List<BigdataCluster> clusters) {
        LambdaQueryWrapper<BigdataServiceCluster> wrapper = new LambdaQueryWrapper<BigdataServiceCluster>();
        wrapper.eq(BigdataServiceCluster::getServiceId, serviceId);
        serviceClusterMapper.delete(wrapper);
        for (BigdataCluster cluster : clusters) {
            BigdataServiceCluster link = new BigdataServiceCluster();
            link.setId(IdWorker.getId());
            link.setServiceId(serviceId);
            link.setClusterId(cluster.getId());
            link.setCreateTime(LocalDateTime.now());
            serviceClusterMapper.insert(link);
        }
    }

    private List<BigdataCluster> clustersOf(BigdataService service) {
        List<BigdataCluster> result = new ArrayList<BigdataCluster>();
        Set<Long> ids = new LinkedHashSet<Long>();
        if (service.getClusterId() != null) {
            ids.add(service.getClusterId());
        }
        for (BigdataServiceCluster link : serviceClusterMapper.selectList(
                new LambdaQueryWrapper<BigdataServiceCluster>().eq(BigdataServiceCluster::getServiceId, service.getId()))) {
            ids.add(link.getClusterId());
        }
        for (Long id : ids) {
            BigdataCluster cluster = clusterMapper.selectById(id);
            if (cluster != null) {
                result.add(cluster);
            }
        }
        return result;
    }

    private boolean canView(LoginUser user, BigdataService service) {
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return true;
        }
        if (user.getUserId().equals(service.getOwnerId())) {
            return true;
        }
        for (BigdataCluster cluster : clustersOf(service)) {
            if (accessService.canView(user, cluster)) {
                return true;
            }
        }
        return false;
    }

    private BigdataService requireView(Long id, LoginUser user) {
        BigdataService service = serviceMapper.selectById(id);
        if (service == null) {
            throw BusinessException.notFound("可视化服务不存在");
        }
        if (!canView(user, service)) {
            throw BusinessException.forbidden("无权访问该可视化服务");
        }
        return service;
    }

    private BigdataService requireManage(Long id, LoginUser user) {
        BigdataService service = serviceMapper.selectById(id);
        if (service == null) {
            throw BusinessException.notFound("可视化服务不存在");
        }
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return service;
        }
        if (user.hasRole(Constants.ROLE_TEACHER)) {
            if (user.getUserId().equals(service.getOwnerId())) {
                return service;
            }
            for (BigdataCluster cluster : clustersOf(service)) {
                if (user.getUserId().equals(cluster.getOwnerId())) {
                    return service;
                }
            }
        }
        throw BusinessException.forbidden("无权管理该可视化服务");
    }

    private ServiceVO toVO(BigdataService service, boolean live) {
        ServiceVO vo = new ServiceVO();
        vo.setId(service.getId());
        vo.setServiceName(service.getServiceName());
        vo.setImageName(service.getImageName());
        vo.setImageTag(service.getImageTag());
        vo.setContainerId(service.getContainerId());
        vo.setContainerName(service.getContainerName());
        vo.setClusterId(service.getClusterId());
        List<BigdataCluster> clusters = clustersOf(service);
        List<Long> ids = new ArrayList<Long>();
        List<String> names = new ArrayList<String>();
        for (BigdataCluster cluster : clusters) {
            ids.add(cluster.getId());
            names.add(cluster.getClusterName());
        }
        vo.setClusterIds(ids);
        vo.setClusterNames(names);
        vo.setInternalPort(service.getInternalPort());
        vo.setHostPort(service.getHostPort());
        vo.setAccessPath(service.getAccessPath());
        vo.setHealthPath(service.getHealthPath());
        vo.setHealthStatus(service.getHealthStatus());
        vo.setStatus(service.getStatus());
        vo.setProxyEnabled(service.getProxyEnabled() != null && service.getProxyEnabled() == 1);
        if (vo.isProxyEnabled() && StringUtils.hasText(service.getAccessPath())) {
            vo.setProxyUrl("/" + service.getAccessPath() + "/");
        }
        if (StringUtils.hasText(properties.getPlatform().getPublicHost()) && service.getHostPort() != null) {
            vo.setDirectUrl("http://" + properties.getPlatform().getPublicHost() + ":" + service.getHostPort() + "/");
        }
        vo.setErrorMessage(service.getErrorMessage());
        vo.setEnv(parseEnv(service.getEnvJson()));
        vo.setVolumes(parseVolumes(service.getVolumeJson()));
        vo.setStartupCommand(service.getStartupCommand());
        vo.setLastHealthCheck(service.getLastHealthCheck());
        vo.setCreateTime(service.getCreateTime());
        vo.setUpdateTime(service.getUpdateTime());
        if (live) {
            vo.setLiveStatus(liveStatus(service));
        }
        return vo;
    }

    private String liveStatus(BigdataService service) {
        if (!StringUtils.hasText(service.getContainerId())) {
            return service.getStatus();
        }
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(service.getContainerId());
            return inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning())
                    ? Constants.SERVICE_RUNNING : Constants.SERVICE_STOPPED;
        } catch (Exception e) {
            return "MISSING";
        }
    }

    private Map<String, String> clusterEnvironment(List<BigdataCluster> clusters) {
        Map<String, String> env = new LinkedHashMap<String, String>();
        List<String> ids = new ArrayList<String>();
        List<String> names = new ArrayList<String>();
        List<String> networks = new ArrayList<String>();
        List<Map<String, Object>> details = new ArrayList<Map<String, Object>>();
        for (BigdataCluster cluster : clusters) {
            ids.add(String.valueOf(cluster.getId()));
            names.add(cluster.getClusterName());
            networks.add(cluster.getNetworkName());
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", cluster.getId());
            item.put("name", cluster.getClusterName());
            item.put("mode", cluster.getMode());
            item.put("network", cluster.getNetworkName());
            List<Map<String, Object>> nodes = new ArrayList<Map<String, Object>>();
            for (BigdataClusterNode node : nodeMapper.selectByClusterId(cluster.getId())) {
                Map<String, Object> nodeItem = new LinkedHashMap<String, Object>();
                nodeItem.put("name", node.getNodeName());
                nodeItem.put("hostname", node.getHostname());
                nodeItem.put("ip", node.getIpAddress());
                nodeItem.put("role", node.getRole());
                nodes.add(nodeItem);
            }
            item.put("nodes", nodes);
            details.add(item);
        }
        env.put("BIGDATA_CLUSTER_IDS", String.join(",", ids));
        env.put("BIGDATA_CLUSTER_NAMES", String.join(",", names));
        env.put("BIGDATA_CLUSTER_NETWORKS", String.join(",", networks));
        env.put("BIGDATA_CLUSTERS_JSON", JsonUtils.toJson(details));
        return env;
    }

    private Map<String, String> normalizeEnv(Map<String, String> env) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        if (env == null) {
            return result;
        }
        if (env.size() > 50) {
            throw new BusinessException("环境变量数量不能超过 50 个");
        }
        for (Map.Entry<String, String> entry : env.entrySet()) {
            String key = ValidationUtils.envKey(entry.getKey());
            String value = entry.getValue() == null ? "" : entry.getValue();
            if (value.length() > 2000 || value.contains("\n") || value.contains("\r")) {
                throw new BusinessException("环境变量 " + key + " 的值不合法");
            }
            result.put(key, value);
        }
        return result;
    }

    private String normalizeAccessPath(String value, Long serviceId) {
        if (!StringUtils.hasText(value)) {
            return "visual/" + serviceId;
        }
        String path = ValidationUtils.accessPath(value);
        if (path.equals("api") || path.startsWith("api/") || path.equals("ws") || path.startsWith("ws/")
                || path.startsWith("assets/") || path.equals("assets")) {
            throw new BusinessException("访问路径不能使用系统保留前缀");
        }
        return path;
    }

    private void checkAccessPath(String accessPath, Long excludeId) {
        LambdaQueryWrapper<BigdataService> wrapper = new LambdaQueryWrapper<BigdataService>()
                .eq(BigdataService::getAccessPath, accessPath);
        if (excludeId != null) {
            wrapper.ne(BigdataService::getId, excludeId);
        }
        if (serviceMapper.selectCount(wrapper) > 0) {
            throw BusinessException.conflict("访问路径已被其他可视化服务使用: " + accessPath);
        }
    }

    private Map<String, String> parseEnv(String json) {
        if (!StringUtils.hasText(json)) {
            return new LinkedHashMap<String, String>();
        }
        try {
            return JsonUtils.mapper().readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return new LinkedHashMap<String, String>();
        }
    }

    private List<ClusterCreateRequest.VolumeSpec> parseVolumes(String json) {
        if (!StringUtils.hasText(json)) {
            return new ArrayList<ClusterCreateRequest.VolumeSpec>();
        }
        try {
            return JsonUtils.mapper().readValue(json,
                    new TypeReference<List<ClusterCreateRequest.VolumeSpec>>() {
                    });
        } catch (Exception e) {
            return new ArrayList<ClusterCreateRequest.VolumeSpec>();
        }
    }
}
