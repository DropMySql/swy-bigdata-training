package com.bigdata.training.vo;

import lombok.Data;

@Data
public class PublicInfoVO {
    private String platformName;
    private String version;
    private boolean dockerConnected;
}
