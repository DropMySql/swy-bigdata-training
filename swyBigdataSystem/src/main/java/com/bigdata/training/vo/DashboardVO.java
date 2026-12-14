package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class DashboardVO {
    private boolean dockerConnected;
    private String dockerMessage;
    private String dockerVersion;
    private int imageCount;
    private int containerTotal;
    private int containerRunning;
    private long clusterCount;
    private long clusterRunning;
    private long taskCount;
    private long taskRunning;
    private double cpuUsage;
    private double memoryUsage;
    private long memoryUsedMb;
    private long memoryTotalMb;
    private double diskUsage;
    private long diskUsedGb;
    private long diskTotalGb;
    private String hostOs;
    private LocalDateTime sampledAt;
}
