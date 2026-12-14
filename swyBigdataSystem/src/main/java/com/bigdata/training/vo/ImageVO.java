package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ImageVO {
    private Long id;
    private String imageId;
    private String repository;
    private String tag;
    private String reference;
    private String resolvedName;
    private String displayName;
    private String purpose;
    private String nodeRole;
    private String clusterMode;
    private Integer preset;
    private String description;
    private String startupCommand;

    private String defaultHostname;

    private Integer serviceInternalPort;

    private String serviceHealthPath;
    private java.math.BigDecimal defaultCpu;
    private Integer defaultMemoryMb;
    private Integer defaultDiskGb;
    private Long size;
    private String sizeText;
    private LocalDateTime imageCreatedAt;
    private Integer existsStatus;
    private LocalDateTime lastCheckTime;
    private boolean configured;
    private List<String> usedByContainers;
}
