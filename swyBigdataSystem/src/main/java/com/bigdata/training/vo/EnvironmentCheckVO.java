package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Data
public class EnvironmentCheckVO {
    private Long nodeId;
    private String nodeName;
    private String containerId;
    private boolean running;
    private String os;
    private String hostname;
    private String error;
    private Map<String, String> tools = new LinkedHashMap<String, String>();
    private LocalDateTime checkedAt;
}
