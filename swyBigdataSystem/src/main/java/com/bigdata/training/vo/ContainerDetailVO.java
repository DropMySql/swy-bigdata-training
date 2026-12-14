package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
public class ContainerDetailVO {
    private String id;
    private String name;
    private String image;
    private String imageId;
    private String state;
    private String status;
    private LocalDateTime created;
    private String startedAt;
    private String finishedAt;
    private Integer exitCode;
    private String hostname;
    private String networkMode;
    private Map<String, String> ipAddresses;
    private Map<String, String> ports;
    private List<String> env;
    private List<String> command;
    private List<String> entrypoint;
    private List<Map<String, String>> mounts;
    private Map<String, String> labels;
    private Long memoryLimit;
    private Long nanoCpus;
}
