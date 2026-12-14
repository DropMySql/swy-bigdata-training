package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class TaskVO {
    private Long id;
    private String taskName;
    private String taskDesc;
    private String taskType;
    private Long clusterId;
    private String clusterName;
    private String clusterMode;
    private Long creatorId;
    private String creatorName;
    private String status;
    private Integer progress;
    private Integer assignCount;
    private Integer finishedCount;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
