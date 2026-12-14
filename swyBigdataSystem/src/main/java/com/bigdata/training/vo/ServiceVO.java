package com.bigdata.training.vo;

import com.bigdata.training.dto.ClusterCreateRequest;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class ServiceVO {
    private Long id;
    private String serviceName;
    private String imageName;
    private String imageTag;
    private String containerId;
    private String containerName;
    private Long clusterId;
    @JsonSerialize(contentUsing = ToStringSerializer.class)
    private List<Long> clusterIds;
    private List<String> clusterNames;
    private Integer internalPort;
    private Integer hostPort;
    private String accessPath;
    private String healthPath;
    private String healthStatus;
    private String status;
    private String liveStatus;
    private boolean proxyEnabled;
    private String proxyUrl;
    private String directUrl;
    private String errorMessage;
    private Map<String, String> env;
    private List<ClusterCreateRequest.VolumeSpec> volumes;
    private String startupCommand;
    private LocalDateTime lastHealthCheck;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
