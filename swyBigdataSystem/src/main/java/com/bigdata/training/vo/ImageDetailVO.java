package com.bigdata.training.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Map;

@Data
@EqualsAndHashCode(callSuper = true)
public class ImageDetailVO extends ImageVO {
    private String cmd;
    private String entrypoint;
    private List<String> env;
    private Map<String, String> labels;
    private List<String> exposedPorts;
    private List<String> usedContainerIds;
    private String inspectSummary;
}
