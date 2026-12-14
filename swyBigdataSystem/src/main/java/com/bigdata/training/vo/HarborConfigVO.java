package com.bigdata.training.vo;

import lombok.Data;

@Data
public class HarborConfigVO {
    private boolean enabled;
    private String url;
    private String project;
    private String username;
    private boolean passwordConfigured;
    private String registryHost;
}
