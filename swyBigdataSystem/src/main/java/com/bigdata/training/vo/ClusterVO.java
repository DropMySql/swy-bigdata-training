package com.bigdata.training.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class ClusterVO {
    private Long id;
    private String clusterName;
    private String clusterCode;
    private String mode;
    private String status;
    private String description;
    private Long ownerId;
    private String ownerName;
    private String networkId;
    private String networkName;
    private Integer nodeCount;
    private Integer runningNodeCount;
    private BigDecimal cpuLimit;
    private Integer memoryLimitMb;
    private Integer diskTotalGb;
    private java.util.List<String> imageAliases;
    private Integer sshTrust;
    private String errorMessage;
    private LocalDateTime startTime;
    private LocalDateTime stopTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
