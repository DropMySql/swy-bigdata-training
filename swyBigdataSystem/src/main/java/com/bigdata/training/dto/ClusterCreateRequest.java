package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Data
public class ClusterCreateRequest {

    @NotBlank(message = "集群名称不能为空")
    @Size(max = 64, message = "集群名称不能超过 64 个字符")
    private String clusterName;

    @NotBlank(message = "创建模式不能为空")
    private String mode;

    @Size(max = 500, message = "描述不能超过 500 个字符")
    private String description;

    /** 是否自动配置节点 SSH 互信，默认 true */
    private Boolean sshTrust;

    @Valid
    private List<NodeSpec> nodes;

    @Data
    public static class NodeSpec {
        @NotBlank(message = "节点名称不能为空")
        private String nodeName;

        private String imageName;
        private String imageTag;
        private String role;
        private Double cpuLimit;
        private Integer memoryLimitMb;
        private Integer diskGb;
        private String startupCommand;
        private Map<String, String> env;
        @Valid
        private List<PortSpec> ports;
        @Valid
        private List<VolumeSpec> volumes;
    }

    @Data
    public static class PortSpec {
        private Integer containerPort;
        private Integer hostPort;
        private String protocol;
    }

    @Data
    public static class VolumeSpec {
        private String volumeName;
        private String containerPath;
        private Boolean readOnly;
    }
}
