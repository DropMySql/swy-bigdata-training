package com.bigdata.training.environment;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.bigdata.training.common.BusinessException;
import com.bigdata.training.common.ValidationUtils;
import com.bigdata.training.dto.EnvironmentPresetRequest;
import com.bigdata.training.entity.BigdataImage;
import com.bigdata.training.mapper.BigdataImageMapper;
import com.bigdata.training.vo.ImageVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 环境配置中心：为每个镜像维护创建集群时使用的 CPU / 内存 / 磁盘预设。
 * 磁盘容量是否真正强制取决于 Docker 存储驱动；集群节点会记录 diskQuotaApplied。
 */
@Service
public class EnvironmentService {

    private final BigdataImageMapper imageMapper;

    public EnvironmentService(BigdataImageMapper imageMapper) {
        this.imageMapper = imageMapper;
    }

    public List<ImageVO> presets() {
        List<BigdataImage> images = imageMapper.selectList(new LambdaQueryWrapper<BigdataImage>()
                .orderByAsc(BigdataImage::getPreset)
                .orderByAsc(BigdataImage::getId));
        List<ImageVO> result = new ArrayList<ImageVO>();
        for (BigdataImage image : images) {
            result.add(toVO(image));
        }
        return result;
    }

    public ImageVO update(Long imageId, EnvironmentPresetRequest request) {
        BigdataImage image = imageMapper.selectById(imageId);
        if (image == null) {
            throw BusinessException.notFound("镜像配置不存在");
        }
        double cpu = ValidationUtils.cpu(request.getDefaultCpu(), 0.1, 8);
        int memory = ValidationUtils.memory(request.getDefaultMemoryMb(), 128, 16384);
        int disk = ValidationUtils.diskGb(request.getDefaultDiskGb(), 1, 500);
        image.setDefaultCpu(BigDecimal.valueOf(cpu).setScale(2, BigDecimal.ROUND_HALF_UP));
        image.setDefaultMemoryMb(memory);
        image.setDefaultDiskGb(disk);
        image.setDefaultHostname(ValidationUtils.optionalText(request.getDefaultHostname(), "默认主机名", 63));
        imageMapper.updateById(image);
        return toVO(image);
    }

    private ImageVO toVO(BigdataImage image) {
        ImageVO vo = new ImageVO();
        vo.setId(image.getId());
        vo.setImageId(image.getImageId());
        vo.setRepository(image.getImageName());
        vo.setTag(image.getImageTag());
        vo.setResolvedName(image.getResolvedName());
        vo.setReference(image.getResolvedName() == null
                ? image.getImageName() + ":" + image.getImageTag() : image.getResolvedName());
        vo.setDisplayName(image.getDisplayName());
        vo.setPurpose(image.getPurpose());
        vo.setNodeRole(image.getNodeRole());
        vo.setClusterMode(image.getClusterMode());
        vo.setPreset(image.getPreset());
        vo.setSize(image.getSize());
        vo.setExistsStatus(image.getExistsStatus());
        vo.setDefaultCpu(image.getDefaultCpu() == null ? BigDecimal.valueOf(1.0) : image.getDefaultCpu());
        vo.setDefaultMemoryMb(image.getDefaultMemoryMb() == null ? 1024 : image.getDefaultMemoryMb());
        vo.setDefaultDiskGb(image.getDefaultDiskGb() == null ? 10 : image.getDefaultDiskGb());
        vo.setDefaultHostname(image.getDefaultHostname());
        vo.setConfigured(true);
        return vo;
    }
}
