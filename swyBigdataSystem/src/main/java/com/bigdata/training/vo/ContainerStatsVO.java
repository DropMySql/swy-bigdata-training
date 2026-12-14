package com.bigdata.training.vo;

import lombok.Data;

@Data
public class ContainerStatsVO {
    private String containerId;
    private String name;
    private double cpuPercent;
    private long memoryUsage;
    private long memoryLimit;
    private double memoryPercent;
    private long networkRx;
    private long networkTx;
    private long blockRead;
    private long blockWrite;
    private long pids;
    private String readAt;
}
