package com.bigdata.training.cluster;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
import com.bigdata.training.docker.CreateContainerResult;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.docker.ExecResult;
import com.bigdata.training.dto.ClusterCreateRequest;
import com.bigdata.training.dto.ClusterUpdateRequest;
import com.bigdata.training.entity.BigdataCluster;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.entity.BigdataImage;
import com.bigdata.training.entity.BigdataService;
import com.bigdata.training.entity.BigdataServiceCluster;
import com.bigdata.training.entity.BigdataTask;
import com.bigdata.training.image.ImageService;
import com.bigdata.training.mapper.BigdataClusterMapper;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.mapper.BigdataServiceClusterMapper;
import com.bigdata.training.mapper.BigdataServiceMapper;
import com.bigdata.training.mapper.BigdataTaskMapper;
import com.bigdata.training.security.LoginUser;
import com.bigdata.training.vo.ClusterDetailVO;
import com.bigdata.training.vo.ClusterEnvironmentVO;
import com.bigdata.training.vo.ClusterVO;
import com.bigdata.training.vo.EnvironmentCheckVO;
import com.bigdata.training.vo.NetworkInfoVO;
import com.bigdata.training.vo.NodeVO;
import com.bigdata.training.vo.ServiceBriefVO;
import com.fasterxml.jackson.core.type.TypeReference;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerNetwork;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Network;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ClusterService {

    private static final Logger log = LoggerFactory.getLogger(ClusterService.class);

    private static final String[] PRACTICE_NODES = new String[]{"master", "slave1", "slave2"};

    private final BigdataClusterMapper clusterMapper;
    private final BigdataClusterNodeMapper nodeMapper;
    private final BigdataServiceMapper serviceMapper;
    private final BigdataServiceClusterMapper serviceClusterMapper;
    private final BigdataTaskMapper taskMapper;
    private final ImageService imageService;
    private final DockerService dockerService;
    private final ClusterAccessService accessService;
    private final AppProperties properties;

    public ClusterService(BigdataClusterMapper clusterMapper, BigdataClusterNodeMapper nodeMapper,
                          BigdataServiceMapper serviceMapper, BigdataServiceClusterMapper serviceClusterMapper,
                          BigdataTaskMapper taskMapper, ImageService imageService, DockerService dockerService,
                          ClusterAccessService accessService, AppProperties properties) {
        this.clusterMapper = clusterMapper;
        this.nodeMapper = nodeMapper;
        this.serviceMapper = serviceMapper;
        this.serviceClusterMapper = serviceClusterMapper;
        this.taskMapper = taskMapper;
        this.imageService = imageService;
        this.dockerService = dockerService;
        this.accessService = accessService;
        this.properties = properties;
    }

    // ------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------

    public PageResult<ClusterVO> page(Long page, Long size, String keyword, String status) {
        LoginUser user = SecurityUtils.currentUser();
        LambdaQueryWrapper<BigdataCluster> wrapper = new LambdaQueryWrapper<BigdataCluster>();
        if (user.hasRole(Constants.ROLE_TEACHER) && !user.hasRole(Constants.ROLE_ADMIN)) {
            wrapper.eq(BigdataCluster::getOwnerId, user.getUserId());
        } else if (user.hasRole(Constants.ROLE_STUDENT) && !user.hasRole(Constants.ROLE_ADMIN)) {
            wrapper.inSql(BigdataCluster::getId,
                    "SELECT t.cluster_id FROM bigdata_task t JOIN bigdata_task_user tu ON tu.task_id = t.id " +
                            "WHERE t.deleted = 0 AND tu.deleted = 0 AND t.status = 'RUNNING' AND tu.user_id = " + user.getUserId());
        }
        if (StringUtils.hasText(keyword)) {
            String value = keyword.trim();
            wrapper.and(w -> w.like(BigdataCluster::getClusterName, value)
                    .or().like(BigdataCluster::getClusterCode, value)
                    .or().like(BigdataCluster::getOwnerName, value));
        }
        if (StringUtils.hasText(status)) {
            wrapper.eq(BigdataCluster::getStatus, status.trim());
        }
        wrapper.orderByDesc(BigdataCluster::getCreateTime);
        Page<BigdataCluster> result = clusterMapper.selectPage(
                new Page<BigdataCluster>(PageUtils.page(page), PageUtils.size(size, 10, 100)), wrapper);
        List<ClusterVO> records = new ArrayList<ClusterVO>();
        for (BigdataCluster cluster : result.getRecords()) {
            records.add(toVO(cluster, nodeMapper.selectByClusterId(cluster.getId())));
        }
        return PageResult.of(records, result.getTotal(), result.getCurrent(), result.getSize());
    }

    public ClusterDetailVO detail(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(id, user);
        return buildDetail(cluster, true);
    }

    public ClusterDetailVO refresh(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(id, user);
        return buildDetail(cluster, true);
    }

    public List<NodeVO> nodes(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(id, user);
        return buildNodeVOs(nodeMapper.selectByClusterId(cluster.getId()), cluster);
    }

    // ------------------------------------------------------------
    // 创建
    // ------------------------------------------------------------

    public ClusterDetailVO create(ClusterCreateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        String mode = request.getMode().trim().toUpperCase();
        if (!Constants.MODE_PREINSTALLED.equals(mode) && !Constants.MODE_PRACTICE.equals(mode)) {
            throw new BusinessException("创建模式只能为 PREINSTALLED 或 PRACTICE");
        }
        String clusterName = ValidationUtils.requireText(request.getClusterName(), "集群名称", 64);
        if (clusterMapper.selectCount(new LambdaQueryWrapper<BigdataCluster>()
                .eq(BigdataCluster::getClusterName, clusterName)) > 0) {
            throw BusinessException.conflict("集群名称已存在");
        }

        long clusterId = IdWorker.getId();
        List<PreparedNode> preparedNodes = prepareNodes(request, mode, clusterId, user, user.hasRole(Constants.ROLE_ADMIN));
        int totalMemory = 0;
        double totalCpu = 0;
        for (PreparedNode prepared : preparedNodes) {
            totalMemory += prepared.memoryMb;
            totalCpu += prepared.cpu;
        }
        if (totalMemory > properties.getCluster().getMaxTotalMemoryMb()) {
            throw new BusinessException("集群内存总量不能超过 " + properties.getCluster().getMaxTotalMemoryMb() + " MB");
        }
        if (totalCpu > properties.getCluster().getMaxCpu() * preparedNodes.size()) {
            throw new BusinessException("CPU 配置超出平台允许范围");
        }

        BigdataCluster cluster = new BigdataCluster();
        cluster.setId(clusterId);
        cluster.setClusterName(clusterName);
        cluster.setClusterCode(IdUtils.clusterCode());
        cluster.setMode(mode);
        cluster.setStatus(Constants.STATUS_CREATING);
        cluster.setDescription(ValidationUtils.optionalText(request.getDescription(), "描述", 500));
        cluster.setOwnerId(user.getUserId());
        cluster.setOwnerName(StringUtils.hasText(user.getRealName()) ? user.getRealName() : user.getUsername());
        cluster.setNetworkName("bd-net-" + clusterId);
        cluster.setNodeCount(preparedNodes.size());
        cluster.setCpuLimit(BigDecimal.valueOf(totalCpu).setScale(2, BigDecimal.ROUND_HALF_UP));
        cluster.setMemoryLimitMb(totalMemory);
        cluster.setSshTrust(Boolean.FALSE.equals(request.getSshTrust()) ? 0 : 1);
        clusterMapper.insert(cluster);

        List<BigdataClusterNode> nodes = new ArrayList<BigdataClusterNode>();
        for (PreparedNode prepared : preparedNodes) {
            BigdataClusterNode node = prepared.toEntity(clusterId);
            nodeMapper.insert(node);
            nodes.add(node);
        }

        String networkId = null;
        try {
            if (!dockerService.ping()) {
                throw new BusinessException(503, "Docker 服务不可用，无法创建集群");
            }
            Map<String, String> networkLabels = new LinkedHashMap<String, String>();
            networkLabels.put(Constants.LABEL_MANAGED, "true");
            networkLabels.put(Constants.LABEL_CLUSTER_ID, String.valueOf(clusterId));
            networkLabels.put(Constants.LABEL_MODE, mode);
            networkId = dockerService.ensureNetwork(cluster.getNetworkName(), networkLabels);
            cluster.setNetworkId(networkId);
            clusterMapper.updateById(cluster);

            List<String> warnings = new ArrayList<String>();
            for (int i = 0; i < preparedNodes.size(); i++) {
                PreparedNode prepared = preparedNodes.get(i);
                BigdataClusterNode node = nodes.get(i);
                try {
                    createAndStartNode(cluster, prepared, node, warnings);
                } catch (Exception e) {
                    node.setStatus(Constants.STATUS_ERROR);
                    node.setErrorMessage(ValidationUtils.safeErrorMessage("节点 " + node.getNodeName() + " 创建失败: " + e.getMessage(), 900));
                    nodeMapper.updateById(node);
                    throw e;
                }
            }

            warnings.addAll(configureHosts(nodes));
            if (cluster.getSshTrust() != null && cluster.getSshTrust() == 1) {
                warnings.addAll(configureSshTrust(nodes));
            }

            cluster.setStatus(Constants.STATUS_RUNNING);
            cluster.setStartTime(LocalDateTime.now());
            cluster.setErrorMessage(warnings.isEmpty() ? null
                    : ValidationUtils.safeErrorMessage(String.join("；", warnings), 900));
            clusterMapper.updateById(cluster);
            log.info("集群创建成功 id={}, name={}, nodes={}", clusterId, clusterName, nodes.size());
            return buildDetail(cluster, false);
        } catch (Exception e) {
            log.error("集群创建失败 id={}, name={}: {}", clusterId, clusterName, e.getMessage(), e);
            String rollbackMessage = rollback(cluster, nodes);
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            cluster.setStatus(Constants.STATUS_ERROR);
            cluster.setErrorMessage(ValidationUtils.safeErrorMessage(message + (rollbackMessage.isEmpty() ? "" : "；" + rollbackMessage), 900));
            cluster.setNetworkId(null);
            clusterMapper.updateById(cluster);
            for (BigdataClusterNode node : nodes) {
                if (node.getContainerId() == null) {
                    node.setStatus(Constants.STATUS_ERROR);
                    if (node.getErrorMessage() == null) {
                        node.setErrorMessage("集群创建失败");
                    }
                    nodeMapper.updateById(node);
                }
            }
            if (e instanceof BusinessException) {
                throw (BusinessException) e;
            }
            throw new BusinessException("集群创建失败，已执行资源回滚: " + message);
        }
    }

    private void createAndStartNode(BigdataCluster cluster, PreparedNode prepared, BigdataClusterNode node,
                                    List<String> warnings) {
        Map<String, String> labels = new LinkedHashMap<String, String>();
        labels.put(Constants.LABEL_MANAGED, "true");
        labels.put(Constants.LABEL_CLUSTER_ID, String.valueOf(cluster.getId()));
        labels.put(Constants.LABEL_NODE_ID, String.valueOf(node.getId()));
        labels.put(Constants.LABEL_NODE_NAME, node.getNodeName());
        labels.put(Constants.LABEL_ROLE, node.getRole() == null ? "NODE" : node.getRole());
        labels.put(Constants.LABEL_MODE, cluster.getMode());
        labels.put(Constants.LABEL_CREATED_BY, cluster.getOwnerName() == null ? "" : cluster.getOwnerName());

        ContainerSpec spec = new ContainerSpec();
        spec.setName(node.getContainerName());
        spec.setImage(prepared.repository + ":" + prepared.tag);
        spec.setHostname(node.getHostname());
        spec.setNetworkName(cluster.getNetworkName());
        spec.setAliases(prepared.aliases);
        spec.setLabels(labels);
        spec.setCpu(prepared.cpu);
        spec.setMemoryMb(prepared.memoryMb);
        spec.setDiskGb(prepared.diskGb);
        spec.setStartupCommand(prepared.startupCommand);
        spec.setPorts(prepared.ports);
        spec.setVolumes(prepared.volumes);
        spec.setEnv(prepared.envList);
        spec.getSecurityOpts().add("no-new-privileges:true");

        CreateContainerResult createResult = dockerService.createContainerDetailed(spec);
        String containerId = createResult.getContainerId();
        node.setContainerId(containerId);
        node.setDiskQuotaApplied(createResult.isDiskQuotaApplied() ? 1 : 0);
        node.setStatus("CREATED");
        nodeMapper.updateById(node);
        if (createResult.getWarning() != null) {
            warnings.add(createResult.getWarning());
        }

        dockerService.startContainer(containerId);
        InspectContainerResponse inspect = waitRunning(containerId);
        if (inspect == null || inspect.getState() == null || !Boolean.TRUE.equals(inspect.getState().getRunning())) {
            String logs = dockerService.containerLogs(containerId, 80);
            throw new BusinessException("节点 " + node.getNodeName() + " 启动失败: " + ValidationUtils.safeErrorMessage(logs, 500));
        }
        String ip = dockerService.containerIp(containerId, cluster.getNetworkName());
        node.setIpAddress(ip);
        node.setStatus(Constants.STATUS_RUNNING);
        nodeMapper.updateById(node);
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
            } catch (Exception e) {
                log.debug("等待容器启动: {}", e.getMessage());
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

    // ------------------------------------------------------------
    // 启停、修改、删除
    // ------------------------------------------------------------

    public ClusterDetailVO update(Long id, ClusterUpdateRequest request) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireManage(id, user);
        String name = ValidationUtils.requireText(request.getClusterName(), "集群名称", 64);
        if (!name.equals(cluster.getClusterName()) && clusterMapper.selectCount(
                new LambdaQueryWrapper<BigdataCluster>().eq(BigdataCluster::getClusterName, name)
                        .ne(BigdataCluster::getId, id)) > 0) {
            throw BusinessException.conflict("集群名称已存在");
        }
        cluster.setClusterName(name);
        cluster.setDescription(ValidationUtils.optionalText(request.getDescription(), "描述", 500));
        clusterMapper.updateById(cluster);
        return buildDetail(cluster, true);
    }

    public ClusterDetailVO start(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireManage(id, user);
        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(id);
        if (nodes.isEmpty()) {
            throw new BusinessException("集群没有节点记录");
        }
        for (BigdataClusterNode node : nodes) {
            requireOwnedContainer(cluster, node);
            InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
            if (inspect.getState() == null || !Boolean.TRUE.equals(inspect.getState().getRunning())) {
                dockerService.startContainer(node.getContainerId());
            }
            node.setStatus(Constants.STATUS_RUNNING);
            node.setErrorMessage(null);
            nodeMapper.updateById(node);
        }
        cluster.setStartTime(LocalDateTime.now());
        cluster.setStopTime(null);
        clusterMapper.updateById(cluster);
        return buildDetail(accessService.requireCluster(id), true);
    }

    public ClusterDetailVO stop(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireManage(id, user);
        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(id);
        for (BigdataClusterNode node : nodes) {
            if (!StringUtils.hasText(node.getContainerId())) {
                continue;
            }
            requireOwnedContainer(cluster, node);
            dockerService.stopContainer(node.getContainerId());
            node.setStatus(Constants.STATUS_STOPPED);
            nodeMapper.updateById(node);
        }
        cluster.setStopTime(LocalDateTime.now());
        cluster.setStatus(Constants.STATUS_STOPPED);
        clusterMapper.updateById(cluster);
        return buildDetail(accessService.requireCluster(id), true);
    }

    public ClusterDetailVO restart(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireManage(id, user);
        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(id);
        for (BigdataClusterNode node : nodes) {
            requireOwnedContainer(cluster, node);
            dockerService.restartContainer(node.getContainerId());
            node.setStatus(Constants.STATUS_RUNNING);
            node.setErrorMessage(null);
            nodeMapper.updateById(node);
        }
        cluster.setStartTime(LocalDateTime.now());
        cluster.setStopTime(null);
        clusterMapper.updateById(cluster);
        return buildDetail(accessService.requireCluster(id), true);
    }

    @Transactional
    public void delete(Long id) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireManage(id, user);
        Long services = serviceMapper.selectCount(new LambdaQueryWrapper<BigdataService>()
                .eq(BigdataService::getClusterId, id));
        Long linkedServices = serviceClusterMapper.selectCount(new LambdaQueryWrapper<BigdataServiceCluster>()
                .eq(BigdataServiceCluster::getClusterId, id));
        if ((services != null && services > 0) || (linkedServices != null && linkedServices > 0)) {
            throw BusinessException.conflict("该集群仍关联可视化服务，请先删除可视化服务");
        }
        Long activeTasks = taskMapper.selectCount(new LambdaQueryWrapper<BigdataTask>()
                .eq(BigdataTask::getClusterId, id)
                .ne(BigdataTask::getStatus, Constants.TASK_FINISHED));
        if (activeTasks != null && activeTasks > 0) {
            throw BusinessException.conflict("该集群仍关联未结束的实训任务，请先结束任务");
        }

        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(id);
        for (BigdataClusterNode node : nodes) {
            if (!StringUtils.hasText(node.getContainerId())) {
                continue;
            }
            try {
                InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
                String clusterLabel = inspect.getConfig() == null ? null
                        : inspect.getConfig().getLabels().get(Constants.LABEL_CLUSTER_ID);
                if (!String.valueOf(id).equals(clusterLabel)) {
                    log.warn("跳过不属于该集群的容器 id={}, label={}", node.getContainerId(), clusterLabel);
                    continue;
                }
                dockerService.removeContainer(node.getContainerId(), true);
            } catch (Exception e) {
                log.warn("删除节点容器失败 node={}: {}", node.getNodeName(), e.getMessage());
            }
        }
        if (StringUtils.hasText(cluster.getNetworkId())) {
            try {
                Network network = dockerService.inspectNetwork(cluster.getNetworkId());
                String clusterLabel = network.getLabels() == null ? null
                        : network.getLabels().get(Constants.LABEL_CLUSTER_ID);
                if (String.valueOf(id).equals(clusterLabel)) {
                    dockerService.removeNetwork(cluster.getNetworkId());
                }
            } catch (Exception e) {
                log.warn("删除集群网络失败 network={}: {}", cluster.getNetworkName(), e.getMessage());
            }
        }
        for (BigdataClusterNode node : nodes) {
            nodeMapper.deleteById(node.getId());
        }
        cluster.setStatus(Constants.STATUS_DELETED);
        cluster.setStopTime(LocalDateTime.now());
        clusterMapper.deleteById(id);
        log.info("集群已删除 id={}, name={}", id, cluster.getClusterName());
    }

    // ------------------------------------------------------------
    // 节点资源与检查
    // ------------------------------------------------------------

    public String nodeLogs(Long clusterId, Long nodeId, int tail) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(clusterId, user);
        BigdataClusterNode node = accessService.requireNode(clusterId, nodeId);
        if (!StringUtils.hasText(node.getContainerId())) {
            throw new BusinessException("该节点没有关联容器");
        }
        return dockerService.containerLogs(node.getContainerId(), Math.max(1, Math.min(tail, 2000)));
    }

    public com.bigdata.training.vo.ContainerStatsVO nodeStats(Long clusterId, Long nodeId) {
        LoginUser user = SecurityUtils.currentUser();
        accessService.requireView(clusterId, user);
        BigdataClusterNode node = accessService.requireNode(clusterId, nodeId);
        if (!StringUtils.hasText(node.getContainerId())) {
            throw new BusinessException("该节点没有关联容器");
        }
        return dockerService.stats(node.getContainerId());
    }

    public NetworkInfoVO nodeNetwork(Long clusterId, Long nodeId) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(clusterId, user);
        BigdataClusterNode node = accessService.requireNode(clusterId, nodeId);
        NetworkInfoVO vo = new NetworkInfoVO();
        vo.setNodeId(node.getId());
        vo.setNodeName(node.getNodeName());
        vo.setContainerId(node.getContainerId());
        vo.setNetworkName(cluster.getNetworkName());
        vo.setNetworkId(cluster.getNetworkId());
        if (!StringUtils.hasText(node.getContainerId())) {
            return vo;
        }
        InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
        if (inspect.getNetworkSettings() != null && inspect.getNetworkSettings().getNetworks() != null) {
            ContainerNetwork network = inspect.getNetworkSettings().getNetworks().get(cluster.getNetworkName());
            if (network != null) {
                vo.setIpAddress(network.getIpAddress());
                vo.setGateway(network.getGateway());
                vo.setMacAddress(network.getMacAddress());
                vo.setAliases(network.getAliases());
            }
        }
        List<NetworkInfoVO.NetworkPeerVO> peers = new ArrayList<NetworkInfoVO.NetworkPeerVO>();
        for (BigdataClusterNode other : nodeMapper.selectByClusterId(clusterId)) {
            if (other.getId().equals(nodeId)) {
                continue;
            }
            NetworkInfoVO.NetworkPeerVO peer = new NetworkInfoVO.NetworkPeerVO();
            peer.setNodeId(other.getId());
            peer.setNodeName(other.getNodeName());
            peer.setIpAddress(other.getIpAddress());
            peer.setHostname(other.getHostname());
            peers.add(peer);
        }
        vo.setPeers(peers);
        return vo;
    }

    public ClusterEnvironmentVO environmentCheck(Long clusterId) {
        LoginUser user = SecurityUtils.currentUser();
        BigdataCluster cluster = accessService.requireView(clusterId, user);
        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(clusterId);
        ClusterEnvironmentVO result = new ClusterEnvironmentVO();
        result.setClusterId(clusterId);
        result.setClusterName(cluster.getClusterName());
        result.setCheckedAt(LocalDateTime.now());
        List<EnvironmentCheckVO> checks = new ArrayList<EnvironmentCheckVO>();
        for (BigdataClusterNode node : nodes) {
            checks.add(checkNode(node));
        }
        result.setNodes(checks);
        return result;
    }

    public EnvironmentCheckVO nodeEnvironment(Long clusterId, Long nodeId) {
        LoginUser user = SecurityUtils.currentUser();
        accessService.requireView(clusterId, user);
        return checkNode(accessService.requireNode(clusterId, nodeId));
    }

    private EnvironmentCheckVO checkNode(BigdataClusterNode node) {
        EnvironmentCheckVO vo = new EnvironmentCheckVO();
        vo.setNodeId(node.getId());
        vo.setNodeName(node.getNodeName());
        vo.setContainerId(node.getContainerId());
        vo.setCheckedAt(LocalDateTime.now());
        if (!StringUtils.hasText(node.getContainerId())) {
            vo.setError("节点没有关联容器");
            return vo;
        }
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
            boolean running = inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning());
            vo.setRunning(running);
            if (!running) {
                vo.setError("容器未运行");
                return vo;
            }
            String script = "printf 'HOSTNAME=%s\\n' \"$(hostname 2>/dev/null)\"; " +
                    "printf 'OS=%s\\n' \"$(cat /etc/redhat-release 2>/dev/null || head -1 /etc/os-release 2>/dev/null)\"; " +
                    "for c in java javac ssh sshd ssh-keygen scp hadoop hdfs yarn spark-submit spark-shell hive beeline python python3 mysql; do " +
                    "p=$(command -v $c 2>/dev/null); printf 'TOOL:%s=%s\\n' \"$c\" \"$p\"; done; " +
                    "if command -v ss >/dev/null 2>&1; then " +
                    "if ss -lnt 2>/dev/null | grep -q ':22 '; then printf 'SSH_LISTEN=yes\\n'; else printf 'SSH_LISTEN=no\\n'; fi; fi";
            ExecResult exec = dockerService.execCapture(node.getContainerId(), 25, "sh", "-c", script);
            if (exec.getOutput() == null) {
                vo.setError("环境检查无输出");
                return vo;
            }
            Map<String, String> tools = new LinkedHashMap<String, String>();
            for (String line : exec.getOutput().split("\\r?\\n")) {
                if (line.startsWith("TOOL:")) {
                    int index = line.indexOf('=');
                    if (index > 5) {
                        tools.put(line.substring(5, index), line.substring(index + 1));
                    }
                } else if (line.startsWith("HOSTNAME=")) {
                    vo.setHostname(line.substring("HOSTNAME=".length()));
                } else if (line.startsWith("OS=")) {
                    vo.setOs(line.substring(3));
                } else if (line.startsWith("SSH_LISTEN=")) {
                    tools.put("sshd:listen", line.substring("SSH_LISTEN=".length()));
                }
            }
            vo.setTools(tools);
        } catch (Exception e) {
            vo.setError(ValidationUtils.safeErrorMessage(e.getMessage(), 500));
        }
        return vo;
    }

    // ------------------------------------------------------------
    // 详情组装与状态同步
    // ------------------------------------------------------------

    private ClusterDetailVO buildDetail(BigdataCluster cluster, boolean sync) {
        List<BigdataClusterNode> nodes = nodeMapper.selectByClusterId(cluster.getId());
        boolean dockerConnected = dockerService.ping();
        if (sync && dockerConnected) {
            syncNodeStatuses(cluster, nodes);
            cluster = accessService.requireCluster(cluster.getId());
            nodes = nodeMapper.selectByClusterId(cluster.getId());
        }
        ClusterDetailVO vo = new ClusterDetailVO();
        copyCluster(cluster, vo);
        vo.setDockerConnected(dockerConnected);
        if (!dockerConnected) {
            vo.setDockerMessage("Docker 服务当前不可用，节点状态来自最近一次记录");
        }
        vo.setNodes(buildNodeVOs(nodes, cluster));
        vo.setServices(buildServiceBriefs(cluster.getId()));
        int running = 0;
        int diskTotal = 0;
        java.util.List<String> aliases = new ArrayList<String>();
        for (BigdataClusterNode node : nodes) {
            if (Constants.STATUS_RUNNING.equals(node.getStatus())) {
                running++;
            }
            if (node.getDiskGb() != null) {
                diskTotal += node.getDiskGb();
            }
            String alias = imageService.aliasOf(node.getImageName(), node.getImageTag());
            if (!aliases.contains(alias)) {
                aliases.add(alias);
            }
        }
        vo.setRunningNodeCount(running);
        vo.setDiskTotalGb(diskTotal);
        vo.setImageAliases(aliases);
        return vo;
    }

    private List<NodeVO> buildNodeVOs(List<BigdataClusterNode> nodes, BigdataCluster cluster) {
        List<NodeVO> result = new ArrayList<NodeVO>();
        for (BigdataClusterNode node : nodes) {
            NodeVO vo = new NodeVO();
            vo.setId(node.getId());
            vo.setClusterId(node.getClusterId());
            vo.setNodeName(node.getNodeName());
            vo.setHostname(node.getHostname());
            vo.setContainerId(node.getContainerId());
            vo.setContainerName(node.getContainerName());
            vo.setImageName(node.getImageName());
            vo.setImageTag(node.getImageTag());
            vo.setRole(node.getRole());
            vo.setIpAddress(node.getIpAddress());
            vo.setSshPort(node.getSshPort());
            vo.setCpuLimit(node.getCpuLimit());
            vo.setMemoryLimitMb(node.getMemoryLimitMb());
            vo.setDiskGb(node.getDiskGb());
            vo.setDiskQuotaApplied(node.getDiskQuotaApplied());
            vo.setStatus(node.getStatus());
            vo.setStartupCommand(node.getStartupCommand());
            vo.setErrorMessage(node.getErrorMessage());
            vo.setCreateTime(node.getCreateTime());
            vo.setUpdateTime(node.getUpdateTime());
            vo.setPorts(parsePorts(node.getHostPorts()));
            vo.setVolumes(parseVolumes(node.getVolumeJson()));
            vo.setEnv(parseEnv(node.getEnvJson()));
            vo.setLiveStatus(liveStatus(node.getContainerId(), node.getStatus()));
            result.add(vo);
        }
        return result;
    }

    private List<ServiceBriefVO> buildServiceBriefs(Long clusterId) {
        List<BigdataService> services = serviceMapper.selectList(new LambdaQueryWrapper<BigdataService>()
                .eq(BigdataService::getClusterId, clusterId)
                .orderByDesc(BigdataService::getCreateTime));
        List<Long> linkedIds = serviceClusterMapper.selectList(new LambdaQueryWrapper<BigdataServiceCluster>()
                        .eq(BigdataServiceCluster::getClusterId, clusterId))
                .stream().map(BigdataServiceCluster::getServiceId).collect(Collectors.toList());
        if (!linkedIds.isEmpty()) {
            List<BigdataService> linked = serviceMapper.selectList(new LambdaQueryWrapper<BigdataService>()
                    .in(BigdataService::getId, linkedIds)
                    .orderByDesc(BigdataService::getCreateTime));
            for (BigdataService service : linked) {
                boolean exists = false;
                for (BigdataService item : services) {
                    if (item.getId().equals(service.getId())) {
                        exists = true;
                        break;
                    }
                }
                if (!exists) {
                    services.add(service);
                }
            }
        }
        List<ServiceBriefVO> result = new ArrayList<ServiceBriefVO>();
        for (BigdataService service : services) {
            ServiceBriefVO vo = new ServiceBriefVO();
            vo.setId(service.getId());
            vo.setServiceName(service.getServiceName());
            vo.setStatus(service.getStatus());
            vo.setHealthStatus(service.getHealthStatus());
            vo.setInternalPort(service.getInternalPort());
            vo.setHostPort(service.getHostPort());
            vo.setProxyEnabled(service.getProxyEnabled() != null && service.getProxyEnabled() == 1);
            if (vo.isProxyEnabled()) {
                vo.setProxyUrl(properties.getNginx().getPublicPrefix() + "/" + service.getId() + "/");
            }
            result.add(vo);
        }
        return result;
    }

    private void syncNodeStatuses(BigdataCluster cluster, List<BigdataClusterNode> nodes) {
        int running = 0;
        int stopped = 0;
        int errors = 0;
        for (BigdataClusterNode node : nodes) {
            String status = node.getStatus();
            if (!StringUtils.hasText(node.getContainerId())) {
                errors++;
            } else {
                try {
                    InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
                    if (inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning())) {
                        status = Constants.STATUS_RUNNING;
                        running++;
                    } else {
                        status = Constants.STATUS_STOPPED;
                        stopped++;
                    }
                    String ip = dockerService.containerIp(node.getContainerId(), cluster.getNetworkName());
                    if (StringUtils.hasText(ip)) {
                        node.setIpAddress(ip);
                    }
                } catch (Exception e) {
                    status = "MISSING";
                    errors++;
                }
            }
            if (!status.equals(node.getStatus())) {
                node.setStatus(status);
                nodeMapper.updateById(node);
            }
        }
        String clusterStatus;
        if (running == nodes.size() && running > 0) {
            clusterStatus = Constants.STATUS_RUNNING;
        } else if (running > 0) {
            clusterStatus = Constants.STATUS_PARTIAL;
        } else if (errors > 0) {
            clusterStatus = Constants.STATUS_ERROR;
        } else if (stopped > 0) {
            clusterStatus = Constants.STATUS_STOPPED;
        } else {
            clusterStatus = cluster.getStatus();
        }
        if (!clusterStatus.equals(cluster.getStatus()) && !Constants.STATUS_DELETED.equals(cluster.getStatus())) {
            cluster.setStatus(clusterStatus);
            clusterMapper.updateById(cluster);
        }
    }

    private String liveStatus(String containerId, String fallback) {
        if (!StringUtils.hasText(containerId)) {
            return fallback;
        }
        try {
            InspectContainerResponse inspect = dockerService.inspectContainer(containerId);
            return inspect.getState() != null && Boolean.TRUE.equals(inspect.getState().getRunning())
                    ? Constants.STATUS_RUNNING : Constants.STATUS_STOPPED;
        } catch (Exception e) {
            return "MISSING";
        }
    }

    private void copyCluster(BigdataCluster cluster, ClusterVO vo) {
        vo.setId(cluster.getId());
        vo.setClusterName(cluster.getClusterName());
        vo.setClusterCode(cluster.getClusterCode());
        vo.setMode(cluster.getMode());
        vo.setStatus(cluster.getStatus());
        vo.setDescription(cluster.getDescription());
        vo.setOwnerId(cluster.getOwnerId());
        vo.setOwnerName(cluster.getOwnerName());
        vo.setNetworkId(cluster.getNetworkId());
        vo.setNetworkName(cluster.getNetworkName());
        vo.setNodeCount(cluster.getNodeCount());
        vo.setCpuLimit(cluster.getCpuLimit());
        vo.setMemoryLimitMb(cluster.getMemoryLimitMb());
        vo.setSshTrust(cluster.getSshTrust());
        vo.setErrorMessage(cluster.getErrorMessage());
        vo.setStartTime(cluster.getStartTime());
        vo.setStopTime(cluster.getStopTime());
        vo.setCreateTime(cluster.getCreateTime());
        vo.setUpdateTime(cluster.getUpdateTime());
    }

    private ClusterVO toVO(BigdataCluster cluster, List<BigdataClusterNode> nodes) {
        ClusterVO vo = new ClusterVO();
        copyCluster(cluster, vo);
        int running = 0;
        int diskTotal = 0;
        java.util.List<String> aliases = new ArrayList<String>();
        for (BigdataClusterNode node : nodes) {
            if (Constants.STATUS_RUNNING.equals(node.getStatus())) {
                running++;
            }
            if (node.getDiskGb() != null) {
                diskTotal += node.getDiskGb();
            }
            String alias = imageService.aliasOf(node.getImageName(), node.getImageTag());
            if (!aliases.contains(alias)) {
                aliases.add(alias);
            }
        }
        vo.setRunningNodeCount(running);
        vo.setDiskTotalGb(diskTotal);
        vo.setImageAliases(aliases);
        return vo;
    }

    // ------------------------------------------------------------
    // 节点准备
    // ------------------------------------------------------------

    private List<PreparedNode> prepareNodes(ClusterCreateRequest request, String mode,
                                             long clusterId, LoginUser owner, boolean allowOverrides) {
        List<PreparedNode> result = new ArrayList<PreparedNode>();
        Map<String, ClusterCreateRequest.NodeSpec> requested = new LinkedHashMap<String, ClusterCreateRequest.NodeSpec>();
        if (request.getNodes() != null) {
            for (ClusterCreateRequest.NodeSpec spec : request.getNodes()) {
                String name = ValidationUtils.nodeName(spec.getNodeName());
                if (requested.containsKey(name.toLowerCase())) {
                    throw new BusinessException("节点名称重复: " + name);
                }
                requested.put(name.toLowerCase(), spec);
            }
        }
        if (Constants.MODE_PRACTICE.equals(mode)) {
            for (String fixedName : PRACTICE_NODES) {
                BigdataImage config = imageService.findConfigByPurposeAndName(Constants.PURPOSE_PRACTICE, fixedName, null);
                if (config == null) {
                    throw new BusinessException("未找到练习模式镜像配置: " + fixedName);
                }
                ClusterCreateRequest.NodeSpec spec = requested.get(fixedName);
                if (spec == null) {
                    spec = new ClusterCreateRequest.NodeSpec();
                    spec.setNodeName(fixedName);
                }
                String role = fixedName.equals("master") ? "MASTER" : "WORKER";
                if (StringUtils.hasText(config.getNodeRole())) {
                    role = config.getNodeRole();
                }
                result.add(prepareNode(clusterId, spec, config, role, owner, mode, allowOverrides));
            }
            for (String name : requested.keySet()) {
                if (!name.equals("master") && !name.equals("slave1") && !name.equals("slave2")) {
                    throw new BusinessException("自主安装模式只允许 master、slave1、slave2 三个节点");
                }
            }
            return result;
        }

        if (request.getNodes() == null || request.getNodes().isEmpty()) {
            throw new BusinessException("预装模式至少需要选择一个节点镜像");
        }
        if (request.getNodes().size() > properties.getCluster().getMaxNodes()) {
            throw new BusinessException("节点数量不能超过 " + properties.getCluster().getMaxNodes());
        }
        Set<String> names = new LinkedHashSet<String>();
        for (ClusterCreateRequest.NodeSpec spec : request.getNodes()) {
            String name = ValidationUtils.nodeName(spec.getNodeName());
            if (!names.add(name.toLowerCase())) {
                throw new BusinessException("节点名称重复: " + name);
            }
            String imageName = ValidationUtils.imagePart(spec.getImageName(), "镜像名称");
            String imageTag = StringUtils.hasText(spec.getImageTag()) ? spec.getImageTag().trim() : "latest";
            BigdataImage config = resolveBigdataConfig(imageName, imageTag);
            if (config == null) {
                throw new BusinessException("镜像 " + imageName + ":" + imageTag + " 未在镜像管理中配置为实训镜像");
            }
            String role = StringUtils.hasText(spec.getRole()) ? spec.getRole().trim()
                    : (StringUtils.hasText(config.getNodeRole()) ? config.getNodeRole() : "NODE");
            result.add(prepareNode(clusterId, spec, config, role, owner, mode, allowOverrides));
        }
        return result;
    }

    private BigdataImage resolveBigdataConfig(String imageName, String imageTag) {
        List<BigdataImage> configs = imageService.configs();
        for (BigdataImage config : configs) {
            if (Constants.PURPOSE_QUESTION.equals(config.getPurpose())) {
                continue;
            }
            String logical = config.getImageName() + ":" + config.getImageTag();
            String resolved = config.getResolvedName();
            String requested = imageName + ":" + imageTag;
            if (requested.equals(logical) || requested.equals(resolved)) {
                return config;
            }
            if (resolved != null && imageName.equals(imageService.referenceRepository(resolved))
                    && imageTag.equals(imageService.referenceTag(resolved))) {
                return config;
            }
        }
        return null;
    }

    private PreparedNode prepareNode(long clusterId, ClusterCreateRequest.NodeSpec spec, BigdataImage config,
                                     String role, LoginUser owner, String mode, boolean allowOverrides) {
        Image local = imageService.requireLocalImage(config);
        String reference = imageService.imageReference(config);
        String repository = imageService.referenceRepository(reference);
        String tag = imageService.referenceTag(reference);
        String nodeName = ValidationUtils.nodeName(spec.getNodeName());
        String safeName = IdUtils.sanitizeDockerName(nodeName, "node");
        String hostname = StringUtils.hasText(config.getDefaultHostname())
                ? IdUtils.sanitizeDockerName(config.getDefaultHostname(), safeName) : safeName;
        PreparedNode prepared = new PreparedNode();
        prepared.nodeName = nodeName;
        prepared.hostname = hostname;
        prepared.containerName = "bd-c" + clusterId + "-" + safeName;
        prepared.role = allowOverrides ? role
                : (StringUtils.hasText(config.getNodeRole()) ? config.getNodeRole()
                : (Constants.MODE_PRACTICE.equals(mode) ? role : "NODE"));
        prepared.repository = repository;
        prepared.tag = tag;
        prepared.imageName = repository;
        prepared.imageTag = tag;
        double defaultCpu = config.getDefaultCpu() == null ? 1.0 : config.getDefaultCpu().doubleValue();
        int defaultMemory = config.getDefaultMemoryMb() == null ? 1024 : config.getDefaultMemoryMb();
        int defaultDisk = config.getDefaultDiskGb() == null ? 10 : config.getDefaultDiskGb();
        // 教师只能选择镜像；CPU/内存/磁盘/启动命令/端口/环境变量/数据卷由管理员预设。
        prepared.cpu = ValidationUtils.cpu(allowOverrides && spec.getCpuLimit() != null
                        ? spec.getCpuLimit() : defaultCpu,
                properties.getCluster().getMinCpu(), properties.getCluster().getMaxCpu());
        prepared.memoryMb = ValidationUtils.memory(allowOverrides && spec.getMemoryLimitMb() != null
                        ? spec.getMemoryLimitMb() : defaultMemory,
                properties.getCluster().getMinMemoryMb(), properties.getCluster().getMaxMemoryMb());
        prepared.diskGb = ValidationUtils.diskGb(allowOverrides && spec.getDiskGb() != null
                        ? spec.getDiskGb() : defaultDisk, 1, 500);
        prepared.startupCommand = allowOverrides && StringUtils.hasText(spec.getStartupCommand())
                ? ValidationUtils.optionalText(spec.getStartupCommand(), "启动命令", 500)
                : config.getStartupCommand();
        if (StringUtils.hasText(prepared.startupCommand)) {
            CommandUtils.parse(prepared.startupCommand);
        }
        prepared.aliases.add(safeName);
        if (!safeName.equalsIgnoreCase(nodeName)) {
            prepared.aliases.add(nodeName);
        }
        prepared.env = normalizeEnv(allowOverrides ? spec.getEnv() : null);
        prepared.envList = new ArrayList<String>();
        for (Map.Entry<String, String> entry : prepared.env.entrySet()) {
            prepared.envList.add(entry.getKey() + "=" + entry.getValue());
        }
        prepared.ports = normalizePorts(allowOverrides ? spec.getPorts() : null);
        prepared.portJson = JsonUtils.toJson(toPortVOs(prepared.ports));
        prepared.volumes = normalizeVolumes(allowOverrides ? spec.getVolumes() : null, clusterId);
        prepared.volumeJson = JsonUtils.toJson(spec.getVolumes() == null
                ? Collections.emptyList() : spec.getVolumes());
        for (ContainerSpec.PortMapping port : prepared.ports) {
            if (port.getContainerPort() == 22 && port.getHostPort() != null) {
                prepared.sshPort = port.getHostPort();
            }
        }
        return prepared;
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
            if (value.length() > 2000) {
                throw new BusinessException("环境变量 " + key + " 的值过长");
            }
            if (value.contains("\n") || value.contains("\r")) {
                throw new BusinessException("环境变量 " + key + " 不能包含换行");
            }
            result.put(key, value);
        }
        return result;
    }

    private List<ContainerSpec.PortMapping> normalizePorts(List<ClusterCreateRequest.PortSpec> ports) {
        List<ContainerSpec.PortMapping> result = new ArrayList<ContainerSpec.PortMapping>();
        if (ports == null) {
            return result;
        }
        Set<Integer> containerPorts = new LinkedHashSet<Integer>();
        for (ClusterCreateRequest.PortSpec port : ports) {
            int containerPort = ValidationUtils.port(port.getContainerPort(), "容器端口");
            if (!containerPorts.add(containerPort)) {
                throw new BusinessException("容器端口重复: " + containerPort);
            }
            Integer hostPort = port.getHostPort();
            if (hostPort != null && hostPort > 0) {
                ValidationUtils.port(hostPort, "宿主机端口");
            } else {
                hostPort = null;
            }
            String protocol = StringUtils.hasText(port.getProtocol()) ? port.getProtocol().trim().toLowerCase() : "tcp";
            if (!"tcp".equals(protocol) && !"udp".equals(protocol)) {
                throw new BusinessException("端口协议只能为 tcp 或 udp");
            }
            ContainerSpec.PortMapping mapping = new ContainerSpec.PortMapping();
            mapping.setContainerPort(containerPort);
            mapping.setHostPort(hostPort);
            mapping.setProtocol(protocol);
            result.add(mapping);
        }
        return result;
    }

    private List<NodeVO.PortMappingVO> toPortVOs(List<ContainerSpec.PortMapping> ports) {
        List<NodeVO.PortMappingVO> result = new ArrayList<NodeVO.PortMappingVO>();
        for (ContainerSpec.PortMapping port : ports) {
            NodeVO.PortMappingVO vo = new NodeVO.PortMappingVO();
            vo.setContainerPort(port.getContainerPort());
            vo.setHostPort(port.getHostPort());
            vo.setProtocol(port.getProtocol());
            result.add(vo);
        }
        return result;
    }

    private List<ContainerSpec.VolumeMapping> normalizeVolumes(List<ClusterCreateRequest.VolumeSpec> volumes,
                                                               long clusterId) {
        List<ContainerSpec.VolumeMapping> result = new ArrayList<ContainerSpec.VolumeMapping>();
        if (volumes == null) {
            return result;
        }
        Set<String> names = new LinkedHashSet<String>();
        Set<String> paths = new LinkedHashSet<String>();
        for (ClusterCreateRequest.VolumeSpec volume : volumes) {
            String name = ValidationUtils.volumeName(volume.getVolumeName());
            String path = ValidationUtils.containerPath(volume.getContainerPath());
            if (!names.add(name)) {
                throw new BusinessException("数据卷名称重复: " + name);
            }
            if (!paths.add(path)) {
                throw new BusinessException("容器内挂载路径重复: " + path);
            }
            String actualName = properties.getCluster().getVolumePrefix() + "-c" + clusterId + "-" + name;
            result.add(new ContainerSpec.VolumeMapping(actualName, path,
                    Boolean.TRUE.equals(volume.getReadOnly())));
        }
        return result;
    }

    private List<NodeVO.PortMappingVO> parsePorts(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyList();
        }
        try {
            return JsonUtils.mapper().readValue(json, new TypeReference<List<NodeVO.PortMappingVO>>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private List<NodeVO.VolumeMappingVO> parseVolumes(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyList();
        }
        try {
            return JsonUtils.mapper().readValue(json, new TypeReference<List<NodeVO.VolumeMappingVO>>() {
            });
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, String> parseEnv(String json) {
        if (!StringUtils.hasText(json)) {
            return Collections.emptyMap();
        }
        try {
            return JsonUtils.mapper().readValue(json, new TypeReference<Map<String, String>>() {
            });
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    // ------------------------------------------------------------
    // 网络 hosts 与 SSH 互信
    // ------------------------------------------------------------

    private List<String> configureHosts(List<BigdataClusterNode> nodes) {
        List<String> warnings = new ArrayList<String>();
        StringBuilder entries = new StringBuilder();
        for (BigdataClusterNode node : nodes) {
            if (!StringUtils.hasText(node.getIpAddress())) {
                continue;
            }
            entries.append(node.getIpAddress()).append(' ').append(node.getNodeName());
            if (StringUtils.hasText(node.getHostname()) && !node.getHostname().equals(node.getNodeName())) {
                entries.append(' ').append(node.getHostname());
            }
            entries.append('\n');
        }
        if (entries.length() == 0) {
            return warnings;
        }
        for (BigdataClusterNode node : nodes) {
            if (!StringUtils.hasText(node.getContainerId())) {
                continue;
            }
            StringBuilder script = new StringBuilder();
            script.append("sed -i '/# bd-cluster-hosts/,/# bd-cluster-hosts-end/d' /etc/hosts 2>/dev/null || true; ");
            script.append("printf '%s\\n' '# bd-cluster-hosts' ");
            for (String line : entries.toString().split("\\n")) {
                if (!line.trim().isEmpty()) {
                    script.append("'").append(line).append("' ");
                }
            }
            script.append("'# bd-cluster-hosts-end' >> /etc/hosts");
            ExecResult result = dockerService.execCapture(node.getContainerId(), 15, "sh", "-c", script.toString());
            if (!result.isSuccess()) {
                warnings.add("节点 " + node.getNodeName() + " 的 /etc/hosts 写入失败，Docker DNS 别名仍可用");
                log.warn("节点 {} hosts 配置失败: {}", node.getNodeName(), result.getOutput());
            }
        }
        return warnings;
    }

    private List<String> configureSshTrust(List<BigdataClusterNode> nodes) {
        List<String> warnings = new ArrayList<String>();
        if (nodes.isEmpty()) {
            return warnings;
        }
        BigdataClusterNode master = nodes.get(0);
        for (BigdataClusterNode node : nodes) {
            if (node.getRole() != null && node.getRole().toUpperCase().contains("MASTER")) {
                master = node;
                break;
            }
        }
        if (!StringUtils.hasText(master.getContainerId())) {
            warnings.add("未找到可用的 master 节点，跳过 SSH 互信");
            return warnings;
        }
        String keyScript = "mkdir -p /root/.ssh && chmod 700 /root/.ssh && " +
                "if [ ! -f /root/.ssh/id_rsa ]; then ssh-keygen -t rsa -b 2048 -N '' -f /root/.ssh/id_rsa >/dev/null 2>&1; fi; " +
                "test -f /root/.ssh/id_rsa.pub && cat /root/.ssh/id_rsa.pub && printf '\\n---PRIVATE---\\n' && cat /root/.ssh/id_rsa";
        ExecResult keys = dockerService.execCapture(master.getContainerId(), 35, "sh", "-c", keyScript);
        if (!keys.isSuccess() || keys.getOutput() == null || !keys.getOutput().contains("---PRIVATE---")) {
            warnings.add("镜像缺少 ssh 或 ssh-keygen，未自动配置 SSH 互信");
            log.warn("SSH 密钥生成失败: {}", keys.getOutput());
            return warnings;
        }
        String[] parts = keys.getOutput().split("---PRIVATE---", 2);
        String publicKey = parts[0].trim();
        String privateKey = parts.length > 1 ? parts[1].trim() : "";
        if (!publicKey.startsWith("ssh-") || privateKey.isEmpty()) {
            warnings.add("SSH 密钥格式不正确，未自动配置 SSH 互信");
            return warnings;
        }
        String publicB64 = Base64.getEncoder().encodeToString(publicKey.getBytes(StandardCharsets.UTF_8));
        String privateB64 = Base64.getEncoder().encodeToString(privateKey.getBytes(StandardCharsets.UTF_8));
        for (BigdataClusterNode node : nodes) {
            if (!StringUtils.hasText(node.getContainerId())) {
                continue;
            }
            String script = "mkdir -p /root/.ssh && chmod 700 /root/.ssh && " +
                    "echo '" + privateB64 + "' | base64 -d > /root/.ssh/id_rsa && chmod 600 /root/.ssh/id_rsa && " +
                    "echo '" + publicB64 + "' | base64 -d > /root/.ssh/authorized_keys && chmod 600 /root/.ssh/authorized_keys && " +
                    "printf 'Host *\\n  StrictHostKeyChecking no\\n  UserKnownHostsFile /dev/null\\n  LogLevel ERROR\\n' > /root/.ssh/config && chmod 600 /root/.ssh/config";
            ExecResult result = dockerService.execCapture(node.getContainerId(), 20, "sh", "-c", script);
            if (!result.isSuccess()) {
                warnings.add("节点 " + node.getNodeName() + " 的 SSH 互信文件写入失败");
            }
        }
        int reachable = 0;
        for (BigdataClusterNode node : nodes) {
            if (node.getId().equals(master.getId())) {
                continue;
            }
            String test = "ssh -o BatchMode=yes -o ConnectTimeout=3 root@" + node.getHostname() + " hostname 2>/dev/null";
            ExecResult result = dockerService.execCapture(master.getContainerId(), 10, "sh", "-c", test);
            if (result.isSuccess() && result.getOutput() != null && !result.getOutput().trim().isEmpty()) {
                reachable++;
            } else {
                warnings.add("master 无法通过 SSH 连接节点 " + node.getNodeName() + "（请检查镜像 sshd 是否启动）");
            }
        }
        if (reachable == 0 && nodes.size() > 1) {
            warnings.add("SSH 互信已写入，但未验证到可用连接");
        }
        return warnings;
    }

    // ------------------------------------------------------------
    // 回滚与安全校验
    // ------------------------------------------------------------

    private String rollback(BigdataCluster cluster, List<BigdataClusterNode> nodes) {
        StringBuilder message = new StringBuilder();
        for (int i = nodes.size() - 1; i >= 0; i--) {
            BigdataClusterNode node = nodes.get(i);
            if (!StringUtils.hasText(node.getContainerId())) {
                continue;
            }
            try {
                InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
                String label = inspect.getConfig() == null ? null
                        : inspect.getConfig().getLabels().get(Constants.LABEL_CLUSTER_ID);
                if (!String.valueOf(cluster.getId()).equals(label)) {
                    continue;
                }
                dockerService.removeContainer(node.getContainerId(), true);
                node.setContainerId(null);
                nodeMapper.updateById(node);
            } catch (Exception e) {
                message.append("清理节点 ").append(node.getNodeName()).append(" 失败: ")
                        .append(ValidationUtils.safeErrorMessage(e.getMessage(), 120)).append("；");
            }
        }
        if (StringUtils.hasText(cluster.getNetworkId())) {
            try {
                Network network = dockerService.inspectNetwork(cluster.getNetworkId());
                String label = network.getLabels() == null ? null
                        : network.getLabels().get(Constants.LABEL_CLUSTER_ID);
                if (String.valueOf(cluster.getId()).equals(label)) {
                    dockerService.removeNetwork(cluster.getNetworkId());
                }
            } catch (Exception e) {
                message.append("清理网络失败: ").append(ValidationUtils.safeErrorMessage(e.getMessage(), 120));
            }
        }
        return message.toString();
    }

    private void requireOwnedContainer(BigdataCluster cluster, BigdataClusterNode node) {
        if (!StringUtils.hasText(node.getContainerId())) {
            throw new BusinessException("节点 " + node.getNodeName() + " 没有关联容器，无法操作");
        }
        InspectContainerResponse inspect = dockerService.inspectContainer(node.getContainerId());
        String label = inspect.getConfig() == null ? null
                : inspect.getConfig().getLabels().get(Constants.LABEL_CLUSTER_ID);
        if (!String.valueOf(cluster.getId()).equals(label)) {
            throw new BusinessException("节点容器归属校验失败，拒绝操作该容器");
        }
    }

    // ------------------------------------------------------------
    // 内部结构
    // ------------------------------------------------------------

    private static class PreparedNode {
        private String nodeName;
        private String hostname;
        private String containerName;
        private String role;
        private String repository;
        private String tag;
        private String imageName;
        private String imageTag;
        private double cpu;
        private int memoryMb;
        private int diskGb;
        private String startupCommand;
        private List<String> aliases = new ArrayList<String>();
        private Map<String, String> env = new LinkedHashMap<String, String>();
        private List<String> envList = new ArrayList<String>();
        private List<ContainerSpec.PortMapping> ports = new ArrayList<ContainerSpec.PortMapping>();
        private List<ContainerSpec.VolumeMapping> volumes = new ArrayList<ContainerSpec.VolumeMapping>();
        private String portJson;
        private String volumeJson;
        private Integer sshPort;

        private BigdataClusterNode toEntity(long clusterId) {
            BigdataClusterNode node = new BigdataClusterNode();
            node.setId(IdWorker.getId());
            node.setClusterId(clusterId);
            node.setNodeName(nodeName);
            node.setHostname(hostname);
            node.setContainerName(containerName);
            node.setImageName(imageName);
            node.setImageTag(imageTag);
            node.setRole(role);
            node.setSshPort(sshPort);
            node.setHostPorts(portJson);
            node.setEnvJson(JsonUtils.toJson(env));
            node.setVolumeJson(volumeJson);
            node.setStartupCommand(startupCommand);
            node.setCpuLimit(BigDecimal.valueOf(cpu).setScale(2, BigDecimal.ROUND_HALF_UP));
            node.setMemoryLimitMb(memoryMb);
            node.setDiskGb(diskGb);
            node.setDiskQuotaApplied(0);
            node.setStatus(Constants.STATUS_CREATING);
            return node;
        }
    }
}
