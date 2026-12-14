package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

@Data
public class ContainerVO {
    private String id;
    private String shortId;
    private String name;
    private String image;
    private String imageId;
    private String state;
    private String status;
    private LocalDateTime created;
    private Long clusterId;
    private Long nodeId;
    private Long serviceId;
    private String serviceName;
    private String serviceStatus;
    private String serviceHealth;
    private String proxyUrl;
    private String directUrl;
    private String nodeName;
    private boolean managed;
    private Map<String, String> labels;
    private Map<String, String> ports;
    private boolean running;
}
