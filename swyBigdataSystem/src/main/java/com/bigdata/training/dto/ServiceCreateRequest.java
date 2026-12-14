package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.util.List;
import java.util.Map;

@Data
public class ServiceCreateRequest {

    @NotBlank(message = "服务名称不能为空")
    @Size(max = 64, message = "服务名称不能超过 64 个字符")
    private String serviceName;

    @NotBlank(message = "镜像名称不能为空")
    private String imageName;

    private String imageTag;

    /** question 容器内部 Web 端口，必须由管理员按实际镜像填写 */
    private Integer internalPort;

    /** 可选宿主机端口；为空时由 Docker 自动分配 */
    private Integer hostPort;

    /** 健康检查路径，必须由管理员按实际服务填写 */
    @NotBlank(message = "健康检查路径不能为空")
    private String healthPath;

    /** 自定义访问前缀，例如 visual/12；留空自动生成 */
    private String accessPath;

    private String startupCommand;

    private List<Long> clusterIds;

    private Map<String, String> env;

    @Valid
    private List<ClusterCreateRequest.VolumeSpec> volumes;
}
