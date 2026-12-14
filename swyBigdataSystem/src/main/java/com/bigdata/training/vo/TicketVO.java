package com.bigdata.training.vo;

import lombok.Data;

@Data
public class TicketVO {
    private String ticket;
    private int expiresIn;
    private String wsPath;
    private String nodeName;
    private String clusterName;
}
