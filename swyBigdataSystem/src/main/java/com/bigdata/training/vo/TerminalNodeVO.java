package com.bigdata.training.vo;

import lombok.Data;

@Data
public class TerminalNodeVO {
    private Long nodeId;
    private Long clusterId;
    private String nodeName;
    private String clusterName;
    private String clusterMode;
    private String role;
    private String status;
    private String liveStatus;
    private String containerId;
    private String image;
    private boolean terminalAllowed;
}
