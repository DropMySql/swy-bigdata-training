package com.bigdata.training.docker;

import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.vo.ContainerStatsVO;
import com.bigdata.training.vo.DockerInfoVO;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.CreateNetworkResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.command.InspectImageResponse;
import com.github.dockerjava.api.exception.ConflictException;
import com.github.dockerjava.api.exception.DockerException;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.api.exception.NotModifiedException;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerNetwork;
import com.github.dockerjava.api.model.AuthConfig;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.HostConfig;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Info;
import com.github.dockerjava.api.model.InternetProtocol;
import com.github.dockerjava.api.model.Mount;
import com.github.dockerjava.api.model.MountType;
import com.github.dockerjava.api.model.Network;
import com.github.dockerjava.api.model.Ports;
import com.github.dockerjava.api.model.RestartPolicy;
import com.github.dockerjava.api.model.Statistics;
import com.github.dockerjava.api.model.StreamType;
import com.github.dockerjava.api.model.Version;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import com.github.dockerjava.core.command.LogContainerResultCallback;
import com.github.dockerjava.core.command.PullImageResultCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Docker 统一管理服务。Controller 不允许直接调用 Docker SDK。
 */
@Service
public class DockerService {

    private static final Logger log = LoggerFactory.getLogger(DockerService.class);

    private final DockerClientProvider provider;
    private final AppProperties properties;

    public DockerService(DockerClientProvider provider, AppProperties properties) {
        this.provider = provider;
        this.properties = properties;
    }

    private DockerClient client() {
        return provider.getClient();
    }

    // ------------------------------------------------------------
    // 服务状态与版本
    // ------------------------------------------------------------

    public boolean ping() {
        try {
            client().pingCmd().exec();
            return true;
        } catch (Exception e) {
            log.debug("Docker ping 失败: {}", e.getMessage());
            return false;
        }
    }

    public DockerInfoVO info() {
        DockerInfoVO vo = new DockerInfoVO();
        try {
            Info info = client().infoCmd().exec();
            Version version = client().versionCmd().exec();
            vo.setConnected(true);
            vo.setDockerVersion(version.getVersion());
            vo.setApiVersion(version.getApiVersion());
            vo.setServerVersion(info.getServerVersion());
            vo.setOs(info.getOperatingSystem());
            vo.setArch(info.getArchitecture());
            vo.setKernelVersion(info.getKernelVersion());
            vo.setCpus(info.getNCPU() == null ? 0 : info.getNCPU());
            vo.setMemoryTotalMb(info.getMemTotal() == null ? 0 : info.getMemTotal() / (1024 * 1024));
            vo.setImages(info.getImages() == null ? 0 : info.getImages());
            vo.setContainers(info.getContainers() == null ? 0 : info.getContainers());
            vo.setContainersRunning(info.getContainersRunning() == null ? 0 : info.getContainersRunning());
            vo.setContainersStopped(info.getContainersStopped() == null ? 0 : info.getContainersStopped());
            vo.setStorageDriver(info.getDriver());
            vo.setDockerRootDir(info.getDockerRootDir());
        } catch (Exception e) {
            vo.setConnected(false);
            vo.setError(ValidationUtils.safeErrorMessage(provider.getInitError() == null ? e.getMessage() : provider.getInitError(), 500));
        }
        return vo;
    }

    // ------------------------------------------------------------
    // 镜像
    // ------------------------------------------------------------

    public List<Image> listImages() {
        try {
            List<Image> images = client().listImagesCmd().withShowAll(false).exec();
            return images == null ? Collections.<Image>emptyList() : images;
        } catch (Exception e) {
            throw translate(e, "获取镜像列表");
        }
    }

    public Image findImage(String repository, String tag) {
        if (repository == null) {
            return null;
        }
        String wanted = repository + ":" + (tag == null || tag.isEmpty() ? "latest" : tag);
        for (Image image : listImages()) {
            String[] repoTags = image.getRepoTags();
            if (repoTags == null) {
                continue;
            }
            for (String repoTag : repoTags) {
                if (repoTag.equals(wanted)) {
                    return image;
                }
            }
        }
        return null;
    }

    public InspectImageResponse inspectImage(String imageId) {
        try {
            return client().inspectImageCmd(imageId).exec();
        } catch (Exception e) {
            throw translate(e, "查看镜像详情");
        }
    }

    public void pullImage(String repository, String tag) {
        doPullImage(repository, tag, null);
    }

    public void pullImage(String repository, String tag, String registryAddress,
                          String username, String password) {
        AuthConfig authConfig = new AuthConfig()
                .withRegistryAddress(registryAddress)
                .withUsername(username)
                .withPassword(password);
        doPullImage(repository, tag, authConfig);
    }

    private void doPullImage(String repository, String tag, AuthConfig authConfig) {
        final String effectiveTag = tag == null || tag.isEmpty() ? "latest" : tag;
        try {
            log.info("开始拉取镜像 {}:{}", repository, effectiveTag);
            com.github.dockerjava.api.command.PullImageCmd command = client().pullImageCmd(repository)
                    .withTag(effectiveTag);
            if (authConfig != null) {
                command.withAuthConfig(authConfig);
            }
            boolean completed = command
                    .exec(new PullImageResultCallback())
                    .awaitCompletion(600, TimeUnit.SECONDS);
            if (!completed) {
                throw new BusinessException("镜像拉取超时，请稍后重试");
            }
            log.info("镜像拉取完成 {}:{}", repository, effectiveTag);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("镜像拉取被中断");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw translate(e, "拉取镜像");
        }
    }

    public void removeImage(String imageId, boolean force) {
        try {
            client().removeImageCmd(imageId).withForce(force).exec();
        } catch (Exception e) {
            throw translate(e, "删除镜像");
        }
    }

    // ------------------------------------------------------------
    // 容器
    // ------------------------------------------------------------

    public List<Container> listContainers(boolean all) {
        try {
            List<Container> containers = client().listContainersCmd().withShowAll(all).exec();
            return containers == null ? Collections.<Container>emptyList() : containers;
        } catch (Exception e) {
            throw translate(e, "获取容器列表");
        }
    }

    public List<Container> listManagedContainers(boolean all) {
        try {
            List<Container> containers = client().listContainersCmd()
                    .withShowAll(all)
                    .withLabelFilter(Collections.singletonMap(Constants.LABEL_MANAGED, "true"))
                    .exec();
            return containers == null ? Collections.<Container>emptyList() : containers;
        } catch (Exception e) {
            throw translate(e, "获取平台容器列表");
        }
    }

    public InspectContainerResponse inspectContainer(String containerId) {
        try {
            return client().inspectContainerCmd(containerId).exec();
        } catch (NotFoundException e) {
            throw new BusinessException(404, "容器不存在或已被删除");
        } catch (Exception e) {
            throw translate(e, "查看容器详情");
        }
    }

    public String createContainer(ContainerSpec spec) {
        return createContainerDetailed(spec).getContainerId();
    }

    /**
     * 创建容器。若配置了磁盘容量但 Docker 存储驱动不支持 storage-opt size，
     * 自动降级为不强制配额，并通过 warning 告知上层；不会静默假装配额已生效。
     */
    public CreateContainerResult createContainerDetailed(ContainerSpec spec) {
        try {
            return doCreateContainer(spec, true);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            if (spec.getDiskGb() != null && isDiskQuotaError(e)) {
                log.warn("Docker 存储驱动不支持磁盘配额，降级创建容器 name={}, diskGb={}: {}",
                        spec.getName(), spec.getDiskGb(), e.getMessage());
                try {
                    CreateContainerResult result = doCreateContainer(spec, false);
                    result.setDiskQuotaApplied(false);
                    result.setWarning("当前 Docker 存储驱动不支持磁盘容量配额，节点 " + spec.getName()
                            + " 的 " + spec.getDiskGb() + " GB 预设仅记录，未强制生效");
                    return result;
                } catch (Exception retry) {
                    throw translate(retry, "创建容器 " + spec.getName());
                }
            }
            throw translate(e, "创建容器 " + spec.getName());
        }
    }

    private CreateContainerResult doCreateContainer(ContainerSpec spec, boolean applyDiskQuota) throws Exception {
        List<ExposedPort> exposedPorts = new ArrayList<ExposedPort>();
        Ports portBindings = new Ports();
        for (ContainerSpec.PortMapping port : spec.getPorts()) {
            InternetProtocol protocol = "udp".equalsIgnoreCase(port.getProtocol())
                    ? InternetProtocol.UDP : InternetProtocol.TCP;
            ExposedPort exposed = new ExposedPort(port.getContainerPort(), protocol);
            exposedPorts.add(exposed);
            if (port.getHostPort() != null && port.getHostPort() > 0) {
                portBindings.bind(exposed, Ports.Binding.bindPort(port.getHostPort()));
            }
        }

        List<Mount> mounts = new ArrayList<Mount>();
        for (ContainerSpec.VolumeMapping volume : spec.getVolumes()) {
            createVolume(volume.getVolumeName(), spec.getLabels());
            mounts.add(new Mount()
                    .withType(MountType.VOLUME)
                    .withSource(volume.getVolumeName())
                    .withTarget(volume.getContainerPath())
                    .withReadOnly(volume.isReadOnly()));
        }

        HostConfig hostConfig = HostConfig.newHostConfig()
                .withNetworkMode(spec.getNetworkName())
                .withMemory(spec.getMemoryMb() * 1024L * 1024L)
                .withNanoCPUs((long) (spec.getCpu() * 1_000_000_000L))
                .withPortBindings(portBindings)
                .withRestartPolicy(RestartPolicy.unlessStoppedRestart())
                .withAutoRemove(spec.isAutoRemove());

        boolean diskQuotaApplied = false;
        if (applyDiskQuota && spec.getDiskGb() != null && spec.getDiskGb() > 0) {
            Map<String, String> storageOpt = new HashMap<String, String>();
            storageOpt.put("size", spec.getDiskGb() + "G");
            hostConfig.withStorageOpt(storageOpt);
            diskQuotaApplied = true;
        }

        if (!mounts.isEmpty()) {
            hostConfig.withMounts(mounts);
        }
        if (!spec.getSecurityOpts().isEmpty()) {
            hostConfig.withSecurityOpts(spec.getSecurityOpts());
        }

        CreateContainerCmd command = client().createContainerCmd(spec.getImage())
                .withName(spec.getName())
                .withHostName(spec.getHostname())
                .withEnv(spec.getEnv())
                .withLabels(spec.getLabels())
                .withHostConfig(hostConfig)
                .withTty(spec.isTty())
                .withStdinOpen(spec.isStdinOpen())
                .withAttachStdin(spec.isStdinOpen());

        if (!exposedPorts.isEmpty()) {
            command.withExposedPorts(exposedPorts.toArray(new ExposedPort[0]));
        }
        if (spec.getStartupCommand() != null && !spec.getStartupCommand().trim().isEmpty()) {
            List<String> args = CommandUtils.parse(spec.getStartupCommand());
            if (!args.isEmpty()) {
                command.withCmd(args);
            }
        }
        if (!spec.getAliases().isEmpty()) {
            command.withAliases(spec.getAliases());
        }

        CreateContainerResponse response = command.exec();
        log.info("容器已创建 name={}, id={}, image={}, diskQuota={}", spec.getName(), response.getId(),
                spec.getImage(), diskQuotaApplied);
        return new CreateContainerResult(response.getId(), diskQuotaApplied, null);
    }

    private boolean isDiskQuotaError(Exception e) {
        String message = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
        return message.contains("storage option")
                || message.contains("storage-opt")
                || message.contains("not supported")
                || message.contains("not support")
                || message.contains("size quota");
    }

    public void startContainer(String containerId) {
        try {
            client().startContainerCmd(containerId).exec();
        } catch (Exception e) {
            throw translate(e, "启动容器");
        }
    }

    public void stopContainer(String containerId) {
        try {
            client().stopContainerCmd(containerId).withTimeout(15).exec();
        } catch (NotFoundException e) {
            log.warn("停止容器时容器已不存在: {}", containerId);
        } catch (NotModifiedException e) {
            log.info("容器已经处于停止状态: {}", containerId);
        } catch (DockerException e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (message.contains("not running") || message.contains("already stopped")) {
                log.info("容器已经处于停止状态: {}", containerId);
                return;
            }
            throw translate(e, "停止容器");
        } catch (Exception e) {
            throw translate(e, "停止容器");
        }
    }

    public void restartContainer(String containerId) {
        try {
            client().restartContainerCmd(containerId).withTimeout(15).exec();
        } catch (Exception e) {
            throw translate(e, "重启容器");
        }
    }

    public void removeContainer(String containerId, boolean force) {
        try {
            client().removeContainerCmd(containerId)
                    .withForce(force)
                    .withRemoveVolumes(false)
                    .exec();
        } catch (NotFoundException e) {
            log.warn("删除容器时容器已不存在: {}", containerId);
        } catch (Exception e) {
            throw translate(e, "删除容器");
        }
    }

    public String containerLogs(String containerId, int tail) {
        final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        try {
            LogContainerResultCallback callback = new LogContainerResultCallback() {
                @Override
                public void onNext(Frame frame) {
                    if (frame.getStreamType() == StreamType.STDERR) {
                        stderr.write(frame.getPayload(), 0, frame.getPayload().length);
                    } else {
                        stdout.write(frame.getPayload(), 0, frame.getPayload().length);
                    }
                }
            };
            client().logContainerCmd(containerId)
                    .withStdOut(true)
                    .withStdErr(true)
                    .withTail(Math.max(1, Math.min(tail, 5000)))
                    .withTimestamps(false)
                    .exec(callback);
            callback.awaitCompletion(20, TimeUnit.SECONDS);
            String err = stderr.toString(StandardCharsets.UTF_8.name());
            String out = stdout.toString(StandardCharsets.UTF_8.name());
            return err.isEmpty() ? out : (out + (out.isEmpty() ? "" : "\n") + err);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("读取容器日志被中断");
        } catch (Exception e) {
            throw translate(e, "读取容器日志");
        }
    }

    public ContainerStatsVO stats(String containerId) {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Statistics> reference = new AtomicReference<Statistics>();
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        try {
            client().statsCmd(containerId).withNoStream(true).exec(new ResultCallback.Adapter<Statistics>() {
                @Override
                public void onNext(Statistics statistics) {
                    reference.set(statistics);
                }

                @Override
                public void onError(Throwable throwable) {
                    error.set(throwable);
                    latch.countDown();
                }

                @Override
                public void onComplete() {
                    latch.countDown();
                }
            });
            latch.await(15, TimeUnit.SECONDS);
            if (error.get() != null) {
                throw new BusinessException("读取容器资源使用失败: " + error.get().getMessage());
            }
            Statistics statistics = reference.get();
            if (statistics == null) {
                throw new BusinessException("未能读取容器资源使用数据");
            }
            ContainerStatsVO vo = new ContainerStatsVO();
            vo.setContainerId(containerId);
            vo.setName(containerName(containerId));
            vo.setCpuPercent(calculateCpu(statistics));
            long usage = statistics.getMemoryStats() == null || statistics.getMemoryStats().getUsage() == null
                    ? 0 : statistics.getMemoryStats().getUsage();
            long limit = statistics.getMemoryStats() == null || statistics.getMemoryStats().getLimit() == null
                    ? 0 : statistics.getMemoryStats().getLimit();
            vo.setMemoryUsage(usage);
            vo.setMemoryLimit(limit);
            vo.setMemoryPercent(limit > 0 ? round(usage * 100.0 / limit) : 0);
            vo.setPids(statistics.getPidsStats() == null || statistics.getPidsStats().getCurrent() == null
                    ? 0 : statistics.getPidsStats().getCurrent());
            vo.setReadAt(java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
            return vo;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("读取容器资源使用被中断");
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw translate(e, "读取容器资源使用");
        }
    }

    private String containerName(String containerId) {
        try {
            InspectContainerResponse inspect = client().inspectContainerCmd(containerId).exec();
            return inspect.getName() == null ? containerId : inspect.getName().replaceFirst("^/", "");
        } catch (Exception e) {
            return containerId;
        }
    }

    private double calculateCpu(Statistics statistics) {
        if (statistics.getCpuStats() == null || statistics.getPreCpuStats() == null
                || statistics.getCpuStats().getCpuUsage() == null
                || statistics.getPreCpuStats().getCpuUsage() == null) {
            return 0;
        }
        Long total = statistics.getCpuStats().getCpuUsage().getTotalUsage();
        Long preTotal = statistics.getPreCpuStats().getCpuUsage().getTotalUsage();
        Long system = statistics.getCpuStats().getSystemCpuUsage();
        Long preSystem = statistics.getPreCpuStats().getSystemCpuUsage();
        if (total == null || preTotal == null || system == null || preSystem == null) {
            return 0;
        }
        long cpuDelta = total - preTotal;
        long systemDelta = system - preSystem;
        Long online = statistics.getCpuStats().getOnlineCpus();
        long cpus = online == null ? 1 : online;
        if (systemDelta <= 0 || cpuDelta < 0) {
            return 0;
        }
        return round((cpuDelta * 1.0 / systemDelta) * cpus * 100.0);
    }

    private double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    // ------------------------------------------------------------
    // 网络与数据卷
    // ------------------------------------------------------------

    public String ensureNetwork(String name, Map<String, String> labels) {
        try {
            Network network = client().inspectNetworkCmd().withNetworkId(name).exec();
            return network.getId();
        } catch (NotFoundException e) {
            try {
                CreateNetworkResponse response = client().createNetworkCmd()
                        .withName(name)
                        .withDriver("bridge")
                        .withCheckDuplicate(true)
                        .withLabels(labels)
                        .exec();
                log.info("Docker 网络已创建 name={}, id={}", name, response.getId());
                return response.getId();
            } catch (Exception ex) {
                throw translate(ex, "创建 Docker 网络 " + name);
            }
        } catch (Exception e) {
            throw translate(e, "检查 Docker 网络");
        }
    }

    public Network inspectNetwork(String idOrName) {
        try {
            return client().inspectNetworkCmd().withNetworkId(idOrName).exec();
        } catch (Exception e) {
            throw translate(e, "查看 Docker 网络");
        }
    }

    public void removeNetwork(String idOrName) {
        try {
            client().removeNetworkCmd(idOrName).exec();
        } catch (NotFoundException e) {
            log.warn("删除网络时网络已不存在: {}", idOrName);
        } catch (Exception e) {
            throw translate(e, "删除 Docker 网络");
        }
    }

    public void connectNetwork(String networkId, String containerId, List<String> aliases) {
        try {
            ContainerNetwork network = new ContainerNetwork();
            if (aliases != null && !aliases.isEmpty()) {
                network.withAliases(aliases);
            }
            client().connectToNetworkCmd()
                    .withNetworkId(networkId)
                    .withContainerId(containerId)
                    .withContainerNetwork(network)
                    .exec();
        } catch (Exception e) {
            String message = e.getMessage() == null ? "" : e.getMessage();
            if (message.contains("already exists") || message.contains("already connected")) {
                return;
            }
            throw translate(e, "连接 Docker 网络");
        }
    }

    public void disconnectNetwork(String networkId, String containerId) {
        try {
            client().disconnectFromNetworkCmd()
                    .withNetworkId(networkId)
                    .withContainerId(containerId)
                    .withForce(true)
                    .exec();
        } catch (NotFoundException e) {
            log.warn("断开网络时资源不存在: network={}, container={}", networkId, containerId);
        } catch (Exception e) {
            throw translate(e, "断开 Docker 网络");
        }
    }

    public void createVolume(String name, Map<String, String> labels) {
        if (name == null || name.trim().isEmpty()) {
            throw new BusinessException("数据卷名称不能为空");
        }
        try {
            client().createVolumeCmd().withName(name).withLabels(labels).exec();
        } catch (Exception e) {
            throw translate(e, "创建数据卷 " + name);
        }
    }

    public String containerIp(String containerId, String networkName) {
        InspectContainerResponse inspect = inspectContainer(containerId);
        if (inspect.getNetworkSettings() == null || inspect.getNetworkSettings().getNetworks() == null) {
            return null;
        }
        Map<String, ContainerNetwork> networks = inspect.getNetworkSettings().getNetworks();
        if (networkName != null && networks.containsKey(networkName)) {
            return networks.get(networkName).getIpAddress();
        }
        for (ContainerNetwork network : networks.values()) {
            if (network.getIpAddress() != null && !network.getIpAddress().isEmpty()) {
                return network.getIpAddress();
            }
        }
        return null;
    }

    // ------------------------------------------------------------
    // Exec 与文件
    // ------------------------------------------------------------

    public ExecResult execCapture(String containerId, long timeoutSeconds, String... command) {
        final ByteArrayOutputStream stdout = new ByteArrayOutputStream();
        final ByteArrayOutputStream stderr = new ByteArrayOutputStream();
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Throwable> error = new AtomicReference<Throwable>();
        try {
            ExecCreateCmdResponse exec = client().execCreateCmd(containerId)
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .withTty(false)
                    .withCmd(command)
                    .exec();
            ExecStartResultCallback callback = new ExecStartResultCallback(stdout, stderr) {
                @Override
                public void onComplete() {
                    latch.countDown();
                    super.onComplete();
                }

                @Override
                public void onError(Throwable throwable) {
                    error.set(throwable);
                    latch.countDown();
                    super.onError(throwable);
                }
            };
            client().execStartCmd(exec.getId()).exec(callback);
            boolean finished = latch.await(timeoutSeconds, TimeUnit.SECONDS);
            StringBuilder output = new StringBuilder();
            output.append(stdout.toString(StandardCharsets.UTF_8.name()));
            output.append(stderr.toString(StandardCharsets.UTF_8.name()));
            if (!finished) {
                output.append("\n[执行超时]");
                return new ExecResult(-1, output.toString());
            }
            if (error.get() != null) {
                output.append("\n").append(error.get().getMessage());
                return new ExecResult(-1, output.toString());
            }
            Integer exitCode = client().inspectExecCmd(exec.getId()).exec().getExitCode();
            return new ExecResult(exitCode == null ? -1 : exitCode, output.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new ExecResult(-1, "执行被中断");
        } catch (Exception e) {
            log.warn("容器 exec 失败 container={}, command={}: {}", containerId, String.join(" ", command), e.getMessage());
            return new ExecResult(-1, e.getMessage() == null ? "exec 执行失败" : e.getMessage());
        }
    }

    public String createExec(String containerId, boolean tty, List<String> command) {
        try {
            ExecCreateCmdResponse response = client().execCreateCmd(containerId)
                    .withAttachStdin(true)
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .withTty(tty)
                    .withEnv(Collections.singletonList("TERM=xterm-256color"))
                    .withCmd(command.toArray(new String[0]))
                    .exec();
            return response.getId();
        } catch (Exception e) {
            throw translate(e, "创建终端会话");
        }
    }

    public void startExec(String execId, InputStream stdin, ExecStartResultCallback callback) {
        try {
            client().execStartCmd(execId)
                    .withTty(true)
                    .withStdIn(stdin)
                    .exec(callback);
        } catch (Exception e) {
            throw translate(e, "启动终端会话");
        }
    }

    public void resizeExec(String execId, int columns, int rows) {
        try {
            client().resizeExecCmd(execId)
                    .withSize(Math.max(1, columns), Math.max(1, rows))
                    .exec();
        } catch (Exception e) {
            log.debug("调整终端大小失败: {}", e.getMessage());
        }
    }

    public String detectShell(String containerId) {
        ExecResult result = execCapture(containerId, 10,
                "sh", "-c", "if command -v bash >/dev/null 2>&1; then echo bash; " +
                        "elif command -v sh >/dev/null 2>&1; then echo sh; else echo none; fi");
        String output = result.getOutput() == null ? "" : result.getOutput().trim();
        if (output.contains("bash")) {
            return "/bin/bash";
        }
        if (output.contains("sh")) {
            return "/bin/sh";
        }
        throw new BusinessException("容器内未找到可用的 shell（bash/sh），无法打开终端");
    }

    public void copyTarToContainer(String containerId, String remoteDir, byte[] tar) {
        try {
            client().copyArchiveToContainerCmd(containerId)
                    .withRemotePath(remoteDir)
                    .withTarInputStream(new ByteArrayInputStream(tar))
                    .exec();
        } catch (Exception e) {
            throw translate(e, "写入 Nginx 配置");
        }
    }

    public ExecResult removeContainerFile(String containerId, String path) {
        return execCapture(containerId, 10, "rm", "-f", path);
    }

    public ExecResult execInContainer(String containerId, String script) {
        return execCapture(containerId, 30, "sh", "-c", script);
    }

    // ------------------------------------------------------------
    // 异常转换
    // ------------------------------------------------------------

    private BusinessException translate(Exception e, String action) {
        if (e instanceof BusinessException) {
            return (BusinessException) e;
        }
        if (e instanceof NotFoundException) {
            return new BusinessException(404, action + "失败：资源不存在");
        }
        if (e instanceof ConflictException) {
            return new BusinessException(409, action + "失败：" + safe(e.getMessage()));
        }
        if (e instanceof DockerException) {
            return new BusinessException(500, action + "失败：" + safe(e.getMessage()));
        }
        return new BusinessException(500, action + "失败：" + safe(e.getMessage()));
    }

    private String safe(String message) {
        String text = ValidationUtils.safeErrorMessage(message, 500);
        return text == null ? "Docker 操作异常" : text;
    }
}
