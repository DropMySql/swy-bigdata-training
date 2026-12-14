package com.bigdata.training.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class NodeVO {
    private Long id;
    private Long clusterId;
    private String nodeName;
    private String hostname;
    private String containerId;
    private String containerName;
    private String imageName;
    private String imageTag;
    private String role;
    private String ipAddress;
    private Integer sshPort;
    private List<PortMappingVO> ports;
    private Map<String, String> env;
    private List<VolumeMappingVO> volumes;
    private String startupCommand;
    private BigDecimal cpuLimit;
    private Integer memoryLimitMb;
    private Integer diskGb;
    private Integer diskQuotaApplied;
    private String status;
    private String liveStatus;
    private String errorMessage;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    @Data
    public static class PortMappingVO {
        private Integer containerPort;
        private Integer hostPort;
        private String protocol;
    }

    @Data
    public static class VolumeMappingVO {
        private String volumeName;
        private String containerPath;
        private Boolean readOnly;
    }
}
