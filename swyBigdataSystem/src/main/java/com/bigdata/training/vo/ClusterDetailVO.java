package com.bigdata.training.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class ClusterDetailVO extends ClusterVO {
    private List<NodeVO> nodes;
    private List<ServiceBriefVO> services;
    private boolean dockerConnected;
    private String dockerMessage;
}
