package com.bigdata.training.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;

@Data
public class ImageConfigRequest {

    @Size(max = 191, message = "镜像名称过长")
    private String imageName;

    @Size(max = 128, message = "镜像 Tag 过长")
    private String imageTag;

    @Size(max = 100, message = "显示名称过长")
    private String displayName;

    private String purpose;
    private String nodeRole;

    @Size(max = 500, message = "描述不能超过 500 个字符")
    private String description;

    @Size(max = 500, message = "启动命令不能超过 500 个字符")
    private String startupCommand;

    @Size(max = 63, message = "主机名不能超过 63 个字符")
    private String defaultHostname;

    @Min(value = 1, message = "可视化端口必须大于 0")
    @Max(value = 65535, message = "可视化端口不能大于 65535")
    private Integer serviceInternalPort;

    @Size(max = 255, message = "健康检查路径不能超过 255 个字符")
    private String serviceHealthPath;
}
