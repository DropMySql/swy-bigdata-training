package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Data
public class ServiceUpdateRequest {

    @NotBlank(message = "服务名称不能为空")
    @Size(max = 64, message = "服务名称不能超过 64 个字符")
    private String serviceName;

    private String imageName;
    private String imageTag;
    private Integer internalPort;
    private Integer hostPort;
    private String healthPath;
    private String accessPath;
    private String startupCommand;
    private List<Long> clusterIds;
    private Map<String, String> env;
    @Valid
    private List<ClusterCreateRequest.VolumeSpec> volumes;
}
