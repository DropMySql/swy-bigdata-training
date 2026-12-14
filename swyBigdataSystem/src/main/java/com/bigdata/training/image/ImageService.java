package com.bigdata.training.image;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bigdata.training.common.AppProperties;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.Constants;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.docker.DockerService;
import com.bigdata.training.dto.ImageConfigRequest;
import com.bigdata.training.dto.ImagePullRequest;
import com.bigdata.training.entity.BigdataClusterNode;
import com.bigdata.training.entity.BigdataImage;
import com.bigdata.training.entity.BigdataService;
import com.bigdata.training.mapper.BigdataClusterNodeMapper;
import com.bigdata.training.mapper.BigdataImageMapper;
import com.bigdata.training.mapper.BigdataServiceMapper;
import com.bigdata.training.vo.ImageDetailVO;
import com.bigdata.training.vo.ImageVO;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.command.InspectImageResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerConfig;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.Image;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ImageService {

    private static final Logger log = LoggerFactory.getLogger(ImageService.class);

    private final BigdataImageMapper imageMapper;
    private final BigdataClusterNodeMapper nodeMapper;
    private final BigdataServiceMapper serviceMapper;
    private final DockerService dockerService;
    private final AppProperties properties;

    public ImageService(BigdataImageMapper imageMapper, BigdataClusterNodeMapper nodeMapper,
                        BigdataServiceMapper serviceMapper, DockerService dockerService,
                        AppProperties properties) {
        this.imageMapper = imageMapper;
        this.nodeMapper = nodeMapper;
        this.serviceMapper = serviceMapper;
        this.dockerService = dockerService;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void detectOnStartup() {
        try {
            detect();
        } catch (Exception e) {
            log.warn("启动时识别本地镜像失败: {}", e.getMessage());
        }
    }

    public List<BigdataImage> configs() {
        return imageMapper.selectList(new LambdaQueryWrapper<BigdataImage>()
                .orderByAsc(BigdataImage::getPreset)
                .orderByAsc(BigdataImage::getId));
    }

    /**
     * 自动识别七个预置镜像，并同步本地实际镜像引用、大小和存在状态。
     */
    @Transactional
    public List<ImageVO> detect() {
        List<BigdataImage> configs = configs();
        List<Image> localImages;
        try {
            localImages = dockerService.listImages();
        } catch (Exception e) {
            log.warn("Docker 不可用，跳过镜像识别: {}", e.getMessage());
            return toVOList(configs, Collections.<Image>emptyList());
        }
        for (BigdataImage config : configs) {
            Image matched = matchConfiguredImage(config, localImages);
            LocalDateTime now = LocalDateTime.now();
            if (matched != null) {
                String reference = referenceForConfig(matched, config);
                boolean changed = !reference.equals(config.getResolvedName())
                        || !matched.getId().equals(config.getImageId())
                        || config.getExistsStatus() == null || config.getExistsStatus() != 1
                        || config.getSize() == null || !config.getSize().equals(matched.getSize());
                config.setResolvedName(reference);
                config.setImageId(matched.getId());
                config.setSize(matched.getSize() == null ? 0L : matched.getSize());
                config.setExistsStatus(1);
                config.setLastCheckTime(now);
                config.setImageCreatedAt(toDateTime(matched.getCreated()));
                if (changed) {
                    imageMapper.updateById(config);
                }
            } else {
                config.setExistsStatus(0);
                config.setResolvedName(null);
                config.setImageId(null);
                config.setLastCheckTime(now);
                imageMapper.updateById(config);
            }
        }
        return toVOList(configs, localImages);
    }

    public List<ImageVO> list(String keyword, String purpose) {
        List<ImageVO> all = detect();
        List<ImageVO> result = new ArrayList<ImageVO>();
        for (ImageVO vo : all) {
            if (StringUtils.hasText(purpose) && purpose.equalsIgnoreCase(vo.getPurpose())) {
                if (!StringUtils.hasText(keyword) || contains(vo, keyword)) {
                    result.add(vo);
                }
                continue;
            }
            if (!StringUtils.hasText(purpose) && (!StringUtils.hasText(keyword) || contains(vo, keyword))) {
                result.add(vo);
            }
        }
        return result;
    }

    public List<ImageVO> presetImages(String purpose) {
        List<ImageVO> all = detect();
        List<ImageVO> result = new ArrayList<ImageVO>();
        for (ImageVO vo : all) {
            if (vo.getPreset() != null && vo.getPreset() == 1
                    && (purpose == null || purpose.equals(vo.getPurpose()))) {
                result.add(vo);
            }
        }
        return result;
    }

    public ImageDetailVO detail(Long id) {
        BigdataImage config = requireConfig(id);
        ImageDetailVO vo = new ImageDetailVO();
        copy(config, vo);
        List<String> usedNames = usedContainers(config);
        vo.setUsedByContainers(usedNames);
        if (config.getResolvedName() == null) {
            vo.setInspectSummary("镜像不存在，请先拉取或在镜像配置中绑定本地实际镜像");
            return vo;
        }
        try {
            Image image = dockerService.findImage(referenceRepository(config.getResolvedName()),
                    referenceTag(config.getResolvedName()));
            if (image == null) {
                vo.setInspectSummary("本地镜像不存在");
                return vo;
            }
            InspectImageResponse inspect = dockerService.inspectImage(image.getId());
            ContainerConfig cfg = inspect.getConfig();
            if (cfg != null) {
                vo.setCmd(join(cfg.getCmd()));
                vo.setEntrypoint(join(cfg.getEntrypoint()));
                vo.setEnv(cfg.getEnv() == null ? Collections.<String>emptyList() : java.util.Arrays.asList(cfg.getEnv()));
                vo.setLabels(cfg.getLabels());
                List<String> ports = new ArrayList<String>();
                if (cfg.getExposedPorts() != null) {
                    for (ExposedPort exposedPort : cfg.getExposedPorts()) {
                        ports.add(exposedPort.getPort() + "/" + exposedPort.getProtocol());
                    }
                }
                vo.setExposedPorts(ports);
            }
            vo.setInspectSummary("架构=" + nullToEmpty(inspect.getArch()) + ", 系统=" + nullToEmpty(inspect.getOs())
                    + ", 层大小=" + formatSize(inspect.getSize()));
        } catch (Exception e) {
            vo.setInspectSummary("读取镜像详情失败: " + e.getMessage());
        }
        return vo;
    }

    @Transactional
    public ImageVO register(ImageConfigRequest request) {
        String imageName = ValidationUtils.imagePart(request.getImageName(), "镜像名称");
        String imageTag = StringUtils.hasText(request.getImageTag()) ? request.getImageTag().trim() : "latest";
        Long duplicate = imageMapper.selectCount(new LambdaQueryWrapper<BigdataImage>()
                .eq(BigdataImage::getImageName, imageName)
                .eq(BigdataImage::getImageTag, imageTag));
        if (duplicate != null && duplicate > 0) {
            throw BusinessException.conflict("该镜像已存在配置，请直接编辑");
        }
        Image local = dockerService.findImage(imageName, imageTag);
        if (local == null) {
            throw BusinessException.notFound("本地没有找到镜像 " + imageName + ":" + imageTag
                    + "，请先拉取或从 Harbor 拉取");
        }
        String purpose = StringUtils.hasText(request.getPurpose())
                ? request.getPurpose().trim().toUpperCase() : Constants.PURPOSE_BIGDATA;
        if (!Constants.PURPOSE_BIGDATA.equals(purpose) && !Constants.PURPOSE_PRACTICE.equals(purpose)
                && !Constants.PURPOSE_QUESTION.equals(purpose)) {
            throw new BusinessException("镜像用途只能为 BIGDATA、PRACTICE 或 QUESTION");
        }
        BigdataImage config = new BigdataImage();
        config.setImageName(imageName);
        config.setImageTag(imageTag);
        config.setResolvedName(imageName + ":" + imageTag);
        config.setImageId(local.getId());
        config.setDisplayName(ValidationUtils.optionalText(request.getDisplayName(), "镜像别名", 100));
        config.setPurpose(purpose);
        config.setClusterMode(Constants.PURPOSE_BIGDATA.equals(purpose) ? Constants.MODE_PREINSTALLED
                : (Constants.PURPOSE_PRACTICE.equals(purpose) ? Constants.MODE_PRACTICE : "QUESTION"));
        config.setNodeRole(ValidationUtils.optionalText(request.getNodeRole(), "节点角色", 32));
        config.setDescription(ValidationUtils.optionalText(request.getDescription(), "描述", 500));
        config.setStartupCommand(ValidationUtils.optionalText(request.getStartupCommand(), "启动命令", 500));
        config.setDefaultHostname(ValidationUtils.optionalText(request.getDefaultHostname(), "默认主机名", 63));
        config.setServiceInternalPort(request.getServiceInternalPort());
        config.setServiceHealthPath(ValidationUtils.optionalText(request.getServiceHealthPath(), "健康检查路径", 255));
        config.setPreset(1);
        config.setExistsStatus(1);
        config.setSize(local.getSize());
        config.setImageCreatedAt(toDateTime(local.getCreated()));
        config.setLastCheckTime(LocalDateTime.now());
        imageMapper.insert(config);
        detect();
        return findVO(config.getId());
    }

    @Transactional
    public ImageVO update(Long id, ImageConfigRequest request) {
        BigdataImage config = requireConfig(id);
        boolean referenceChanged = false;
        if (StringUtils.hasText(request.getImageName())) {
            String name = ValidationUtils.imagePart(request.getImageName().trim(), "镜像名称");
            if (!name.equals(config.getImageName())) {
                referenceChanged = true;
            }
            config.setImageName(name);
        }
        if (StringUtils.hasText(request.getImageTag())) {
            String tag = request.getImageTag().trim();
            if (!tag.equals(config.getImageTag())) {
                referenceChanged = true;
            }
            config.setImageTag(tag);
        }
        if (request.getDisplayName() != null) {
            config.setDisplayName(ValidationUtils.optionalText(request.getDisplayName(), "显示名称", 100));
        }
        if (StringUtils.hasText(request.getPurpose())) {
            String purpose = request.getPurpose().trim().toUpperCase();
            if (!Constants.PURPOSE_BIGDATA.equals(purpose) && !Constants.PURPOSE_PRACTICE.equals(purpose)
                    && !Constants.PURPOSE_QUESTION.equals(purpose)) {
                throw new BusinessException("镜像用途只能为 BIGDATA、PRACTICE 或 QUESTION");
            }
            config.setPurpose(purpose);
            config.setClusterMode(Constants.PURPOSE_BIGDATA.equals(purpose) ? Constants.MODE_PREINSTALLED
                    : (Constants.PURPOSE_PRACTICE.equals(purpose) ? Constants.MODE_PRACTICE : "QUESTION"));
        }
        if (request.getNodeRole() != null) {
            config.setNodeRole(ValidationUtils.optionalText(request.getNodeRole(), "节点角色", 32));
        }
        if (request.getDescription() != null) {
            config.setDescription(ValidationUtils.optionalText(request.getDescription(), "描述", 500));
        }
        if (request.getStartupCommand() != null) {
            config.setStartupCommand(ValidationUtils.optionalText(request.getStartupCommand(), "启动命令", 500));
        }
        if (request.getDefaultHostname() != null) {
            config.setDefaultHostname(ValidationUtils.optionalText(request.getDefaultHostname(), "默认主机名", 63));
        }
        if (request.getServiceInternalPort() != null) {
            config.setServiceInternalPort(request.getServiceInternalPort());
        }
        if (request.getServiceHealthPath() != null) {
            config.setServiceHealthPath(ValidationUtils.optionalText(
                    request.getServiceHealthPath(), "健康检查路径", 255));
        }
        if (referenceChanged) {
            config.setResolvedName(null);
            config.setImageId(null);
            config.setExistsStatus(0);
        }
        imageMapper.updateById(config);
        detect();
        return findVO(id);
    }

    public void pull(ImagePullRequest request) {
        String name = ValidationUtils.imagePart(request.getImageName(), "镜像名称");
        String tag = StringUtils.hasText(request.getImageTag()) ? request.getImageTag().trim() : "latest";
        dockerService.pullImage(name, tag);
        detect();
    }

    @Transactional
    public void delete(Long id, boolean force) {
        BigdataImage config = requireConfig(id);
        String reference = config.getResolvedName();
        if (!StringUtils.hasText(reference)) {
            reference = config.getImageName() + ":" + config.getImageTag();
        }
        Image image = dockerService.findImage(referenceRepository(reference), referenceTag(reference));
        if (image == null) {
            throw BusinessException.notFound("本地镜像不存在: " + reference);
        }
        checkImageInUse(config, image);
        dockerService.removeImage(image.getId(), force);
        config.setExistsStatus(0);
        config.setImageId(null);
        config.setResolvedName(null);
        config.setLastCheckTime(LocalDateTime.now());
        imageMapper.updateById(config);
    }

    @Transactional
    public void deleteLocal(String imageId, boolean force) {
        if (!StringUtils.hasText(imageId)) {
            throw new BusinessException("镜像 ID 不能为空");
        }
        List<Image> images = dockerService.listImages();
        Image target = null;
        for (Image image : images) {
            if (imageId.equals(image.getId())) {
                target = image;
                break;
            }
        }
        if (target == null) {
            throw BusinessException.notFound("本地镜像不存在");
        }
        for (Container container : dockerService.listContainers(true)) {
            if (imageId.equals(container.getImageId())) {
                throw BusinessException.conflict("镜像仍被容器使用，不能删除");
            }
        }
        dockerService.removeImage(imageId, force);
        for (BigdataImage config : configs()) {
            if (imageId.equals(config.getImageId())) {
                config.setExistsStatus(0);
                config.setImageId(null);
                config.setResolvedName(null);
                config.setLastCheckTime(LocalDateTime.now());
                imageMapper.updateById(config);
            }
        }
    }

    public Image requireLocalImage(BigdataImage config) {
        String reference = config.getResolvedName();
        if (!StringUtils.hasText(reference)) {
            reference = config.getImageName() + ":" + config.getImageTag();
        }
        Image image = dockerService.findImage(referenceRepository(reference), referenceTag(reference));
        if (image == null) {
            throw BusinessException.conflict("镜像不存在: " + reference + "，请先在镜像管理中拉取或绑定");
        }
        return image;
    }

    public String aliasOf(String repository, String tag) {
        if (!StringUtils.hasText(repository)) {
            return repository;
        }
        String reference = repository + ":" + (StringUtils.hasText(tag) ? tag : "latest");
        List<BigdataImage> configs = imageMapper.selectList(new LambdaQueryWrapper<BigdataImage>());
        for (BigdataImage config : configs) {
            String resolved = config.getResolvedName();
            String logical = config.getImageName() + ":" + config.getImageTag();
            if (reference.equals(resolved) || reference.equals(logical)
                    || repository.equals(config.getImageName())) {
                return StringUtils.hasText(config.getDisplayName()) ? config.getDisplayName() : repository;
            }
        }
        return repository;
    }

    public BigdataImage requireConfig(Long id) {
        BigdataImage config = imageMapper.selectById(id);
        if (config == null) {
            throw BusinessException.notFound("镜像配置不存在");
        }
        return config;
    }

    public BigdataImage findConfigByPurposeAndName(String purpose, String name, String tag) {
        List<BigdataImage> configs = imageMapper.selectList(new LambdaQueryWrapper<BigdataImage>()
                .eq(BigdataImage::getPurpose, purpose));
        for (BigdataImage config : configs) {
            if (config.getImageName().equals(name)
                    && (tag == null || tag.equals(config.getImageTag()))) {
                return config;
            }
        }
        return null;
    }

    public String imageReference(BigdataImage config) {
        return config.getResolvedName() != null ? config.getResolvedName()
                : config.getImageName() + ":" + config.getImageTag();
    }

    public String repository(BigdataImage config) {
        return referenceRepository(imageReference(config));
    }

    public String tag(BigdataImage config) {
        return referenceTag(imageReference(config));
    }

    public String startupCommand(BigdataImage config) {
        return config.getStartupCommand();
    }

    // ------------------------------------------------------------
    // 内部工具
    // ------------------------------------------------------------

    private void checkImageInUse(BigdataImage config, Image image) {
        List<String> uses = new ArrayList<String>();
        for (Container container : dockerService.listContainers(true)) {
            if (image.getId().equals(container.getImageId())) {
                String name = container.getNames() != null && container.getNames().length > 0
                        ? container.getNames()[0].replaceFirst("^/", "") : container.getId();
                uses.add("容器 " + name);
            }
        }
        LambdaQueryWrapper<BigdataClusterNode> nodeWrapper = new LambdaQueryWrapper<BigdataClusterNode>()
                .and(w -> {
                    w.eq(BigdataClusterNode::getImageName, config.getImageName());
                    if (config.getResolvedName() != null) {
                        w.or().eq(BigdataClusterNode::getImageName, referenceRepository(config.getResolvedName()));
                    }
                });
        if (StringUtils.hasText(config.getImageTag())) {
            nodeWrapper.eq(BigdataClusterNode::getImageTag, config.getImageTag());
        }
        Long nodes = nodeMapper.selectCount(nodeWrapper);
        if (nodes != null && nodes > 0) {
            uses.add(nodes + " 个集群节点记录");
        }
        LambdaQueryWrapper<BigdataService> serviceWrapper = new LambdaQueryWrapper<BigdataService>()
                .eq(BigdataService::getImageName, config.getImageName());
        if (StringUtils.hasText(config.getImageTag())) {
            serviceWrapper.eq(BigdataService::getImageTag, config.getImageTag());
        }
        Long services = serviceMapper.selectCount(serviceWrapper);
        if (services != null && services > 0) {
            uses.add(services + " 个可视化服务记录");
        }
        if (!uses.isEmpty()) {
            throw BusinessException.conflict("镜像正在使用中，不能删除：" + String.join("、", uses));
        }
    }

    private List<String> usedContainers(BigdataImage config) {
        List<String> result = new ArrayList<String>();
        try {
            String reference = imageReference(config);
            for (Container container : dockerService.listContainers(true)) {
                boolean match = config.getImageId() != null && config.getImageId().equals(container.getImageId());
                if (!match && container.getImage() != null) {
                    match = container.getImage().equals(reference);
                }
                if (match) {
                    String name = container.getNames() != null && container.getNames().length > 0
                            ? container.getNames()[0].replaceFirst("^/", "") : container.getId();
                    result.add(name);
                }
            }
        } catch (Exception ignored) {
            // Docker 不可用时返回空列表
        }
        return result;
    }

    private List<ImageVO> toVOList(List<BigdataImage> configs, List<Image> localImages) {
        Map<String, BigdataImage> byReference = new LinkedHashMap<String, BigdataImage>();
        for (BigdataImage config : configs) {
            byReference.put(imageReference(config), config);
        }
        List<ImageVO> result = new ArrayList<ImageVO>();
        Set<String> emitted = new HashSet<String>();
        for (BigdataImage config : configs) {
            ImageVO vo = new ImageVO();
            copy(config, vo);
            vo.setUsedByContainers(usedContainers(config));
            result.add(vo);
            emitted.add(imageReference(config));
        }
        for (Image image : localImages) {
            String reference = primaryReference(image);
            if (reference == null || emitted.contains(reference)) {
                continue;
            }
            BigdataImage linked = byReference.get(reference);
            if (linked != null) {
                continue;
            }
            ImageVO vo = new ImageVO();
            vo.setImageId(image.getId());
            vo.setRepository(referenceRepository(reference));
            vo.setTag(referenceTag(reference));
            vo.setReference(reference);
            vo.setResolvedName(reference);
            vo.setSize(image.getSize());
            vo.setSizeText(formatSize(image.getSize()));
            vo.setImageCreatedAt(toDateTime(image.getCreated()));
            vo.setExistsStatus(1);
            vo.setConfigured(false);
            vo.setPreset(0);
            vo.setDisplayName(reference);
            List<String> used = new ArrayList<String>();
            result.add(vo);
        }
        result.sort(Comparator
                .comparing((ImageVO v) -> v.getPreset() == null ? 1 : -v.getPreset())
                .thenComparing(v -> v.getReference() == null ? "" : v.getReference()));
        return result;
    }

    private ImageVO findVO(Long id) {
        for (ImageVO vo : detect()) {
            if (id.equals(vo.getId())) {
                return vo;
            }
        }
        throw BusinessException.notFound("镜像配置不存在");
    }

    private void copy(BigdataImage config, ImageVO vo) {
        vo.setId(config.getId());
        vo.setImageId(config.getImageId());
        vo.setRepository(config.getImageName());
        vo.setTag(config.getImageTag());
        vo.setResolvedName(config.getResolvedName());
        vo.setReference(config.getResolvedName() != null ? config.getResolvedName()
                : config.getImageName() + ":" + config.getImageTag());
        vo.setDisplayName(config.getDisplayName());
        vo.setPurpose(config.getPurpose());
        vo.setNodeRole(config.getNodeRole());
        vo.setClusterMode(config.getClusterMode());
        vo.setPreset(config.getPreset());
        vo.setDescription(config.getDescription());
        vo.setStartupCommand(config.getStartupCommand());
        vo.setDefaultHostname(config.getDefaultHostname());
        vo.setServiceInternalPort(config.getServiceInternalPort());
        vo.setServiceHealthPath(config.getServiceHealthPath());
        vo.setDefaultCpu(config.getDefaultCpu());
        vo.setDefaultMemoryMb(config.getDefaultMemoryMb());
        vo.setDefaultDiskGb(config.getDefaultDiskGb());
        vo.setSize(config.getSize());
        vo.setSizeText(formatSize(config.getSize()));
        vo.setImageCreatedAt(config.getImageCreatedAt());
        vo.setExistsStatus(config.getExistsStatus());
        vo.setLastCheckTime(config.getLastCheckTime());
        vo.setConfigured(true);
    }

    private boolean contains(ImageVO vo, String keyword) {
        String key = keyword.trim().toLowerCase();
        return (vo.getReference() != null && vo.getReference().toLowerCase().contains(key))
                || (vo.getDisplayName() != null && vo.getDisplayName().toLowerCase().contains(key))
                || (vo.getDescription() != null && vo.getDescription().toLowerCase().contains(key))
                || (vo.getPurpose() != null && vo.getPurpose().toLowerCase().contains(key));
    }

    private Image matchConfiguredImage(BigdataImage config, List<Image> images) {
        Image exact = findExact(images, config.getImageName(), config.getImageTag());
        if (exact != null) {
            return exact;
        }
        if (Constants.PURPOSE_BIGDATA.equals(config.getPurpose())) {
            for (Image image : images) {
                for (String reference : safeRepoTags(image)) {
                    String repo = referenceRepository(reference);
                    String shortRepo = repo.contains("/") ? repo.substring(repo.lastIndexOf('/') + 1) : repo;
                    if (shortRepo.equals(config.getImageName() + "_images")
                            || shortRepo.equals(config.getImageName() + "_image")
                            || shortRepo.equals(config.getImageName() + "images")) {
                        return image;
                    }
                }
            }
        }
        return null;
    }

    private Image findExact(List<Image> images, String repository, String tag) {
        String wanted = repository + ":" + (StringUtils.hasText(tag) ? tag : "latest");
        for (Image image : images) {
            for (String reference : safeRepoTags(image)) {
                if (wanted.equals(reference)) {
                    return image;
                }
            }
        }
        return null;
    }

    private Set<String> safeRepoTags(Image image) {
        Set<String> result = new HashSet<String>();
        if (image.getRepoTags() != null) {
            for (String tag : image.getRepoTags()) {
                if (tag != null && !tag.contains("<none>")) {
                    result.add(tag);
                }
            }
        }
        return result;
    }

    public String referenceRepository(String reference) {
        if (reference == null) {
            return null;
        }
        int slash = reference.lastIndexOf('/');
        int colon = reference.lastIndexOf(':');
        return colon > slash ? reference.substring(0, colon) : reference;
    }

    public String referenceTag(String reference) {
        if (reference == null) {
            return "latest";
        }
        int slash = reference.lastIndexOf('/');
        int colon = reference.lastIndexOf(':');
        return colon > slash ? reference.substring(colon + 1) : "latest";
    }

    private String primaryReference(Image image) {
        Set<String> tags = safeRepoTags(image);
        if (tags.isEmpty()) {
            return null;
        }
        for (String tag : tags) {
            if (!tag.startsWith("sha256:")) {
                return tag;
            }
        }
        return tags.iterator().next();
    }

    /**
     * 同一个镜像可能有多个 Tag（例如 centos7:ssh 同时被打成 master/slave1/slave2）。
     * 预置镜像应优先使用配置中声明的 Tag，避免界面显示成别的仓库名。
     */
    private String referenceForConfig(Image image, BigdataImage config) {
        String wanted = config.getImageName() + ":" + config.getImageTag();
        if (safeRepoTags(image).contains(wanted)) {
            return wanted;
        }
        if (Constants.PURPOSE_BIGDATA.equals(config.getPurpose())) {
            for (String reference : safeRepoTags(image)) {
                String repo = referenceRepository(reference);
                String shortRepo = repo.contains("/") ? repo.substring(repo.lastIndexOf('/') + 1) : repo;
                if (shortRepo.equals(config.getImageName() + "_images")
                        || shortRepo.equals(config.getImageName() + "_image")
                        || shortRepo.equals(config.getImageName() + "images")) {
                    return reference;
                }
            }
        }
        return primaryReference(image);
    }

    private String join(String[] values) {
        return values == null ? null : String.join(" ", values);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private LocalDateTime toDateTime(Long epochSeconds) {
        if (epochSeconds == null || epochSeconds <= 0) {
            return null;
        }
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), ZoneId.systemDefault());
    }

    public String formatSize(Long size) {
        if (size == null || size <= 0) {
            return "0 B";
        }
        double value = size;
        String[] units = new String[]{"B", "KB", "MB", "GB", "TB"};
        int index = 0;
        while (value >= 1024 && index < units.length - 1) {
            value /= 1024;
            index++;
        }
        return String.format("%.2f %s", value, units[index]);
    }
}
