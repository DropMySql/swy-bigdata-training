package com.bigdata.training.vo;

import lombok.Data;

@Data
public class ServiceBriefVO {
    private Long id;
    private String serviceName;
    private String status;
    private String healthStatus;
    private Integer internalPort;
    private Integer hostPort;
    private String proxyUrl;
    private String directUrl;
    private boolean proxyEnabled;
}
