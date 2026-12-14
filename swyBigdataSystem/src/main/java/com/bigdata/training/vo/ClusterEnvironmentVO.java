package com.bigdata.training.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class ClusterEnvironmentVO {
    private Long clusterId;
    private String clusterName;
    private LocalDateTime checkedAt;
    private List<EnvironmentCheckVO> nodes;
}
