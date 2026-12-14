package com.bigdata.training.container;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bigdata.training.cluster.ClusterAccessService;
import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.PageResult;
import com.bigdata.training.common.PageUtils;
import com.bigdata.training.common.SecurityUtils;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataService;
import com.bigdata.training.entity.BigdataServiceCluster;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataServiceClusterMapper;
import com.bigdata.training.mapper.BigdataServiceMapper;
import com.bigdata.training.question.NginxProxyManager;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.ContainerDetailVO;
import com.bigdata.training.vo.ContainerStatsVO;
import com.bigdata.training.vo.ContainerVO;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerNetwork;
import com.github.dockerjava.api.model.ContainerPort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ContainerService {

    private final DockerService dockerService;
    private final BigdataClusterMapper clusterMapper;
    private final BigdataServiceMapper serviceMapper;
    private final BigdataServiceClusterMapper serviceClusterMapper;
    private final ClusterAccessService accessService;
    private final NginxProxyManager nginxProxyManager;
    private final AppProperties properties;

    public ContainerService(DockerService dockerService, BigdataClusterMapper clusterMapper,
                            BigdataServiceMapper serviceMapper, BigdataServiceClusterMapper serviceClusterMapper,
                            ClusterAccessService accessService, NginxProxyManager nginxProxyManager,
                            AppProperties properties) {
        this.dockerService = dockerService;
        this.clusterMapper = clusterMapper;
        this.serviceMapper = serviceMapper;
        this.serviceClusterMapper = serviceClusterMapper;
        this.accessService = accessService;
        this.nginxProxyManager = nginxProxyManager;
        this.properties = properties;
    }

    public PageResult<ContainerVO> page(Long page, Long size, String keyword, String state) {
        LoginUser user = SecurityUtils.currentUser();
        List<Container> containers = dockerService.listManagedContainers(true);
        List<ContainerVO> visible = new ArrayList<ContainerVO>();
        for (Container container : containers) {
            ContainerVO vo = toVO(container);
            if (!canView(vo, user)) {
                continue;
            }
            if (StringUtils.hasText(keyword)) {
                String key = keyword.trim().toLowerCase();
                boolean match = (vo.getName() != null && vo.getName().toLowerCase().contains(key))
                        || (vo.getImage() != null && vo.getImage().toLowerCase().contains(key))
                        || (vo.getNodeName() != null && vo.getNodeName().toLowerCase().contains(key));
                if (!match) {
                    continue;
                }
            }
            if (StringUtils.hasText(state)) {
                if (!state.equalsIgnoreCase(vo.getState())) {
                    continue;
                }
            }
            visible.add(vo);
        }
        visible.sort(Comparator.comparing(ContainerVO::getCreated,
                Comparator.nullsLast(Comparator.reverseOrder())));
        long current = PageUtils.page(page);
        long pageSize = PageUtils.size(size, 10, 100);
        int from = (int) Math.min((current - 1) * pageSize, visible.size());
        int to = (int) Math.min(from + pageSize, visible.size());
        return PageResult.of(new ArrayList<ContainerVO>(visible.subList(from, to)), visible.size(), current, pageSize);
    }

    public ContainerDetailVO detail(String containerId) {
        LoginUser user = SecurityUtils.currentUser();
        InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
        ContainerVO brief = toVO(inspect);
        if (!canView(brief, user)) {
            throw BusinessException.forbidden("无权访问该容器");
        }
        ContainerDetailVO vo = new ContainerDetailVO();
        vo.setId(inspect.getId());
        vo.setName(inspect.getName() == null ? null : inspect.getName().replaceFirst("^/", ""));
        if (inspect.getConfig() != null) {
            vo.setImage(inspect.getConfig().getImage());
            vo.setHostname(inspect.getConfig().getHostName());
            vo.setEnv(inspect.getConfig().getEnv() == null ? Collections.<String>emptyList()
                    : java.util.Arrays.asList(inspect.getConfig().getEnv()));
            vo.setCommand(inspect.getConfig().getCmd() == null ? Collections.<String>emptyList()
                    : java.util.Arrays.asList(inspect.getConfig().getCmd()));
            vo.setEntrypoint(inspect.getConfig().getEntrypoint() == null ? Collections.<String>emptyList()
                    : java.util.Arrays.asList(inspect.getConfig().getEntrypoint()));
            vo.setLabels(inspect.getConfig().getLabels());
        }
        vo.setImageId(inspect.getImageId());
        if (inspect.getState() != null) {
            vo.setState(inspect.getState().getStatus());
            vo.setStatus(inspect.getState().getStatus());
            vo.setStartedAt(inspect.getState().getStartedAt());
            vo.setFinishedAt(inspect.getState().getFinishedAt());
            vo.setExitCode(inspect.getState().getExitCode());
        }
        if (inspect.getHostConfig() != null) {
            vo.setNetworkMode(inspect.getHostConfig().getNetworkMode());
            vo.setMemoryLimit(inspect.getHostConfig().getMemory());
            vo.setNanoCpus(inspect.getHostConfig().getNanoCPUs());
        }
        Map<String, String> ips = new LinkedHashMap<String, String>();
        if (inspect.getNetworkSettings() != null && inspect.getNetworkSettings().getNetworks() != null) {
            for (Map.Entry<String, ContainerNetwork> entry : inspect.getNetworkSettings().getNetworks().entrySet()) {
                ips.put(entry.getKey(), entry.getValue().getIpAddress());
            }
        }
        vo.setIpAddresses(ips);
        vo.setPorts(brief.getPorts());
        List<Map<String, String>> mounts = new ArrayList<Map<String, String>>();
        if (inspect.getMounts() != null) {
            for (InspectContainerResponse.Mount mount : inspect.getMounts()) {
                Map<String, String> item = new LinkedHashMap<String, String>();
                item.put("source", mount.getSource());
                item.put("destination", mount.getDestination() == null ? null : mount.getDestination().getPath());
                item.put("mode", mount.getMode());
                item.put("name", mount.getName());
                mounts.add(item);
            }
        }
        vo.setMounts(mounts);
        return vo;
    }

    public void start(String containerId) {
        ContainerVO brief = requireActionAccess(containerId);
        dockerService.startContainer(containerId);
        updateServiceStatus(brief.getServiceId(), Constants.SERVICE_RUNNING);
    }

    public void stop(String containerId) {
        ContainerVO brief = requireActionAccess(containerId);
        dockerService.stopContainer(containerId);
        updateServiceStatus(brief.getServiceId(), Constants.SERVICE_STOPPED);
    }

    public void restart(String containerId) {
        ContainerVO brief = requireActionAccess(containerId);
        dockerService.restartContainer(containerId);
        updateServiceStatus(brief.getServiceId(), Constants.SERVICE_RUNNING);
    }

    public void delete(String containerId) {
        LoginUser user = SecurityUtils.currentUser();
        InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
        ContainerVO brief = toVO(inspect);
        if (!canManage(brief, user)) {
            throw BusinessException.forbidden("无权删除该容器");
        }
        if (brief.getClusterId() != null) {
            throw BusinessException.conflict("该容器归属于实训集群，请通过集群管理删除");
        }
        if (brief.getServiceId() != null) {
            dockerService.removeContainer(containerId, true);
            nginxProxyManager.remove(brief.getServiceId());
            serviceClusterMapper.delete(new LambdaQueryWrapper<BigdataServiceCluster>()
                    .eq(BigdataServiceCluster::getServiceId, brief.getServiceId()));
            serviceMapper.deleteById(brief.getServiceId());
            return;
        }
        dockerService.removeContainer(containerId, true);
    }

    public String logs(String containerId, int tail) {
        ContainerVO brief = requireReadAccess(containerId);
        return dockerService.containerLogs(containerId, Math.max(1, Math.min(tail, 2000)));
    }

    public ContainerStatsVO stats(String containerId) {
        requireReadAccess(containerId);
        return dockerService.stats(containerId);
    }

    private ContainerVO requireReadAccess(String containerId) {
        InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
        ContainerVO brief = toVO(inspect);
        if (!canView(brief, SecurityUtils.currentUser())) {
            throw BusinessException.forbidden("无权访问该容器");
        }
        return brief;
    }

    private ContainerVO requireActionAccess(String containerId) {
        InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
        ContainerVO brief = toVO(inspect);
        if (!canManage(brief, SecurityUtils.currentUser())) {
            throw BusinessException.forbidden("无权操作该容器");
        }
        return brief;
    }

    private boolean canView(ContainerVO container, LoginUser user) {
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return true;
        }
        if (!user.hasRole(Constants.ROLE_TEACHER)) {
            return false;
        }
        if (container.getClusterId() != null) {
            BigdataCluster cluster = clusterMapper.selectById(container.getClusterId());
            return cluster != null && user.getUserId().equals(cluster.getOwnerId());
        }
        if (container.getServiceId() != null) {
            return teacherOwnsService(container.getServiceId(), user.getUserId());
        }
        return false;
    }

    private boolean canManage(ContainerVO container, LoginUser user) {
        if (user.hasRole(Constants.ROLE_ADMIN)) {
            return true;
        }
        if (!user.hasRole(Constants.ROLE_TEACHER)) {
            return false;
        }
        return canView(container, user);
    }

    private boolean teacherOwnsService(Long serviceId, Long teacherId) {
        BigdataService service = serviceMapper.selectById(serviceId);
        if (service == null) {
            return false;
        }
        if (teacherId.equals(service.getOwnerId())) {
            return true;
        }
        List<Long> clusterIds = new ArrayList<Long>();
        if (service.getClusterId() != null) {
            clusterIds.add(service.getClusterId());
        }
        for (BigdataServiceCluster link : serviceClusterMapper.selectList(
                new LambdaQueryWrapper<BigdataServiceCluster>().eq(BigdataServiceCluster::getServiceId, serviceId))) {
            if (!clusterIds.contains(link.getClusterId())) {
                clusterIds.add(link.getClusterId());
            }
        }
        for (Long clusterId : clusterIds) {
            BigdataCluster cluster = clusterMapper.selectById(clusterId);
            if (cluster != null && teacherId.equals(cluster.getOwnerId())) {
                return true;
            }
        }
        return false;
    }

    private ContainerVO toVO(Container container) {
        ContainerVO vo = new ContainerVO();
        vo.setId(container.getId());
        vo.setShortId(container.getId() == null ? null : container.getId().substring(0, Math.min(12, container.getId().length())));
        vo.setName(container.getNames() != null && container.getNames().length > 0
                ? container.getNames()[0].replaceFirst("^/", "") : container.getId());
        vo.setImage(container.getImage());
        vo.setImageId(container.getImageId());
        vo.setState(container.getState());
        vo.setStatus(container.getStatus());
        vo.setCreated(toDateTime(container.getCreated()));
        vo.setLabels(container.getLabels());
        vo.setManaged(container.getLabels() != null
                && "true".equals(container.getLabels().get(Constants.LABEL_MANAGED)));
        Map<String, String> labels = container.getLabels() == null
                ? Collections.<String, String>emptyMap() : container.getLabels();
        vo.setClusterId(parseLong(labels.get(Constants.LABEL_CLUSTER_ID)));
        vo.setNodeId(parseLong(labels.get(Constants.LABEL_NODE_ID)));
        vo.setServiceId(parseLong(labels.get(Constants.LABEL_SERVICE_ID)));
        enrichService(vo);
        vo.setNodeName(labels.get(Constants.LABEL_NODE_NAME));
        vo.setPorts(ports(container.getPorts()));
        vo.setRunning("running".equalsIgnoreCase(container.getState()));
        return vo;
    }

    private ContainerVO toVO(InspectContainerResponse inspect) {
        ContainerVO vo = new ContainerVO();
        vo.setId(inspect.getId());
        vo.setShortId(inspect.getId() == null ? null : inspect.getId().substring(0, Math.min(12, inspect.getId().length())));
        vo.setName(inspect.getName() == null ? null : inspect.getName().replaceFirst("^/", ""));
        if (inspect.getConfig() != null) {
            vo.setImage(inspect.getConfig().getImage());
            vo.setLabels(inspect.getConfig().getLabels());
        }
        vo.setImageId(inspect.getImageId());
        if (inspect.getState() != null) {
            vo.setState(inspect.getState().getStatus());
            vo.setStatus(inspect.getState().getStatus());
            vo.setRunning(Boolean.TRUE.equals(inspect.getState().getRunning()));
        }
        Map<String, String> labels = inspect.getConfig() == null || inspect.getConfig().getLabels() == null
                ? Collections.<String, String>emptyMap() : inspect.getConfig().getLabels();
        vo.setManaged("true".equals(labels.get(Constants.LABEL_MANAGED)));
        vo.setClusterId(parseLong(labels.get(Constants.LABEL_CLUSTER_ID)));
        vo.setNodeId(parseLong(labels.get(Constants.LABEL_NODE_ID)));
        vo.setServiceId(parseLong(labels.get(Constants.LABEL_SERVICE_ID)));
        enrichService(vo);
        vo.setNodeName(labels.get(Constants.LABEL_NODE_NAME));
        return vo;
    }

    private void enrichService(ContainerVO vo) {
        if (vo.getServiceId() == null) {
            return;
        }
        BigdataService service = serviceMapper.selectById(vo.getServiceId());
        if (service == null) {
            return;
        }
        vo.setServiceName(service.getServiceName());
        vo.setServiceStatus(service.getStatus());
        vo.setServiceHealth(service.getHealthStatus());
        if (service.getProxyEnabled() != null && service.getProxyEnabled() == 1
                && StringUtils.hasText(service.getAccessPath())) {
            vo.setProxyUrl("/" + service.getAccessPath() + "/");
        }
        if (StringUtils.hasText(properties.getPlatform().getPublicHost()) && service.getHostPort() != null) {
            vo.setDirectUrl("http://" + properties.getPlatform().getPublicHost()
                    + ":" + service.getHostPort() + "/");
        }
    }

    private void updateServiceStatus(Long serviceId, String status) {
        if (serviceId == null) {
            return;
        }
        BigdataService service = serviceMapper.selectById(serviceId);
        if (service != null) {
            service.setStatus(status);
            serviceMapper.updateById(service);
        }
    }

    private Map<String, String> ports(ContainerPort[] ports) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        if (ports == null) {
            return result;
        }
        for (ContainerPort port : ports) {
            result.put(port.getPrivatePort() + "/" + port.getType(),
                    port.getPublicPort() == null ? "" : String.valueOf(port.getPublicPort()));
        }
        return result;
    }

    private Long parseLong(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private LocalDateTime toDateTime(Long epochSeconds) {
        return epochSeconds == null ? null
                : LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), ZoneId.systemDefault());
    }
}
