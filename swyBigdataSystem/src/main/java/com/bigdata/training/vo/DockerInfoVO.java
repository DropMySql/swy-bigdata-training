package com.bigdata.training.vo;

import lombok.Data;

@Data
public class DockerInfoVO {
    private boolean connected;
    private String error;
    private String dockerVersion;
    private String apiVersion;
    private String os;
    private String arch;
    private String kernelVersion;
    private int cpus;
    private long memoryTotalMb;
    private int images;
    private int containers;
    private int containersRunning;
    private int containersStopped;
    private String serverVersion;
    private String storageDriver;
    private String dockerRootDir;
}
